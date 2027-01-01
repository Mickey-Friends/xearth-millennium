package io.github.mickey_friends.xearth;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The other things on the globe. Each feed is asked only while its layer is
 * on, no more often than it is worth, and left alone for a while after any
 * refusal. The Sun, Moon and planets need no feed: the renderer works them out.
 */
final class Layers {
    /** In the order of the native kinds, then the calculated one. */
    static final String[] KEYS =
            {"quakes", "storms", "fires", "ships", "trains", "planets"};
    static final String[] NAMES = {"Earthquakes", "Storms", "Wildfires",
            "Ships (Finnish waters)", "Trains (Finland)", "Sun, Moon and planets"};
    static final String[] ABOUT = {
        "Rings: magnitude 2.5 and up, past day, from the USGS.",
        "Hurricane signs and tracks, when there are any, from NASA EONET.",
        "Triangles: open fires listed by NASA EONET, mostly in the US.",
        "Boxes: ships under way, from Fintraffic (digitraffic.fi, CC BY 4.0).",
        "Double bars, from Fintraffic (digitraffic.fi, CC BY 4.0).",
        "Where each is straight overhead. Calculated; no internet."
    };
    private static final String DIGITRAFFIC = "digitraffic.fi";
    private static final int FEEDS = 5;
    private static final long MINUTE = 60 * 1000L;
    private static final long[] EVERY = {10 * MINUTE, 180 * MINUTE, 180 * MINUTE,
            5 * MINUTE, 5 * MINUTE};
    private static final long FAILED_WAIT = 10 * MINUTE;
    private static final long REFUSED_WAIT = 6 * 60 * MINUTE;
    private static final int MOST = 1200;

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final long[] next = new long[FEEDS];
    private static volatile boolean busy;
    private static long looked;

    /**
     * Fetches whichever of the wanted layers are due. Safe to call at every
     * frame. done, if given, runs on the UI thread.
     */
    static void refresh(Context context, int wanted, Runnable done) {
        long now = System.currentTimeMillis();
        if (done == null && (busy || Math.abs(now - looked) < 10000)) {
            return;
        }
        looked = now;
        busy = true;
        Context app = context.getApplicationContext();
        WORKER.execute(() -> {
            try {
                for (int i = 0; i < FEEDS; i++) {
                    long wait = next[i] - System.currentTimeMillis();
                    // A clock set back must not hold the next try off forever.
                    if ((wanted & 1 << i) != 0 && (wait <= 0 || wait > REFUSED_WAIT)) {
                        fetch(app, i);
                    }
                }
            } finally {
                busy = false;
                if (done != null) {
                    new Handler(Looper.getMainLooper()).post(done);
                }
            }
        });
    }

    /** One line on how the last fetch went. */
    static String status(Context context, int layer) {
        if (layer >= FEEDS) {
            return "";
        }
        return state(context).getString(KEYS[layer], "");
    }

    private static SharedPreferences state(Context context) {
        return context.getSharedPreferences("layers", Context.MODE_PRIVATE);
    }

    private static String address(int layer) {
        switch (layer) {
            case 0:
                return "https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/2.5_day.geojson";
            case 1:
                return "https://eonet.gsfc.nasa.gov/api/v3/events?category=severeStorms&status=open&days=10";
            case 2:
                return "https://eonet.gsfc.nasa.gov/api/v3/events?category=wildfires&status=open&days=20&limit=600";
            case 3:
                return "https://meri.digitraffic.fi/api/ais/v1/locations?from="
                        + (System.currentTimeMillis() - 30 * MINUTE);
            default:
                return "https://rata.digitraffic.fi/api/v1/train-locations/latest/";
        }
    }

    private static void fetch(Context app, int layer) {
        long wait = FAILED_WAIT;
        String status = "Could not reach it; will try again.";
        HttpURLConnection link = null;
        try {
            String address = address(layer);
            link = (HttpURLConnection) new URL(address).openConnection();
            link.setConnectTimeout(15000);
            link.setReadTimeout(20000);
            link.setRequestProperty("User-Agent",
                    "xearth-millennium (https://github.com/Mickey-Friends/xearth-millennium)");
            if (address.contains(DIGITRAFFIC)) {
                // Their instructions ask callers to name themselves. Android
                // asks for gzip, and unpacks it, without being told.
                link.setRequestProperty("Digitraffic-User", "Mickey-Friends/xearth");
            }
            int code = link.getResponseCode();
            if (code == 200) {
                ByteArrayOutputStream body = new ByteArrayOutputStream();
                try (InputStream in = link.getInputStream()) {
                    byte[] part = new byte[8192];
                    for (int n; (n = in.read(part)) > 0; ) {
                        body.write(part, 0, n);
                        if (body.size() > 6_000_000) {
                            throw new IOException("answer too long");
                        }
                    }
                }
                float[] items = read(layer,
                        new String(body.toByteArray(), StandardCharsets.UTF_8),
                        System.currentTimeMillis());
                Renderer.setItems(layer, items);
                wait = EVERY[layer];
                status = "Updated " + LocalTime.now().toString().substring(0, 5)
                        + ": " + count(layer, items) + " now.";
            } else {
                status = "It answered " + code + "; waiting.";
                if (code >= 400 && code < 500) {
                    wait = REFUSED_WAIT;
                }
            }
        } catch (IOException | JSONException e) {
            Log.w("xearth", "layers: " + KEYS[layer] + " " + e);
        } finally {
            if (link != null) {
                link.disconnect();
            }
        }
        next[layer] = System.currentTimeMillis() + wait;
        Log.i("xearth", "layers: " + KEYS[layer] + " " + status);
        state(app).edit().putString(KEYS[layer], status).apply();
    }

    /** Things now on the map; a storm's track points don't count. */
    private static int count(int layer, float[] items) {
        int n = 0;
        for (int i = 0; i < items.length; i += 4) {
            if (layer != 1 || items[i + 3] > 0) {
                n++;
            }
        }
        return n;
    }

    /** Latitude, longitude, size and flag of everything in one feed's answer. */
    static float[] read(int layer, String text, long now) throws JSONException {
        List<float[]> found = new ArrayList<>();
        if (layer == 0) {
            JSONArray all = new JSONObject(text).getJSONArray("features");
            for (int i = 0; i < all.length(); i++) {
                JSONObject one = all.getJSONObject(i);
                JSONObject what = one.getJSONObject("properties");
                add(found, one.getJSONObject("geometry"), what.optDouble("mag", 2.5),
                        now - what.optLong("time") < 60 * MINUTE ? 1 : 0);
            }
        } else if (layer <= 2) {
            JSONArray events = new JSONObject(text).getJSONArray("events");
            for (int i = 0; i < events.length(); i++) {
                JSONArray path = events.getJSONObject(i).getJSONArray("geometry");
                // A fire is where it was last seen; a storm keeps its track.
                for (int k = layer == 2 ? Math.max(0, path.length() - 1) : 0;
                        k < path.length(); k++) {
                    add(found, path.getJSONObject(k), 0, k == path.length() - 1 ? 1 : 0);
                }
            }
        } else if (layer == 3) {
            JSONArray all = new JSONObject(text).getJSONArray("features");
            for (int i = 0; i < all.length(); i++) {
                JSONObject one = all.getJSONObject(i);
                double knots = one.getJSONObject("properties").optDouble("sog", 0);
                // 102.3 means the ship did not say.
                if (knots >= 1 && knots < 102) {
                    add(found, one.getJSONObject("geometry"), 0, 0);
                }
            }
        } else {
            JSONArray all = new JSONArray(text);
            for (int i = 0; i < all.length(); i++) {
                add(found, all.getJSONObject(i).getJSONObject("location"), 0, 0);
            }
        }
        int stride = Math.max(1, (found.size() + MOST - 1) / MOST);
        float[] items = new float[4 * ((found.size() + stride - 1) / stride)];
        for (int i = 0, k = 0; i < found.size(); i += stride, k += 4) {
            System.arraycopy(found.get(i), 0, items, k, 4);
        }
        return items;
    }

    /** Adds a GeoJSON point; other shapes are passed over. */
    private static void add(List<float[]> to, JSONObject geometry, double size, int flag)
            throws JSONException {
        JSONArray at = geometry.optJSONArray("coordinates");
        if (at == null || at.length() < 2 || Double.isNaN(at.optDouble(0))
                || Double.isNaN(at.optDouble(1))) {
            return;
        }
        to.add(new float[] {(float) at.getDouble(1), (float) at.getDouble(0),
                (float) size, flag});
    }

    private Layers() {
    }
}

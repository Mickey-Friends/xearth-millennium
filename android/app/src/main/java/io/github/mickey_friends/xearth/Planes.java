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
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Aircraft from adsb.lol (open data, ODbL 1.0). It answers for a circle of 250
 * nautical miles and allows 500 requests a day without a key, so this asks
 * about the user's places and a few busy cities, each at most every 20
 * minutes, stops at 450 a day, and obeys Retry-After when told to wait.
 */
final class Planes {
    private static final double[][] HUBS = {
        {37.62, -122.38}, {41.98, -87.90}, {40.64, -73.78}, {51.47, -0.45},
        {50.04, 8.56}, {25.25, 55.36}, {28.57, 77.10}, {22.31, 113.91},
        {35.55, 139.78}, {-33.95, 151.18},
    };
    private static final int MOST_PLACES = 6;
    /** Enough to show a busy sky without painting a white blot on it. */
    private static final int MOST_PER_CIRCLE = 120;
    private static final int DAILY = 450;
    private static final long FRESH = 20 * 60 * 1000L;
    private static final long FAILED_WAIT = 10 * 60 * 1000L;
    private static final long DAY = 24 * 60 * 60 * 1000L;
    private static final long SPACING = 1500;
    private static final double KNOT = 0.514444;

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static volatile boolean busy;
    private static long looked;
    /** What each circle last held, by its address; planes by transponder address. */
    private static final Map<String, Map<String, double[]>> circles = new HashMap<>();
    private static final Map<String, Long> asked = new HashMap<>();

    /**
     * Fetches whatever circles are due. Safe to call at every frame. done, if
     * given, runs on the UI thread.
     */
    static void refresh(Context context, Runnable done) {
        long now = System.currentTimeMillis();
        if (done == null && (busy || Math.abs(now - looked) < 10000)) {
            return;
        }
        looked = now;
        Context app = context.getApplicationContext();
        busy = true;
        WORKER.execute(() -> {
            try {
                sweep(app);
            } finally {
                busy = false;
                if (done != null) {
                    new Handler(Looper.getMainLooper()).post(done);
                }
            }
        });
    }

    /** One line on how the last fetch went. */
    static String status(Context context) {
        return state(context).getString("status", "None fetched yet.");
    }

    private static SharedPreferences state(Context context) {
        return context.getSharedPreferences("planes", Context.MODE_PRIVATE);
    }

    /** The user's places first, unless a hub already covers them. */
    private static List<String> wanted(Context context) {
        List<double[]> centres = new ArrayList<>();
        MyPlaces mine = MyPlaces.load(context);
        for (int i = mine.latitudes.length - 1;
                i >= 0 && centres.size() < MOST_PLACES; i--) {
            double[] here = {mine.latitudes[i], mine.longitudes[i]};
            if (!near(here, HUBS) && !near(here, centres.toArray(new double[0][]))) {
                centres.add(here);
            }
        }
        for (double[] hub : HUBS) {
            centres.add(hub);
        }
        List<String> addresses = new ArrayList<>();
        for (double[] c : centres) {
            addresses.add(String.format(Locale.ROOT,
                    "https://api.adsb.lol/v2/point/%.2f/%.2f/250", c[0], c[1]));
        }
        return addresses;
    }

    /** Within about 150 km, near enough to share a circle. */
    private static boolean near(double[] a, double[][] others) {
        for (double[] b : others) {
            double east = Math.IEEEremainder(a[1] - b[1], 360)
                    * Math.cos(Math.toRadians((a[0] + b[0]) / 2));
            if (Math.hypot(a[0] - b[0], east) < 1.35) {
                return true;
            }
        }
        return false;
    }

    private static void sweep(Context app) {
        SharedPreferences state = state(app);
        List<String> addresses = wanted(app);
        circles.keySet().retainAll(addresses);
        for (String address : addresses) {
            if (!SaverSettings.planes(app)) {
                return;
            }
            long now = System.currentTimeMillis();
            Long last = asked.get(address);
            if (last != null && now - last < FRESH && now >= last) {
                continue;
            }
            // A clock set back must not hold the next try off forever.
            long wait = state.getLong("notBefore", 0) - now;
            if (wait > 0 && wait <= DAY) {
                return;
            }
            long today = now / DAY;
            int used = state.getLong("day", 0) == today ? state.getInt("used", 0) : 0;
            if (used >= DAILY) {
                state.edit().putString("status",
                        "Today's allowance is used up; more tomorrow.").apply();
                return;
            }
            state.edit().putLong("day", today).putInt("used", used + 1).apply();
            asked.put(address, now);
            if (!fetch(address, state)) {
                asked.remove(address);
                return;
            }
            publish();
            try {
                Thread.sleep(SPACING);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    /** False when the sweep should stop: refused, or out of reach. */
    private static boolean fetch(String address, SharedPreferences state) {
        long wait = FAILED_WAIT;
        String status = "Could not reach it; will try again.";
        HttpURLConnection link = null;
        try {
            link = (HttpURLConnection) new URL(address).openConnection();
            link.setInstanceFollowRedirects(false);
            link.setConnectTimeout(15000);
            link.setReadTimeout(15000);
            link.setRequestProperty("User-Agent",
                    "xearth-millennium (https://github.com/Mickey-Friends/xearth-millennium)");
            int code = link.getResponseCode();
            if (code == 200) {
                ByteArrayOutputStream body = new ByteArrayOutputStream();
                try (InputStream in = link.getInputStream()) {
                    byte[] part = new byte[8192];
                    for (int n; (n = in.read(part)) > 0; ) {
                        body.write(part, 0, n);
                        if (body.size() > 4_000_000) {
                            throw new IOException("answer too long");
                        }
                    }
                }
                circles.put(address, read(
                        new String(body.toByteArray(), StandardCharsets.UTF_8)));
                state.edit().putString("status", "Updated "
                        + LocalTime.now().toString().substring(0, 5) + ".").apply();
                Log.i("xearth", "planes: " + circles.get(address).size() + " in a circle");
                return true;
            }
            status = "It answered " + code + "; waiting.";
            if (code == 429) {
                int seconds = link.getHeaderFieldInt("Retry-After", 3600);
                wait = Math.min(DAY, Math.max(60, seconds) * 1000L);
            } else if (code >= 400 && code < 500) {
                wait = DAY;
            }
        } catch (IOException | JSONException e) {
            Log.w("xearth", "planes: " + e);
        } finally {
            if (link != null) {
                link.disconnect();
            }
        }
        Log.i("xearth", "planes: " + status);
        state.edit().putLong("notBefore", System.currentTimeMillis() + wait)
                .putString("status", status).apply();
        return false;
    }

    /** Airborne planes with a position, course and speed; the ADSBExchange v2 form. */
    private static Map<String, double[]> read(String text) throws JSONException {
        JSONObject answer = new JSONObject(text);
        double sent = answer.optDouble("now", System.currentTimeMillis());
        JSONArray all = answer.getJSONArray("ac");
        List<String> names = new ArrayList<>();
        List<double[]> flying = new ArrayList<>();
        for (int i = 0; i < all.length(); i++) {
            JSONObject a = all.getJSONObject(i);
            if ("ground".equals(a.optString("alt_baro")) || !a.has("lat")
                    || !a.has("lon") || !a.has("track") || !a.has("gs")) {
                continue;
            }
            names.add(a.optString("hex", "?" + i));
            flying.add(new double[] {a.optDouble("lat"), a.optDouble("lon"),
                    a.optDouble("track"), a.optDouble("gs") * KNOT,
                    sent / 1000 - a.optDouble("seen_pos", 0)});
        }
        Map<String, double[]> kept = new LinkedHashMap<>();
        int stride = Math.max(1, (flying.size() + MOST_PER_CIRCLE - 1) / MOST_PER_CIRCLE);
        for (int i = 0; i < flying.size(); i += stride) {
            kept.put(names.get(i), flying.get(i));
        }
        return kept;
    }

    /** Hands the renderer every plane once, however many circles saw it. */
    private static void publish() {
        Map<String, double[]> all = new HashMap<>();
        for (Map<String, double[]> circle : circles.values()) {
            all.putAll(circle);
        }
        double[] planes = new double[5 * all.size()];
        int i = 0;
        for (double[] plane : all.values()) {
            System.arraycopy(plane, 0, planes, 5 * i++, 5);
        }
        Renderer.setPlanes(planes);
    }

    private Planes() {
    }
}

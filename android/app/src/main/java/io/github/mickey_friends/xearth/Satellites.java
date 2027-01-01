package io.github.mickey_friends.xearth;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Orbits of the brightest satellites, from CelesTrak, kept on the phone.
 * Its usage policy (https://celestrak.org/usage-policy.php) asks for one
 * download per update, and for software to stop when it gets an error: so
 * this asks at most every 6 hours (every 12 for the big Starlink list), and
 * waits a day after any refusal.
 */
final class Satellites {
    private static final String SOURCE =
            "https://celestrak.org/NORAD/elements/gp.php?FORMAT=csv&GROUP=";

    /** The brightest satellites, and the whole Starlink fleet. */
    static final Satellites BRIGHT = new Satellites("visual", "satellites", 6);
    static final Satellites STARLINK = new Satellites("starlink", "starlink", 12);

    private final String group;
    private final String name;
    private final long fresh;
    private boolean loaded;

    private Satellites(String group, String name, int hours) {
        this.group = group;
        this.name = name;
        fresh = hours * 60 * 60 * 1000L;
    }

    private static final long OFFLINE_WAIT = 15 * 60 * 1000L;
    private static final long REFUSED_WAIT = 24 * 60 * 60 * 1000L;

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    /**
     * Hands the renderer what is on file, and fetches anew if that is old.
     * Safe to call at every frame. done, if given, runs on the UI thread.
     */
    void refresh(Context context, Runnable done) {
        Context app = context.getApplicationContext();
        WORKER.execute(() -> {
            File file = new File(app.getFilesDir(), name + ".csv");
            SharedPreferences state = app.getSharedPreferences(name, Context.MODE_PRIVATE);
            if (!loaded && file.exists()) {
                try {
                    loaded = load(new String(Files.readAllBytes(file.toPath()),
                            StandardCharsets.UTF_8));
                } catch (IOException e) {
                    Log.w("xearth", "satellites: " + e);
                }
            }
            long now = System.currentTimeMillis();
            // A clock set back must not hold the next try off forever.
            long wait = Math.min(state.getLong("notBefore", 0) - now, REFUSED_WAIT);
            if (wait <= 0) {
                fetch(file, state);
            }
            if (done != null) {
                new Handler(Looper.getMainLooper()).post(done);
            }
        });
    }

    /** One line on how the last fetch went. */
    String status(Context context) {
        return context.getSharedPreferences(name, Context.MODE_PRIVATE)
                .getString("status", "None fetched yet.");
    }

    private void fetch(File file, SharedPreferences state) {
        long now = System.currentTimeMillis();
        long wait = OFFLINE_WAIT;
        String status = "Could not reach it; will try again.";
        HttpURLConnection link = null;
        try {
            link = (HttpURLConnection) new URL(SOURCE + group).openConnection();
            link.setInstanceFollowRedirects(false);
            link.setConnectTimeout(15000);
            link.setReadTimeout(15000);
            link.setRequestProperty("User-Agent",
                    "xearth-millennium (https://github.com/Mickey-Friends/xearth-millennium)");
            int code = link.getResponseCode();
            if (code != 200) {
                wait = REFUSED_WAIT;
                status = "It answered " + code + "; waiting a day.";
            } else {
                ByteArrayOutputStream body = new ByteArrayOutputStream();
                try (InputStream in = link.getInputStream()) {
                    byte[] part = new byte[8192];
                    for (int n; (n = in.read(part)) > 0 && body.size() < 8_000_000; ) {
                        body.write(part, 0, n);
                    }
                }
                wait = fresh;
                if (load(body.toString("UTF-8"))) {
                    try (FileOutputStream out = new FileOutputStream(file)) {
                        body.writeTo(out);
                    }
                    loaded = true;
                    status = "Updated " + LocalDateTime.now().toString().replace('T', ' ')
                            .substring(0, 16) + ".";
                } else {
                    status = "It sent nothing usable; will try later.";
                }
            }
        } catch (IOException e) {
            Log.w("xearth", "satellites: " + e);
        } finally {
            if (link != null) {
                link.disconnect();
            }
        }
        Log.i("xearth", "satellites: " + group + " " + status);
        state.edit().putLong("notBefore", now + wait).putString("status", status).apply();
    }

    /** Reads CelesTrak's CSV form of the orbit messages (OMM field names). */
    private boolean load(String csv) throws IOException {
        BufferedReader lines = new BufferedReader(new StringReader(csv));
        String header = lines.readLine();
        if (header == null) {
            return false;
        }
        List<String> names = Arrays.asList(header.trim().split(","));
        String[] wanted = {"EPOCH", "MEAN_MOTION", "ECCENTRICITY", "INCLINATION",
                "RA_OF_ASC_NODE", "ARG_OF_PERICENTER", "MEAN_ANOMALY", "BSTAR",
                "NORAD_CAT_ID"};
        int[] at = new int[wanted.length];
        for (int i = 0; i < wanted.length; i++) {
            at[i] = names.indexOf(wanted[i]);
            if (at[i] < 0) {
                return false;
            }
        }
        List<double[]> orbits = new ArrayList<>();
        for (String line; (line = lines.readLine()) != null; ) {
            String[] field = line.trim().split(",");
            if (field.length != names.size()) {
                continue;
            }
            try {
                double[] v = new double[9];
                Instant epoch = LocalDateTime.parse(field[at[0]]).toInstant(ZoneOffset.UTC);
                v[0] = epoch.getEpochSecond() + epoch.getNano() / 1e9;
                for (int i = 1; i < v.length; i++) {
                    v[i] = Double.parseDouble(field[at[i]]);
                }
                orbits.add(v);
            } catch (RuntimeException e) {
                Log.w("xearth", "satellites: skipped a line: " + e);
            }
        }
        if (orbits.isEmpty()) {
            return false;
        }
        double[] elements = new double[8 * orbits.size()];
        int[] numbers = new int[orbits.size()];
        for (int i = 0; i < numbers.length; i++) {
            System.arraycopy(orbits.get(i), 0, elements, 8 * i, 8);
            numbers[i] = (int) orbits.get(i)[8];
        }
        if (this == STARLINK) {
            Renderer.setStarlink(elements, numbers);
        } else {
            Renderer.setSatellites(elements, numbers);
        }
        return true;
    }
}

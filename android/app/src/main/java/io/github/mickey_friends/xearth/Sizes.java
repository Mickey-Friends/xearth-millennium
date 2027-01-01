package io.github.mickey_friends.xearth;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * How big each bright satellite looks to radar, from CelesTrak's catalog:
 * the stand-in for brightness. Asked for at most once a day, only when the
 * brightness twinkle is chosen, and left for a day after any refusal.
 */
final class Sizes {
    private static final String SOURCE =
            "https://celestrak.org/satcat/records.php?GROUP=visual&FORMAT=CSV";
    private static final long DAY = 24 * 60 * 60 * 1000L;
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static volatile Map<Integer, Float> known = new HashMap<>();
    private static long looked;

    /** Square metres; 1 for a satellite not in the list. */
    static float of(int number) {
        Float size = known.get(number);
        return size == null ? 1 : size;
    }

    static void refresh(Context context) {
        long now = System.currentTimeMillis();
        if (Math.abs(now - looked) < 60000) {
            return;
        }
        looked = now;
        Context app = context.getApplicationContext();
        WORKER.execute(() -> {
            File file = new File(app.getFilesDir(), "sizes.csv");
            SharedPreferences state = app.getSharedPreferences("sizes", Context.MODE_PRIVATE);
            try {
                if (known.isEmpty() && file.exists()) {
                    known = read(new String(Files.readAllBytes(file.toPath()),
                            StandardCharsets.UTF_8));
                }
                long wait = state.getLong("notBefore", 0) - System.currentTimeMillis();
                if (wait > 0 && wait <= DAY) {
                    return;
                }
                state.edit().putLong("notBefore", System.currentTimeMillis() + DAY).apply();
                HttpURLConnection link = (HttpURLConnection) new URL(SOURCE).openConnection();
                link.setInstanceFollowRedirects(false);
                link.setConnectTimeout(15000);
                link.setReadTimeout(15000);
                link.setRequestProperty("User-Agent",
                        "xearth-millennium (https://github.com/Mickey-Friends/xearth-millennium)");
                if (link.getResponseCode() == 200) {
                    ByteArrayOutputStream body = new ByteArrayOutputStream();
                    try (InputStream in = link.getInputStream()) {
                        byte[] part = new byte[8192];
                        for (int n; (n = in.read(part)) > 0 && body.size() < 2_000_000; ) {
                            body.write(part, 0, n);
                        }
                    }
                    Map<Integer, Float> fresh = read(body.toString("UTF-8"));
                    if (!fresh.isEmpty()) {
                        Files.write(file.toPath(), body.toByteArray());
                        known = fresh;
                    }
                }
                Log.i("xearth", "sizes: " + known.size());
                link.disconnect();
            } catch (IOException e) {
                Log.w("xearth", "sizes: " + e);
            }
        });
    }

    static Map<Integer, Float> read(String csv) {
        Map<Integer, Float> sizes = new HashMap<>();
        String[] lines = csv.split("\r?\n");
        List<String> names = Arrays.asList(lines[0].split(",", -1));
        int number = names.indexOf("NORAD_CAT_ID");
        int size = names.indexOf("RCS");
        if (number < 0 || size < 0) {
            return sizes;
        }
        for (int i = 1; i < lines.length; i++) {
            String[] field = lines[i].split(",", -1);
            if (field.length != names.size()) {
                continue;
            }
            try {
                sizes.put(Integer.parseInt(field[number]), Float.parseFloat(field[size]));
            } catch (NumberFormatException e) {
                // No radar size on record.
            }
        }
        return sizes;
    }

    private Sizes() {
    }
}

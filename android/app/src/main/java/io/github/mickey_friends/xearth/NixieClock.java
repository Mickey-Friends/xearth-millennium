package io.github.mickey_friends.xearth;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.Log;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * A 24 hour clock in four Nixie tubes. The sprites are light on black and are
 * added to whatever is there (tools/make_nixie.py draws them).
 */
final class NixieClock {
    /* Sprite pixels per layout unit, and the tube's corner from its middle. */
    private static final float SPRITE = 1.35f;
    private static final float LEFT = -100;
    private static final float TOP = -165;
    private static final float[] TUBES = {-290, -118, 118, 290};
    private static final int TAKES = 3;
    private static final long STRIKE_MILLIS = 850;
    /** Each tube lights a moment after the one before. */
    private static final long[] WAIT = {300, 1000, 2000, 2700};
    /** How much light the tubes give in a dark room. */
    private static final float DIM = 0.45f;

    private final Context context;
    private final Map<String, Bitmap> sprites = new HashMap<>();
    private final Map<Character, Path> wires = new HashMap<>();
    private final Paint add = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint strike = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint solid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path glass = new Path();
    private final RectF box = new RectF();
    private final Path part = new Path();
    private final Matrix matrix = new Matrix();
    private final Calendar calendar = Calendar.getInstance();
    private final Random random = new Random();

    private final char[] digits = new char[4];
    private final long[] struck = new long[4];
    private final float[] drift = new float[4];
    private final int[] dip = new int[4];
    private final float[] light = new float[4];
    private long stepped;
    private long began;

    NixieClock(Context context) {
        this.context = context;
        add.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
        strike.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
        strike.setStyle(Paint.Style.STROKE);
        strike.setStrokeWidth(46 * SPRITE);
        strike.setStrokeCap(Paint.Cap.ROUND);
        strike.setStrokeJoin(Paint.Join.ROUND);
        solid.setColor(0xff000000);
        readWires();
    }

    void draw(Canvas canvas, int width, int height, boolean dim) {
        long now = SystemClock.uptimeMillis();
        if (began == 0) {
            began = now;
        }
        long wall = System.currentTimeMillis();
        calendar.setTimeInMillis(wall);
        calendar.setTimeZone(java.util.TimeZone.getDefault());
        int hour = calendar.get(Calendar.HOUR_OF_DAY);
        int minute = calendar.get(Calendar.MINUTE);
        char[] time = {(char) ('0' + hour / 10), (char) ('0' + hour % 10),
                (char) ('0' + minute / 10), (char) ('0' + minute % 10)};
        for (int i = 0; i < 4; i++) {
            if (time[i] != digits[i]) {
                struck[i] = digits[i] == 0 ? began + WAIT[i] : now;
                digits[i] = time[i];
            }
        }
        waver(now);

        float[] at = NixieLayout.place(width, height);
        float unit = at[2];
        /* A few pixels of wandering, a new spot each minute, against burn-in. */
        long minutes = wall / 60000;
        float x = at[0] + (float) Math.sin(minutes * 0.71) * 7 * unit;
        float y = at[1] + (float) Math.cos(minutes * 0.53) * 7 * unit;
        float room = dim ? DIM : 1;

        for (int i = 0; i < 4; i++) {
            hide(canvas, x + TUBES[i] * unit, y, unit, 80, -165, 84);
            place(x + TUBES[i] * unit, y, unit);
            put(canvas, "dark", room);
            long age = now - struck[i];
            if (age <= 0) {
                continue;
            }
            float level = room * light[i];
            /* The glow crawls: one take of the digit melts into the next. */
            double phase = (now + i * 137) / 420.0;
            int take = (int) (phase % TAKES);
            float mix = (float) (phase - Math.floor(phase));
            String first = digits[i] + "_" + take;
            String second = digits[i] + "_" + (take + 1) % TAKES;
            if (age < STRIKE_MILLIS) {
                float done = age / (float) STRIKE_MILLIS;
                stroke(canvas, digits[i], first, done, level);
                put(canvas, first, level * done * done * done);
            } else {
                put(canvas, first, level * (1 - mix));
                put(canvas, second, level * mix);
            }
        }
        hide(canvas, x, y, unit, 17, -124, 23);
        place(x, y, unit);
        put(canvas, "lamp_dark", room);
        float lamps = Math.max(0, Math.min(1, (now - began - 1700) / 250f));
        /* Their glow crawls and wavers like the digits'. */
        double phase = now / 420.0;
        int take = (int) (phase % TAKES);
        float mix = (float) (phase - Math.floor(phase));
        float level = room * lamps * (0.9f + 0.1f * random.nextFloat());
        put(canvas, "lamp_lit_" + take, level * (1 - mix));
        put(canvas, "lamp_lit_" + (take + 1) % TAKES, level * mix);
    }

    /** Blacks out what a tube stands in front of, so no star shines through. */
    private void hide(Canvas canvas, float middle, float centre, float unit,
            float half, float top, float base) {
        float left = middle - half * unit;
        float right = middle + half * unit;
        float crown = centre + top * unit;
        float shoulder = crown + half * unit;
        glass.reset();
        glass.moveTo(left, centre + 142 * unit);
        glass.lineTo(left, shoulder);
        box.set(left, crown, right, shoulder + half * unit);
        glass.arcTo(box, 180, 180);
        glass.lineTo(right, centre + 142 * unit);
        glass.close();
        canvas.drawPath(glass, solid);
        canvas.drawRect(middle - base * unit, centre + 138 * unit,
                middle + base * unit, centre + 184 * unit, solid);
    }

    private void place(float middle, float centre, float unit) {
        box.set(middle + LEFT * unit, centre + TOP * unit,
                middle - LEFT * unit, centre + 195 * unit);
    }

    private void put(Canvas canvas, String name, float level) {
        add.setAlpha(Math.round(255 * Math.max(0, Math.min(1, level))));
        canvas.drawBitmap(sprite(name), null, box, add);
    }

    /** Lights the digit along its wire, the first `done` of it. */
    private void stroke(Canvas canvas, char digit, String name, float done, float level) {
        Path wire = wires.get(digit);
        if (wire == null) {
            return;
        }
        PathMeasure measure = new PathMeasure(wire, false);
        part.reset();
        measure.getSegment(0, measure.getLength() * Math.max(0.03f, done), part, true);
        Bitmap bitmap = sprite(name);
        BitmapShader shader = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        strike.setShader(shader);
        strike.setAlpha(Math.round(255 * Math.min(1, level)));
        matrix.setScale(box.width() / bitmap.getWidth(), box.height() / bitmap.getHeight());
        matrix.postTranslate(box.left, box.top);
        canvas.save();
        canvas.concat(matrix);
        canvas.drawPath(part, strike);
        canvas.restore();
    }

    /** Moves the light of each tube on: a waver, a sputter, now and then a dip. */
    private void waver(long now) {
        if (now - stepped < 40) {
            return;
        }
        stepped = now;
        for (int i = 0; i < 4; i++) {
            drift[i] = 0.72f * drift[i] + 0.28f * (float) random.nextGaussian();
            float value = 0.93f + 0.09f * drift[i];
            long age = now - struck[i];
            if (age < 1000) {
                float[] sputter = {1f, 1f, 0.92f, 0.68f, 0.34f, 1f};
                value = sputter[random.nextInt(sputter.length)];
            } else {
                if (dip[i] == 0 && random.nextFloat() < 0.012f) {
                    dip[i] = 3 + random.nextInt(6);
                }
                if (dip[i] > 0) {
                    dip[i]--;
                    value *= new float[] {0.5f, 0.68f, 0.82f, 1.1f}[random.nextInt(4)];
                }
            }
            light[i] = Math.max(0.3f, Math.min(1f, value));
        }
    }

    private Bitmap sprite(String name) {
        Bitmap bitmap = sprites.get(name);
        if (bitmap == null) {
            try (InputStream in = context.getAssets().open("nixie/" + name + ".webp")) {
                bitmap = BitmapFactory.decodeStream(in);
            } catch (IOException e) {
                Log.e("xearth", "missing tube picture " + name, e);
            }
            if (bitmap == null) {
                bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
            }
            sprites.put(name, bitmap);
        }
        return bitmap;
    }

    private void readWires() {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(
                context.getAssets().open("nixie/wires.txt"), StandardCharsets.US_ASCII))) {
            for (String line; (line = in.readLine()) != null; ) {
                String[] words = line.trim().split(" ");
                Path path = new Path();
                for (int i = 1; i < words.length; i++) {
                    String[] point = words[i].split(",");
                    float px = Float.parseFloat(point[0]);
                    float py = Float.parseFloat(point[1]);
                    if (i == 1) {
                        path.moveTo(px, py);
                    } else {
                        path.lineTo(px, py);
                    }
                }
                wires.put(words[0].charAt(0), path);
            }
        } catch (IOException e) {
            Log.e("xearth", "missing tube wires", e);
        }
    }
}

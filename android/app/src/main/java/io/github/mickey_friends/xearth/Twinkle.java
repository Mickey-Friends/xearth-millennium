package io.github.mickey_friends.xearth;

/** A satellite's little walk: home, down one, over one, home again. */
final class Twinkle {
    static final long STEP_MILLIS = 300;
    private static final int[][] WALK = {{0, 0}, {0, 1}, {1, 1}, {0, 0}};

    /**
     * Where a satellite stands, in dots from home. Each starts at its own step,
     * scattered by its catalog number, so they don't march together.
     */
    static int[] offset(long millis, int number) {
        int start = (number * 0x9E3779B9) >>> 30;
        return WALK[(int) ((millis / STEP_MILLIS + start) & 3)];
    }

    /** Milliseconds until the next step. */
    static long untilNext(long millis) {
        return STEP_MILLIS - millis % STEP_MILLIS;
    }

    static final int WIGGLE = 0;
    static final int GLINT = 1;
    static final int BRIGHTNESS = 2;
    static final int DRIFT = 3;
    static final long SMOOTH_MILLIS = 50;
    /** One glint somewhere in the sky every so often, lasting a moment. */
    static final long GLINT_EVERY = 12000;
    static final long GLINT_LASTS = 1200;

    /**
     * Fills out with how to show one satellite now: x and y offsets in dots,
     * how far its cross reaches, and how bright, 0 to 1.
     */
    static void look(float[] out, int way, long millis, int number, int arm,
            int altitude, boolean lit, float radarSize) {
        int[] step = offset(millis, number);
        out[0] = step[0];
        out[1] = step[1];
        out[2] = arm;
        out[3] = 1;
        if (way == DRIFT) {
            // The same walk, glided instead of hopped.
            int start = (number * 0x9E3779B9) >>> 30;
            double along = (millis / (4.0 * STEP_MILLIS) * 3 + start * 0.75) % 3;
            int leg = (int) along;
            float part = (float) (along - leg);
            out[0] = leg == 0 ? 0 : leg == 1 ? part : 1 - part;
            out[1] = leg == 0 ? part : leg == 1 ? 1 : 1 - part;
        } else if (way == BRIGHTNESS) {
            double magnitude = magnitude(radarSize, altitude);
            if (!lit) {
                // In the Earth's shadow: dim and still.
                out[0] = 0;
                out[1] = 0;
                out[3] = 0.3f;
            } else if (arm > 1 || magnitude < 4) {
                int[] quick = offset(millis * 3 / 2, number);
                out[0] = 2 * quick[0];
                out[1] = 2 * quick[1];
                out[2] = Math.max(arm, 2);
            } else if (magnitude < 5.5) {
                out[3] = 0.85f;
            } else {
                int[] slow = offset(millis / 2, number);
                out[0] = slow[0];
                out[1] = slow[1];
                out[3] = 0.55f;
            }
        }
    }

    /** A rough magnitude seen from underneath: smaller is brighter. */
    static double magnitude(float radarSize, int altitude) {
        return 4.8 - 2 * Math.log10(Math.max(radarSize, 0.05f))
                + 5 * Math.log10(Math.max(altitude, 200) / 1000.0);
    }

    /** Which of the sunlit satellites has this period's glint. */
    static int glintChoice(long millis, int sunlit) {
        if (sunlit < 1) {
            return -1;
        }
        long slot = millis / GLINT_EVERY;
        return (int) (((slot * 0x9E3779B97F4A7C15L) >>> 33) % sunlit);
    }

    /** 0 except during a glint: a quick rise and a slower fade. */
    static float glintStrength(long millis) {
        long age = millis % GLINT_EVERY;
        if (age >= GLINT_LASTS) {
            return 0;
        }
        return age < 250 ? age / 250f : (GLINT_LASTS - age) / (float) (GLINT_LASTS - 250);
    }

    /** The color dimmed to level, then washed toward white. */
    static int shade(int color, float level, float white) {
        int shaded = 0xff000000;
        for (int shift = 16; shift >= 0; shift -= 8) {
            float c = ((color >> shift) & 255) * level;
            shaded |= Math.round(c + (255 - c) * white) << shift;
        }
        return shaded;
    }

    private Twinkle() {
    }
}

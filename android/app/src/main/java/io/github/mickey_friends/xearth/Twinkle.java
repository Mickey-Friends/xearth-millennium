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

    private Twinkle() {
    }
}

package io.github.mickey_friends.xearth;

/**
 * Where the clock goes on a screen, without touching the globe: halfway between
 * the globe and the bottom edge when the screen is upright, or halfway between
 * the globe and the right edge when it lies on its side.
 */
final class NixieLayout {
    /* In pixels of a screen 1080 across, as the sprites are drawn. */
    /** From the middle of the clock to the outside of an end tube. */
    static final float HALF_WIDTH = 374;
    /** The glass and base, above and below the middle of the digits. */
    static final float ABOVE = 156;
    static final float BELOW = 184;

    /** Centre of the clock (at the digits' middle) and screen pixels per unit. */
    static float[] place(int width, int height) {
        float shortSide = Math.min(width, height);
        float radius = shortSide / 2f * 0.99f;
        float unit = shortSide / 1080f;
        float free = Math.max(width, height) / 2f - radius;
        float middle = Math.max(width, height) - free / 2;
        float tall = ABOVE + BELOW;
        float x;
        float y;
        if (height >= width) {
            unit = Math.min(unit, free * 0.9f / tall);
            x = width / 2f;
            y = middle - (BELOW - ABOVE) / 2 * unit;
        } else {
            unit = Math.min(unit, free * 0.94f / (2 * HALF_WIDTH));
            x = middle;
            y = height / 2f - (BELOW - ABOVE) / 2 * unit;
        }
        /* A nearly square screen has no room beside the globe: keep it legible. */
        float least = shortSide / 1080f * 0.45f;
        if (unit < least) {
            unit = least;
            x = width / 2f;
            y = height - (BELOW + 8) * unit;
        }
        return new float[] {x, y, unit};
    }

    private NixieLayout() {
    }
}

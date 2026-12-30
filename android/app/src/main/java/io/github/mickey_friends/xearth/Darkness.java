package io.github.mickey_friends.xearth;

/**
 * Decides from light readings whether the room is dark. It takes a clear level
 * that lasts a few seconds to change, so a passing shadow or a level near the
 * line does not make the picture flicker.
 */
final class Darkness {
    static final float DARK_LUX = 8;
    static final float LIGHT_LUX = 30;
    static final long DIM_AFTER_MILLIS = 5000;
    static final long BRIGHTEN_AFTER_MILLIS = 3000;

    private Boolean dark;
    private boolean wanted;

    boolean isUnknown() {
        return dark == null;
    }

    boolean isDark() {
        return dark != null && dark;
    }

    /**
     * Takes a reading. Returns how long it must hold before {@link #settle}
     * may act on it, or 0 when nothing is pending.
     */
    long read(float lux) {
        if (dark == null) {
            dark = lux <= DARK_LUX;
            wanted = dark;
            return 0;
        }
        wanted = lux <= DARK_LUX ? true : lux >= LIGHT_LUX ? false : dark;
        if (wanted == dark) {
            return 0;
        }
        return wanted ? DIM_AFTER_MILLIS : BRIGHTEN_AFTER_MILLIS;
    }

    /** Applies the pending change; true if there was one. */
    boolean settle() {
        if (dark == null || wanted == dark) {
            return false;
        }
        dark = wanted;
        return true;
    }
}

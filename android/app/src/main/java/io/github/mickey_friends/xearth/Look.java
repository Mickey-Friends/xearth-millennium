package io.github.mickey_friends.xearth;

/** The drawing styles. The numbers match xearth_jni.c. */
final class Look {
    static final int CLASSIC = 0;
    static final int AMBER_NIGHT = 1;
    static final int GREEN_TEK = 2;
    static final int AMBER_TEK = 3;

    static final String[] NAMES =
            {"Classic color", "Orange night", "Green Tektronix", "Orange Tektronix"};

    static boolean isVector(int style) {
        return style == GREEN_TEK || style == AMBER_TEK;
    }

    /** Whether to show the dark-room choice, given the override and the room. */
    static boolean useDark(String mode, boolean roomIsDark) {
        return "always".equals(mode) || (!"never".equals(mode) && roomIsDark);
    }

    private Look() {
    }
}

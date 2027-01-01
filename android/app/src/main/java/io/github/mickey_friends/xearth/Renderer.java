package io.github.mickey_friends.xearth;

import android.graphics.Bitmap;

/** The native xearth renderer. */
final class Renderer {
    static {
        System.loadLibrary("xearth_jni");
    }

    static native boolean render(Bitmap target, boolean followSun,
            double latitude, double longitude, double magnification, int starSeed,
            double[] placeLatitudes, double[] placeLongitudes, String[] placeLabels, int style, boolean dim,
            double drawn, int sky, boolean satellites);

    /** Orbits for the satellites: eight numbers each, and catalog numbers. */
    static native void setSatellites(double[] elements, int[] numbers);

    /** Latitude and longitude, in degrees, of the point under the sun. */
    static native double[] sunPosition();

    private Renderer() {
    }
}

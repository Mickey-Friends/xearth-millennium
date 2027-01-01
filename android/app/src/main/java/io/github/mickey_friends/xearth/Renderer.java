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
            double drawn, int sky, boolean satellites, boolean planes, boolean starlink,
            int layers, int[] crosses);

    /** Quakes and the like: latitude, longitude, size and flag of each. */
    static native void setItems(int kind, float[] values);

    /** The Starlink fleet's orbits, laid out as for setSatellites. */
    static native void setStarlink(double[] elements, int[] numbers);

    /** Aircraft: latitude, longitude, track, metres a second and Unix time of each. */
    static native void setPlanes(double[] planes);

    /** Orbits for the satellites: eight numbers each, and catalog numbers. */
    static native void setSatellites(double[] elements, int[] numbers);

    /** Latitude and longitude, in degrees, of the point under the sun. */
    static native double[] sunPosition();

    private Renderer() {
    }
}

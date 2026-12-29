package io.github.mickey_friends.xearth;

/**
 * The path of the original's "orbit" viewpoint (simple_orbit in scene.c) with
 * a 30 degree inclination. The original also turns with the Earth, which over
 * a lap of minutes is next to nothing and is left out here.
 */
final class Orbit {
    private static final double INCLINATION = Math.toRadians(30);

    /** Latitude and longitude under the viewer after this many laps. */
    static double[] position(double laps, double startLongitude) {
        double a = (laps - Math.floor(laps)) * 2 * Math.PI;
        double latitude = Math.toDegrees(Math.asin(Math.sin(INCLINATION) * Math.sin(a)));
        double longitude = startLongitude + Math.toDegrees(
                Math.atan2(Math.cos(INCLINATION) * Math.sin(a), Math.cos(a)));
        return new double[] {latitude, Math.IEEEremainder(longitude, 360)};
    }

    /**
     * Time between frames: about a pixel of movement or less on the slow lap,
     * twice as often on the quick one. No faster, to spare power and heat.
     * Thin bright vectors show steps more, so they get more frames.
     */
    static long frameMillis(int lapSeconds, boolean vectors) {
        if (vectors) {
            return lapSeconds > 120 ? 50 : 33;
        }
        return lapSeconds > 120 ? 100 : 50;
    }

    private Orbit() {
    }
}

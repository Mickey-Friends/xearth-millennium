package io.github.mickey_friends.xearth;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

public class SearchTest {
    private static void reads(String text, double lat, double lon) {
        assertArrayEquals(text, new double[] {lat, lon}, Coordinates.parse(text), 0.001);
    }

    @Test
    public void coordinates() {
        double lat = 53.5461;
        double lon = -113.4938;
        reads("53.5461, -113.4938", lat, lon);
        reads("53.5461 -113.4938", lat, lon);
        reads("53.5461N 113.4938W", lat, lon);
        reads("N 53.5461, W 113.4938", lat, lon);
        reads("113.4938 W 53.5461 N", lat, lon);
        reads("53\u00b032'46\"N 113\u00b029'38\"W", lat, -113.4939);
        reads("53 32 46 -113 29 38", lat, -113.4939);
        reads("N53\u00b0 32.766' W113\u00b0 29.628'", lat, lon);
        reads("geo:53.5461,-113.4938?z=10", lat, lon);
        reads("-33.92, 151.17", -33.92, 151.17);
        for (String bad : new String[] {"", "Edmonton", "53", "91, 0", "0, 181",
                "53 N 54 N", "53 61 N 113 W", "1 2 3", "-53 N 113 W"}) {
            assertNull(bad, Coordinates.parse(bad));
        }
    }

    @Test
    public void orbit() {
        assertArrayEquals(new double[] {0, -120}, Orbit.position(0, -120), 1e-9);
        assertArrayEquals(new double[] {30, -30}, Orbit.position(0.25, -120), 1e-9);
        assertArrayEquals(new double[] {-30, 150}, Orbit.position(0.75, -120), 1e-9);
        assertArrayEquals(Orbit.position(0.1, 0), Orbit.position(3.1, 0), 1e-9);
    }

    @Test
    public void darkness() {
        Darkness d = new Darkness();
        assertEquals(0, d.read(200));
        assertEquals(false, d.isDark());
        assertEquals(Darkness.DIM_AFTER_MILLIS, d.read(2));
        assertEquals(0, d.read(15));          // between the two levels: stay
        d.read(2);
        d.settle();
        assertEquals(true, d.isDark());
        assertEquals(0, d.read(15));
        assertEquals(Darkness.BRIGHTEN_AFTER_MILLIS, d.read(80));
        d.settle();
        assertEquals(false, d.isDark());
    }

    @Test
    public void look() {
        assertEquals(false, Look.useDark("auto", false));
        assertEquals(true, Look.useDark("auto", true));
        assertEquals(true, Look.useDark("always", false));
        assertEquals(false, Look.useDark("never", true));
    }

    @Test
    public void names() throws IOException {
        Places places;
        try (InputStream in = new FileInputStream("src/main/assets/places.tsv")) {
            places = new Places(in);
        }
        assertEquals("Edmonton, Alberta, Canada", places.search("Edmonton", 5).get(0).title);
        assertEquals("Edmonton, England, United Kingdom",
                places.search("edmonton, england", 5).get(0).title);
        assertEquals("Portland, Oregon, United States",
                places.search("Portland, OR", 5).get(0).title);
        assertEquals("Montreal", places.search("montreal", 5).get(0).label);
        assertEquals(0, places.search("qqqqzz", 5).size());
    }
}

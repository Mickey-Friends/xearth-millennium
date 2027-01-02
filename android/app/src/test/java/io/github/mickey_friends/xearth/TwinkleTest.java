package io.github.mickey_friends.xearth;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

public class TwinkleTest {
    @Test
    public void walksDownThenOverThenHome() {
        long start = 0;
        while (!java.util.Arrays.equals(Twinkle.offset(start, 25544), new int[] {0, 1})) {
            start += Twinkle.STEP_MILLIS;
        }
        assertArrayEquals(new int[] {1, 1}, Twinkle.offset(start + Twinkle.STEP_MILLIS, 25544));
        assertArrayEquals(new int[] {0, 0}, Twinkle.offset(start + 2 * Twinkle.STEP_MILLIS, 25544));
        assertArrayEquals(new int[] {0, 0}, Twinkle.offset(start + 3 * Twinkle.STEP_MILLIS, 25544));
        assertArrayEquals(new int[] {0, 1}, Twinkle.offset(start + 4 * Twinkle.STEP_MILLIS, 25544));
    }

    @Test
    public void driftPassesBetweenDots() {
        float[] look = new float[4];
        boolean between = false;
        for (long t = 0; t < 1200; t += 50) {
            Twinkle.look(look, Twinkle.DRIFT, t, 25544, 2, 400, true, 1);
            assertTrue(look[0] >= 0 && look[0] <= 1 && look[1] >= 0 && look[1] <= 1);
            between |= look[1] > 0.2f && look[1] < 0.8f;
        }
        assertTrue(between);
    }

    @Test
    public void shadowedSatellitesRest() {
        float[] look = new float[4];
        for (long t = 0; t < 2400; t += 100) {
            Twinkle.look(look, Twinkle.BRIGHTNESS, t, 694, 1, 800, false, 6);
            assertTrue(look[0] == 0 && look[1] == 0 && look[3] < 0.5f);
        }
    }

    @Test
    public void glintsAreBrief() {
        assertTrue(Twinkle.glintStrength(250) == 1);
        assertTrue(Twinkle.glintStrength(Twinkle.GLINT_LASTS) == 0);
        assertTrue(Twinkle.glintChoice(0, 0) == -1);
        for (long slot = 0; slot < 1000; slot++) {
            int chosen = Twinkle.glintChoice(slot * Twinkle.GLINT_EVERY, 90);
            assertTrue(chosen >= 0 && chosen < 90);
        }
    }

    @Test
    public void satellitesStartApart() {
        Set<String> seen = new HashSet<>();
        for (int number = 25000; number < 25020; number++) {
            seen.add(java.util.Arrays.toString(Twinkle.offset(0, number)));
        }
        assertTrue(seen.size() == 3);
    }
}

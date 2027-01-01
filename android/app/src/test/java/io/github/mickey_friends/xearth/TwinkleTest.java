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
    public void satellitesStartApart() {
        Set<String> seen = new HashSet<>();
        for (int number = 25000; number < 25020; number++) {
            seen.add(java.util.Arrays.toString(Twinkle.offset(0, number)));
        }
        assertTrue(seen.size() == 3);
    }
}

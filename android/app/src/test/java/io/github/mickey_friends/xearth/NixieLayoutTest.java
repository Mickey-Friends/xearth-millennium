package io.github.mickey_friends.xearth;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class NixieLayoutTest {
    @Test
    public void clearOfTheGlobeAndOnTheScreen() {
        int[][] screens = {{1080, 2400}, {2400, 1080}, {1344, 2992}, {2992, 1344}, {720, 1280}};
        for (int[] s : screens) {
            float[] at = NixieLayout.place(s[0], s[1]);
            float left = at[0] - NixieLayout.HALF_WIDTH * at[2];
            float right = at[0] + NixieLayout.HALF_WIDTH * at[2];
            float top = at[1] - NixieLayout.ABOVE * at[2];
            float bottom = at[1] + NixieLayout.BELOW * at[2];
            assertTrue(left >= 0 && right <= s[0] && top >= 0 && bottom <= s[1]);
            float radius = Math.min(s[0], s[1]) / 2f * 0.99f;
            if (s[1] >= s[0]) {
                assertTrue(top >= s[1] / 2f + radius);
            } else {
                assertTrue(left >= s[0] / 2f + radius);
            }
        }
    }
}

package lu.unreal.newtonfractals.coloring;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GradientTest {

    @Test
    void goesThroughEveryColorInOrder() {
        List<Integer> colors = List.of(0x00073C, 0x1E5ABE, 0xEBF5FA, 0xFAAA28, 0x781E1E, 0xFF0000, 0x00FF00, 0x0000FF);
        int[] blended = Gradient.repeating(colors, 80);
        for (int i = 0; i < colors.size(); i++) {
            assertEquals(0xFF000000 | colors.get(i), blended[10 * i]);
        }
    }

    @Test
    void aSingleColorStaysTheSame() {
        assertArrayEquals(new int[]{0xFF123456, 0xFF123456, 0xFF123456}, Gradient.repeating(List.of(0x123456), 3));
    }

    /** The plain average of blue and yellow is 0x808080. */
    @Test
    void blendsAreNotMuddy() {
        int middle = Gradient.repeating(List.of(0x0000FF, 0xFFFF00), 4)[1];
        int green = middle >> 8 & 0xFF;
        assertTrue(green > 0xA0, Integer.toHexString(middle));
        assertEquals(0xBC, Gradient.repeating(List.of(0x000000, 0xFFFFFF), 4)[1] & 0xFF, 0x60, "a gray");
    }

    /** From dark to bright and back, without a darker or brighter place in between. */
    @Test
    void neverGoesBeyondTheColorsItConnects() {
        int[] blended = Gradient.repeating(List.of(0x101010, 0x202020, 0xF0F0F0, 0xE0E0E0), 400);
        for (int i = 0; i < 200; i++) {
            assertTrue((blended[i + 1] & 0xFF) >= (blended[i] & 0xFF), "" + i);
            assertTrue((blended[i] & 0xFF) >= 0x10 && (blended[i] & 0xFF) <= 0xF0);
        }
        for (int i = 200; i < 399; i++) {
            assertTrue((blended[i + 1] & 0xFF) <= (blended[i] & 0xFF), "" + i);
        }
    }

    /** At a color of the list, the brightness must not suddenly change faster or slower. */
    @Test
    void hasNoCorners() {
        int[] blended = Gradient.repeating(List.of(0x000000, 0x404040, 0xFFFFFF, 0xC0C0C0), 1024);
        int before = (blended[256] & 0xFF) - (blended[240] & 0xFF);
        int after = (blended[272] & 0xFF) - (blended[256] & 0xFF);
        assertEquals(before, after, 2);
        assertTrue(before > 0);
    }
}

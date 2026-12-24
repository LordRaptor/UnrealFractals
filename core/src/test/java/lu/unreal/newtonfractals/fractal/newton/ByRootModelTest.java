package lu.unreal.newtonfractals.fractal.newton;

import lu.unreal.newtonfractals.coloring.ChoiceSetting.Option;
import lu.unreal.newtonfractals.coloring.SettingValues;
import lu.unreal.newtonfractals.engine.TileData;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static lu.unreal.newtonfractals.fractal.newton.Samples.brightness;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ByRootModelTest {

    private static final ByRootModel MODEL = ByRootModel.INSTANCE;
    private final SettingValues defaults = SettingValues.defaults(MODEL);

    private static int color(SettingValues values, int root, int iterations, double maxAbs) {
        return Samples.color(MODEL, values, root, iterations, 0, 0, maxAbs);
    }

    @Test
    void everyRootHasItsOwnColor() {
        Set<Integer> colors = new HashSet<>();
        for (int root = 0; root < NewtonParameters.MAX_ROOTS; root++) {
            int color = color(defaults, root, 5, 1);
            assertEquals(0xFF, color >>> 24);
            assertTrue(colors.add(color), "root " + root);
        }
    }

    @Test
    void usesTheGivenColorsAndDarkensThem() {
        SettingValues values = defaults.with(NewtonColors.ROOT_COLORS, List.of(0x102030, 0xFF8000));
        for (Option shadeBy : ByRootModel.SHADE_BY.options()) {
            values = values.with(ByRootModel.SHADE_BY, shadeBy);
            assertEquals(0xFF102030, color(values, 0, 0, 0), "without any step");
            assertEquals(0xFFFF8000, color(values, 1, 0, 0));
            int darker = color(values, 1, 50, 50);
            assertTrue((darker & 0xFF) == 0 && Math.abs((darker >> 16 & 0xFF) - 2 * (darker >> 8 & 0xFF)) <= 1);
        }
    }

    /** Both a fast fractal and a slow one have shades that can be told apart, and neither is nearly black. */
    @Test
    void looksGoodForFastAndSlowFractals() {
        int previous = 255 + 12;
        for (int iterations : new int[]{0, 6, 12, 24, 48, 96}) {
            int brightness = brightness(color(defaults, 0, iterations, 1));
            assertTrue(brightness <= previous - 12, "at " + iterations + ": " + brightness);
            previous = brightness;
        }
        assertTrue(brightness(color(defaults, 0, 60, 1)) > 90);
        int slowest = brightness(color(defaults, 0, 65_535, 1)); // also checks that iterations are read as unsigned
        assertTrue(slowest > 30 && slowest <= previous);
    }

    /** The iteration limit can be that high, and colors must not depend on it. */
    @Test
    void tellsVerySlowSamplesApart() {
        SettingValues values = defaults.with(NewtonColors.ROOT_COLORS, List.of(0xFFFFFF)).with(ByRootModel.STRENGTH, 1.0)
                .with(ByRootModel.HALF_ITERATIONS, 1000.0).with(ByRootModel.CONTRAST, 1.0);
        TileData everyCount = new TileData(MODEL.channels(), 256, 256);
        for (int n = 0; n <= 65_535; n++) {
            everyCount.shorts(NewtonKernel.ITERATIONS)[n] = (short) n;
        }
        int[] colors = new int[65_536];
        MODEL.createColoring(values, Samples.PLAIN).color(everyCount, colors);
        int previous = 255;
        for (int n = 0; n <= 65_535; n++) {
            int brightness = brightness(colors[n]);
            assertEquals(255 / (1 + n / 1000.0), brightness, 1, "at " + n);
            assertTrue(brightness <= previous);
            previous = brightness;
        }
    }

    @Test
    void theSettingsDoWhatTheySay() {
        SettingValues white = defaults.with(NewtonColors.ROOT_COLORS, List.of(0xFFFFFF)).with(ByRootModel.STRENGTH, 1.0);
        SettingValues iterations = white.with(ByRootModel.HALF_ITERATIONS, 40.0);
        assertEquals(0xFF808080, color(iterations, 0, 40, 999));
        SettingValues steep = iterations.with(ByRootModel.CONTRAST, 4.0);
        assertEquals(0xFF808080, color(steep, 0, 40, 999));
        assertTrue(brightness(color(steep, 0, 20, 1)) > brightness(color(iterations, 0, 20, 1)));
        assertTrue(brightness(color(steep, 0, 80, 1)) < brightness(color(iterations, 0, 80, 1)));
        assertEquals(0xFFFFFFFF, color(iterations.with(ByRootModel.STRENGTH, 0.0), 0, 65_535, 1));

        SettingValues distance = iterations.with(ByRootModel.HALF_DISTANCE, 3.0);
        distance = distance.with(ByRootModel.SHADE_BY, ByRootModel.BY_DISTANCE);
        assertEquals(128, brightness(color(distance, 0, 999, 3)), 1);
        assertEquals(64, brightness(color(distance.with(ByRootModel.SHADE_BY, ByRootModel.BY_BOTH), 0, 40, 3)), 1);
    }

    @Test
    void theTableOfDistancesFollowsTheFormula() {
        SettingValues values = defaults.with(NewtonColors.ROOT_COLORS, List.of(0xFFFFFF)).with(ByRootModel.STRENGTH, 1.0)
                .with(ByRootModel.SHADE_BY, ByRootModel.BY_DISTANCE).with(ByRootModel.HALF_DISTANCE, 1.0)
                .with(ByRootModel.CONTRAST, 1.0);
        for (double distance = 0.002; distance < 1e6; distance *= 1.37) {
            assertEquals(255 / (1 + distance), brightness(color(values, 0, 1, distance)), 1, "at " + distance);
        }
        assertEquals(255, brightness(color(values, 0, 1, 0)));
        assertEquals(255, brightness(color(values, 0, 1, Float.MIN_VALUE)));
        assertEquals(0, brightness(color(values, 0, 1, Float.MAX_VALUE)));
    }

    @Test
    void theDefaultColorsAreUsedForRootsWithoutAColor() {
        SettingValues plain = defaults.with(ByRootModel.STRENGTH, 0.0).with(NewtonColors.ROOT_COLORS, List.of(0x123456));
        assertEquals(0xFF123456, color(plain, 0, 1, 1));
        assertEquals(0xFF000000 | ByRootModel.defaultColor(63), color(plain, 63, 1, 1));
    }
}

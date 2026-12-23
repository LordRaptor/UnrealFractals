package lu.unreal.newtonfractals.fractal.newton;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileRegion;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.ColoringSettings;
import lu.unreal.newtonfractals.json.FileFormatException;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RootColoringTest {

    private static final int BLACK = 0xFF000000;
    private static final List<Integer> COLORS =
            IntStream.range(0, NewtonParameters.MAX_ROOTS).mapToObj(RootColoring::defaultColor).toList();

    @Test
    void everyRootHasItsOwnColor() {
        Set<Integer> colors = new HashSet<>();
        for (int root = 0; root < NewtonParameters.MAX_ROOTS; root++) {
            int color = color(root, 5);
            assertEquals(0xFF, color >>> 24);
            assertTrue(colors.add(color), "root " + root);
        }
    }

    @Test
    void moreIterationsAreDarkerButNeverBlack() {
        int previous = Integer.MAX_VALUE;
        for (int iterations : new int[]{0, 5, 20, 60}) {
            int brightness = brightness(color(1, iterations));
            assertTrue(brightness < previous, "at " + iterations);
            previous = brightness;
        }
        assertTrue(brightness(color(1, 40_000)) > 30); // also checks that iterations are read as unsigned
        assertTrue(brightness(color(1, 40_000)) <= previous);
    }

    @Test
    void usesTheGivenColorsAndDarkensThem() {
        TileData data = new TileData(List.of(NewtonKernel.ROOT, NewtonKernel.ITERATIONS), 1, 2);
        data.bytes(NewtonKernel.ROOT)[1] = 1;
        int[] argb = new int[2];
        new RootColoring(List.of(0x102030, 0xFF8000)).color(data, argb);
        assertEquals(0xFF102030, argb[0]);
        assertEquals(0xFFFF8000, argb[1]);
    }

    @Test
    void colorsCanBeSavedAndDamageIsReported() throws Exception {
        List<Integer> colors = List.of(0x000001, 0xFF8000);
        assertEquals(colors, RootColoring.fromSettings(RootColoring.toSettings(colors), 2));
        assertThrows(FileFormatException.class, () -> RootColoring.fromSettings(RootColoring.toSettings(colors), 3));
        assertThrows(FileFormatException.class,
                () -> RootColoring.fromSettings(new ColoringSettings("smooth", new JsonObject()), 0));
        JsonObject broken = JsonParser.parseString("{\"rootColors\":[\"#12345\"]}").getAsJsonObject();
        assertThrows(FileFormatException.class,
                () -> RootColoring.fromSettings(new ColoringSettings(RootColoring.ID, broken), 1));
    }

    @Test
    void unconvergedAndUndefinedSamplesAreBlack() {
        assertEquals(BLACK, color(NewtonKernel.NOT_CONVERGED, 100));
        assertEquals(BLACK, color(NewtonKernel.UNDEFINED, 3));
    }

    @Test
    void convergedSamplesDoNotDependOnTheIterationLimit() {
        int[] low = render(12);
        int[] high = render(500);
        int converged = 0;
        for (int i = 0; i < low.length; i++) {
            if (low[i] != BLACK) {
                assertEquals(high[i], low[i]);
                converged++;
            }
        }
        assertTrue(converged > 0 && converged < low.length, converged + " converged");
    }

    private static int[] render(int limit) {
        List<Root> roots = List.of(new Root(1, 0), new Root(-0.5, 0.8660254), new Root(-0.5, -0.8660254));
        NewtonKernel kernel = new NewtonKernel(new NewtonParameters(roots, 1, 0, limit, 1e-6));
        TileData data = new TileData(kernel.channels(), 64, 64);
        kernel.compute(new TileRegion(Viewport.DEFAULT.grid(64, 64), 0, 0, 64, 64), data, Cancellation.NEVER);
        int[] argb = new int[64 * 64];
        new RootColoring(COLORS).color(data, argb);
        return argb;
    }

    private static int color(int root, int iterations) {
        TileData data = new TileData(List.of(NewtonKernel.ROOT, NewtonKernel.ITERATIONS), 1, 1);
        data.bytes(NewtonKernel.ROOT)[0] = (byte) root;
        data.shorts(NewtonKernel.ITERATIONS)[0] = (short) iterations;
        int[] argb = new int[1];
        new RootColoring(COLORS).color(data, argb);
        return argb[0];
    }

    private static int brightness(int argb) {
        return Math.max(argb >> 16 & 0xFF, Math.max(argb >> 8 & 0xFF, argb & 0xFF));
    }
}

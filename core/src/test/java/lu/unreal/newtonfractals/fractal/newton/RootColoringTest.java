package lu.unreal.newtonfractals.fractal.newton;

import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileRegion;
import lu.unreal.newtonfractals.engine.Viewport;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RootColoringTest {

    private static final int BLACK = 0xFF000000;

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
        new RootColoring().color(data, argb);
        return argb;
    }

    private static int color(int root, int iterations) {
        TileData data = new TileData(List.of(NewtonKernel.ROOT, NewtonKernel.ITERATIONS), 1, 1);
        data.bytes(NewtonKernel.ROOT)[0] = (byte) root;
        data.shorts(NewtonKernel.ITERATIONS)[0] = (short) iterations;
        int[] argb = new int[1];
        new RootColoring().color(data, argb);
        return argb[0];
    }

    private static int brightness(int argb) {
        return Math.max(argb >> 16 & 0xFF, Math.max(argb >> 8 & 0xFF, argb & 0xFF));
    }
}

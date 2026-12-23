package lu.unreal.newtonfractals.fractal.newton;

import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.engine.SampleGrid;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileKernel;
import lu.unreal.newtonfractals.engine.TileRegion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static lu.unreal.newtonfractals.fractal.newton.NewtonKernel.ITERATIONS;
import static lu.unreal.newtonfractals.fractal.newton.NewtonKernel.MAX_ABS;
import static lu.unreal.newtonfractals.fractal.newton.NewtonKernel.NOT_CONVERGED;
import static lu.unreal.newtonfractals.fractal.newton.NewtonKernel.ROOT;
import static lu.unreal.newtonfractals.fractal.newton.NewtonKernel.UNDEFINED;
import static lu.unreal.newtonfractals.fractal.newton.NewtonKernel.Z_IM;
import static lu.unreal.newtonfractals.fractal.newton.NewtonKernel.Z_RE;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NewtonKernelTest {

    private static final double EPSILON = NewtonParameters.DEFAULT_EPSILON;

    @Test
    void choosesLoopFromA() {
        assertEquals(NewtonKernel.Loop.UNIT_A, new NewtonKernel(parameters(rootsOfUnity(3), 1, 0, 100)).loop());
        assertEquals(NewtonKernel.Loop.REAL_A, new NewtonKernel(parameters(rootsOfUnity(3), 0.5, 0, 100)).loop());
        assertEquals(NewtonKernel.Loop.COMPLEX_A, new NewtonKernel(parameters(rootsOfUnity(3), 1, 0.5, 100)).loop());
    }

    static Stream<Arguments> rootSetsAndA() {
        List<Arguments> cases = new ArrayList<>();
        for (List<Root> roots : rootSets()) {
            for (double[] a : new double[][]{{1, 0}, {0.7, 0}, {0.9, 0.2}}) {
                cases.add(Arguments.of(roots, a[0], a[1]));
            }
        }
        return cases.stream();
    }

    static List<List<Root>> rootSets() {
        return List.of(
                rootsOfUnity(3),
                rootsOfUnity(8),
                List.of(new Root(1, 2), new Root(-0.5, 0), new Root(0.3, -1)),
                List.of(new Root(0.5, 0), new Root(0.5001, 0), new Root(-1, 0)),
                List.of(new Root(1000, 0), new Root(-1, 0), new Root(0, 1)),
                List.of(new Root(1, 0), new Root(1, 0), new Root(-1, 0)));
    }

    @ParameterizedTest
    @MethodSource("rootSetsAndA")
    void matchesReference(List<Root> roots, double aRe, double aIm) {
        NewtonParameters parameters = parameters(roots, aRe, aIm, 100);
        assertMatchesReference(new NewtonKernel(parameters), parameters);
    }

    static Stream<Arguments> candidates() {
        List<Arguments> cases = new ArrayList<>();
        for (List<Root> roots : rootSets()) {
            NewtonParameters parameters = parameters(roots, 1, 0, 100);
            cases.add(Arguments.of("product", new ProductFormKernel(parameters), parameters));
            cases.add(Arguments.of("Horner", new HornerKernel(parameters), parameters));
            if (roots.size() == 3) {
                cases.add(Arguments.of("unrolled cubic", new UnrolledCubicKernel(parameters), parameters));
            }
        }
        return cases.stream();
    }

    /** The other ways to evaluate p / p', which the benchmarks compare with the kernel. */
    @ParameterizedTest(name = "{0} {2}")
    @MethodSource("candidates")
    void candidatesMatchReference(String name, TileKernel kernel, NewtonParameters parameters) {
        assertMatchesReference(kernel, parameters);
    }

    private static void assertMatchesReference(TileKernel kernel, NewtonParameters parameters) {
        SampleGrid grid = new SampleGrid(0, 0, 4.0 / 20, 20, 20);
        TileData data = compute(kernel, grid);
        int[] stablePoints = IntStream.range(0, 400).parallel()
                .filter(i -> ReferenceNewton.isStable(parameters, grid.re(i % 20), grid.im(i / 20)))
                .toArray();
        for (int i : stablePoints) {
            double re = grid.re(i % 20);
            double im = grid.im(i / 20);
            assertSample(ReferenceNewton.iterate(parameters, re, im), data, i, "start " + re + ", " + im);
        }
        assertTrue(stablePoints.length >= 320, "Only " + stablePoints.length + " of 400 points are stable");
    }

    private static void assertSample(ReferenceNewton.Outcome expected, TileData data, int index, String message) {
        assertEquals(expected.root(), data.bytes(ROOT)[index], message);
        assertEquals(expected.iterations(), Short.toUnsignedInt(data.shorts(ITERATIONS)[index]), message);
        double tolerance = 1e-5 * Math.max(1, Math.hypot(expected.re(), expected.im()));
        assertEquals(expected.re(), data.floats(Z_RE)[index], tolerance, message);
        assertEquals(expected.im(), data.floats(Z_IM)[index], tolerance, message);
    }

    @Test
    void loopsAgreeForUnitA() {
        NewtonParameters parameters = parameters(rootsOfUnity(5), 1, 0, 100);
        SampleGrid grid = new SampleGrid(0.1, 0.2, 0.05, 64, 64);
        TileData unit = compute(new NewtonKernel(parameters, NewtonKernel.Loop.UNIT_A), grid);
        assertSameData(unit, compute(new NewtonKernel(parameters, NewtonKernel.Loop.REAL_A), grid));
        assertSameData(unit, compute(new NewtonKernel(parameters, NewtonKernel.Loop.COMPLEX_A), grid));
    }

    @Test
    void startOnRootNeedsNoSteps() {
        TileData data = computeAt(parameters(List.of(new Root(-1, 0), new Root(0.5, 2)), 1, 0, 100), 0.5, 2);
        assertEquals(1, data.bytes(ROOT)[0]);
        assertEquals(0, data.shorts(ITERATIONS)[0]);
        assertEquals(0, data.floats(MAX_ABS)[0]);
    }

    @Test
    void duplicateRootsShareLowestIndex() {
        List<Root> roots = List.of(new Root(-1, 0), new Root(1, 0), new Root(1, 0));
        assertEquals(1, computeAt(parameters(roots, 1, 0, 100), 1.5, 0.1).bytes(ROOT)[0]);
    }

    @Test
    void largestDistanceExcludesTheStart() {
        // p / p' = z, so A = 0.5 gives 1, 0.5, 0.25 ... and the largest value after the start is 0.5.
        TileData data = computeAt(parameters(List.of(new Root(0, 0)), 0.5, 0, 100), 1, 0);
        assertEquals(0.5f, data.floats(MAX_ABS)[0]);
    }

    @Test
    void criticalPointIsUndefined() {
        List<Root> roots = List.of(new Root(1, 0), new Root(-1, 0), new Root(0, 1), new Root(0, -1));
        TileData data = computeAt(parameters(roots, 1, 0, 100), 0, 0);
        assertEquals(UNDEFINED, data.bytes(ROOT)[0]);
        assertEquals(0, data.shorts(ITERATIONS)[0]);
        assertEquals(0f, data.floats(Z_RE)[0]);
    }

    @Test
    void farOrbitOfHighDegreeConverges() {
        // p is about 1e192 here, so a kernel that calculates p itself would overflow.
        NewtonParameters parameters = parameters(rootsOfUnity(64), 1, 0, 500);
        ReferenceNewton.Outcome expected = ReferenceNewton.iterate(parameters, 1000, 10);
        assertTrue(expected.root() >= 0, "The reference should converge");
        assertSample(expected, computeAt(parameters, 1000, 10), 0, "far start");
    }

    @Test
    void repeatedRootIsNotReachedEarly() {
        NewtonParameters shortRun = parameters(Collections.nCopies(64, new Root(0, 0)), 1, 0, 100);
        TileData data = computeAt(shortRun, 0.001, 0);
        assertEquals(NOT_CONVERGED, data.bytes(ROOT)[0]);
        assertEquals(100, data.shorts(ITERATIONS)[0]);

        NewtonParameters longRun = parameters(Collections.nCopies(64, new Root(0, 0)), 1, 0, 500);
        assertSample(ReferenceNewton.iterate(longRun, 0.001, 0), computeAt(longRun, 0.001, 0), 0, "64-fold root");
    }

    @Test
    void hugeStartStaysDefined() {
        TileData data = computeAt(parameters(rootsOfUnity(3), 1, 0, 10), 1e200, 0);
        assertEquals(NOT_CONVERGED, data.bytes(ROOT)[0]);
        assertEquals(10, data.shorts(ITERATIONS)[0]);
        assertEquals(Float.MAX_VALUE, data.floats(MAX_ABS)[0]);
        assertEquals(Float.MAX_VALUE, data.floats(Z_RE)[0]);
    }

    // Each loop has its own copy of the code around extreme values, so these run for all three.

    @ParameterizedTest
    @EnumSource(NewtonKernel.Loop.class)
    void everyLoopHandlesRootsAndCriticalPoints(NewtonKernel.Loop loop) {
        List<Root> roots = List.of(new Root(1, 0), new Root(-1, 0));
        assertEquals(1, computeAt(loop, parameters(roots, 1, 0, 100), -1, 0).bytes(ROOT)[0]);
        assertEquals(UNDEFINED, computeAt(loop, parameters(roots, 1, 0, 100), 0, 0).bytes(ROOT)[0]);
    }

    @ParameterizedTest
    @EnumSource(NewtonKernel.Loop.class)
    void everyLoopStepsCorrectlyFromExtremeStarts(NewtonKernel.Loop loop) {
        // With a single root, p / p' is the distance to it, so one step lands on it from anywhere.
        NewtonParameters single = parameters(List.of(new Root(0, 0)), 1, 0, 100);
        for (double[] start : new double[][]{{1e200, 0}, {0, 1e200}, {3e200, 1e200}, {1e200, -3e200}}) {
            TileData data = computeAt(loop, single, start[0], start[1]);
            String message = "from " + start[0] + ", " + start[1];
            assertEquals(0, data.bytes(ROOT)[0], message);
            assertTrue(data.shorts(ITERATIONS)[0] <= 3, message);
            assertEquals(0f, data.floats(Z_RE)[0], 1e-5f, message);
            assertEquals(0f, data.floats(Z_IM)[0], 1e-5f, message);
        }
    }

    /** Around these sizes, squares and their reciprocals leave the range of a double one after the other. */
    static Stream<Arguments> startsAroundTheRangeOfSquares() {
        List<Arguments> cases = new ArrayList<>();
        for (NewtonKernel.Loop loop : NewtonKernel.Loop.values()) {
            for (int exponent = 145; exponent <= 160; exponent++) {
                cases.add(Arguments.of(loop, exponent));
            }
        }
        return cases.stream();
    }

    @ParameterizedTest
    @MethodSource("startsAroundTheRangeOfSquares")
    void everyLoopFindsItsWayBackFromFarAway(NewtonKernel.Loop loop, int exponent) {
        NewtonParameters parameters = parameters(rootsOfUnity(3), 1, 0, 2000);
        double start = Double.parseDouble("1.3e" + exponent);
        assertSample(ReferenceNewton.iterate(parameters, start, 0), computeAt(loop, parameters, start, 0), 0,
                "from " + start);
    }

    /**
     * Between two distant roots, the reciprocals of the distances nearly cancel. The square of their sum then underflows,
     * although all squares of distances are in range, and the first step leads far away. The reference has too few digits
     * to converge at this size, so this only checks where the orbit ends.
     */
    @ParameterizedTest
    @EnumSource(NewtonKernel.Loop.class)
    void everyLoopFindsItsWayBackFromBetweenDistantRoots(NewtonKernel.Loop loop) {
        NewtonParameters parameters = parameters(List.of(new Root(-1e150, 0), new Root(1e150, 0)), 1, 0, 100);
        for (double start : new double[]{1.3e143, 1.3e144, 1.3e145, 1.3e146, 1.3e147}) {
            assertEquals(1, computeAt(loop, parameters, start, 0).bytes(ROOT)[0], "from " + start);
            assertEquals(0, computeAt(loop, parameters, -start, 0).bytes(ROOT)[0], "from -" + start);
        }
    }

    @ParameterizedTest
    @EnumSource(value = NewtonKernel.Loop.class, names = {"REAL_A", "COMPLEX_A"})
    void divergingOrbitIsUndefinedWithLastFiniteValue(NewtonKernel.Loop loop) {
        TileData data = computeAt(loop, parameters(rootsOfUnity(3), 10, 0, 65_535), 0.5, 0.5);
        assertEquals(UNDEFINED, data.bytes(ROOT)[0]);
        // Far out, every step multiplies z by 1 - 10 / 3, which reaches the largest double after about 838 steps.
        assertEquals(838, Short.toUnsignedInt(data.shorts(ITERATIONS)[0]), 5);
        assertEquals(Float.MAX_VALUE, data.floats(MAX_ABS)[0]);
        assertEquals(Float.MAX_VALUE, Math.max(Math.abs(data.floats(Z_RE)[0]), Math.abs(data.floats(Z_IM)[0])));
    }

    @Test
    void hugeRootsMatchReference() {
        // Far enough out that every step uses the scaled form. Here 50 digits are too few for the reference to get within
        // epsilon of 2e200, so compare where the orbits end. Rounding makes the kernel land on the root by step 8.
        NewtonParameters parameters = parameters(List.of(new Root(0, 0), new Root(2e200, 0)), 1, 0, 20);
        for (double[] start : new double[][]{{0.5e200, 1e200}, {1.7e200, -1e200}, {-1e200, 3e200}, {3e200, 0.4e200}}) {
            int expectedRoot = ReferenceNewton.iterate(parameters, start[0], start[1]).re() > 1e200 ? 1 : 0;
            TileData data = computeAt(parameters, start[0], start[1]);
            String message = "from " + start[0] + ", " + start[1];
            assertEquals(expectedRoot, data.bytes(ROOT)[0], message);
            assertTrue(data.shorts(ITERATIONS)[0] <= 8, message);
        }
    }

    @Test
    void overflowingDistanceIsNotConverged() {
        NewtonParameters parameters = parameters(List.of(new Root(-1.2e308, -1.2e308)), 1, 0, 100);
        TileData data = computeAt(parameters, 1.2e308, 1.2e308);
        assertEquals(UNDEFINED, data.bytes(ROOT)[0]);
    }

    @Test
    void noRootsIsUndefined() {
        assertEquals(UNDEFINED, computeAt(parameters(List.of(), 1, 0, 100), 0.5, 0.5).bytes(ROOT)[0]);
    }

    @Test
    void zeroAEndsAtLimit() {
        TileData data = computeAt(parameters(rootsOfUnity(3), 0, 0, 100), 0.5, 0);
        assertEquals(NOT_CONVERGED, data.bytes(ROOT)[0]);
        assertEquals(100, data.shorts(ITERATIONS)[0]);
    }

    @Test
    void iterationsAreUnsigned() {
        TileData data = computeAt(parameters(rootsOfUnity(3), 0, 0, 65_535), 0.5, 0);
        assertEquals(65_535, Short.toUnsignedInt(data.shorts(ITERATIONS)[0]));
    }

    @Test
    void tilesMatchWholeImage() {
        NewtonKernel kernel = new NewtonKernel(parameters(rootsOfUnity(5), 1, 0, 100));
        SampleGrid grid = new SampleGrid(0.123, -0.456, 0.037, 64, 64);
        TileData whole = compute(kernel, grid);
        for (int y = 0; y < 64; y += 32) {
            for (int x = 0; x < 64; x += 32) {
                TileData tile = new TileData(kernel.channels(), 32, 32);
                assertTrue(kernel.compute(new TileRegion(grid, x, y, 32, 32), tile, Cancellation.NEVER));
                for (int row = 0; row < 32; row++) {
                    int from = (y + row) * 64 + x;
                    int own = row * 32;
                    assertArrayEquals(Arrays.copyOfRange(whole.bytes(ROOT), from, from + 32),
                            Arrays.copyOfRange(tile.bytes(ROOT), own, own + 32));
                    assertArrayEquals(Arrays.copyOfRange(whole.shorts(ITERATIONS), from, from + 32),
                            Arrays.copyOfRange(tile.shorts(ITERATIONS), own, own + 32));
                    for (var channel : List.of(Z_RE, Z_IM, MAX_ABS)) {
                        assertArrayEquals(Arrays.copyOfRange(whole.floats(channel), from, from + 32),
                                Arrays.copyOfRange(tile.floats(channel), own, own + 32));
                    }
                }
            }
        }
    }

    @Test
    void stopsWhenCancelled() {
        NewtonKernel kernel = new NewtonKernel(parameters(rootsOfUnity(3), 1, 0, 100));
        TileData data = new TileData(kernel.channels(), 4, 3);
        Arrays.fill(data.bytes(ROOT), (byte) 99);
        AtomicInteger checks = new AtomicInteger();
        SampleGrid grid = new SampleGrid(0, 0, 0.5, 4, 3);
        assertFalse(kernel.compute(new TileRegion(grid, 0, 0, 4, 3), data, () -> checks.incrementAndGet() == 3));
        assertTrue(data.bytes(ROOT)[7] != 99, "The second row should be calculated");
        for (int i = 8; i < 12; i++) {
            assertEquals(99, data.bytes(ROOT)[i], "The last row should be untouched");
        }
    }

    @Test
    void rejectsDataOfAnotherSize() {
        NewtonKernel kernel = new NewtonKernel(parameters(rootsOfUnity(3), 1, 0, 100));
        TileRegion region = new TileRegion(new SampleGrid(0, 0, 1, 4, 4), 0, 0, 4, 4);
        assertThrows(IllegalArgumentException.class,
                () -> kernel.compute(region, new TileData(kernel.channels(), 4, 3), Cancellation.NEVER));
    }

    static List<Root> rootsOfUnity(int degree) {
        List<Root> roots = new ArrayList<>();
        for (int k = 0; k < degree; k++) {
            double angle = 2 * Math.PI * k / degree;
            roots.add(new Root(Math.cos(angle), Math.sin(angle)));
        }
        return roots;
    }

    private static NewtonParameters parameters(List<Root> roots, double aRe, double aIm, int limit) {
        return new NewtonParameters(roots, aRe, aIm, limit, EPSILON);
    }

    private static TileData computeAt(NewtonKernel.Loop loop, NewtonParameters parameters, double re, double im) {
        return compute(new NewtonKernel(parameters, loop), new SampleGrid(re, im, 1, 1, 1));
    }

    private static TileData computeAt(NewtonParameters parameters, double re, double im) {
        return compute(new NewtonKernel(parameters), new SampleGrid(re, im, 1, 1, 1));
    }

    private static TileData compute(TileKernel kernel, SampleGrid grid) {
        TileData data = new TileData(kernel.channels(), grid.width(), grid.height());
        assertTrue(kernel.compute(new TileRegion(grid, 0, 0, grid.width(), grid.height()), data, Cancellation.NEVER));
        return data;
    }

    private static void assertSameData(TileData expected, TileData actual) {
        assertArrayEquals(expected.bytes(ROOT), actual.bytes(ROOT));
        assertArrayEquals(expected.shorts(ITERATIONS), actual.shorts(ITERATIONS));
        assertArrayEquals(expected.floats(Z_RE), actual.floats(Z_RE), 0f);
        assertArrayEquals(expected.floats(Z_IM), actual.floats(Z_IM), 0f);
        assertArrayEquals(expected.floats(MAX_ABS), actual.floats(MAX_ABS));
    }
}

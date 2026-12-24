package lu.unreal.fractals.fractal.newton;

import lu.unreal.fractals.engine.Cancellation;
import lu.unreal.fractals.engine.SampleGrid;
import lu.unreal.fractals.engine.TileData;
import lu.unreal.fractals.engine.TileKernel;
import lu.unreal.fractals.engine.TileRegion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntFunction;
import java.util.stream.IntStream;
import java.util.zip.CRC32;

import static lu.unreal.fractals.fractal.newton.NewtonKernel.ITERATIONS;
import static lu.unreal.fractals.fractal.newton.NewtonKernel.MAX_ABS;
import static lu.unreal.fractals.fractal.newton.NewtonKernel.NOT_CONVERGED;
import static lu.unreal.fractals.fractal.newton.NewtonKernel.ROOT;
import static lu.unreal.fractals.fractal.newton.NewtonKernel.UNDEFINED;
import static lu.unreal.fractals.fractal.newton.NewtonKernel.Z_IM;
import static lu.unreal.fractals.fractal.newton.NewtonKernel.Z_RE;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NovaKernelTest {

    private static final double EPSILON = NewtonParameters.DEFAULT_EPSILON;
    private static final List<Root> UNEVEN = List.of(new Root(1, 0), new Root(-0.5, 0.75), new Root(-0.5, -0.75), new Root(0.3, 1.9));
    private static final double[][] FACTORS = {{1, 0}, {0.7, 0}, {0.9, 0.3}};
    /** One in a black disc of the map, one next to it, one where only one color is left, and none. */
    private static final double[][] CONSTANTS = {{-0.46, 0.03}, {-0.45, 0.12}, {-0.35, 0.42}, {0, 0}};

    private static NewtonFormula newton(List<Root> roots, double aRe, double aIm) {
        return new NewtonFormula(roots, aRe, aIm, EPSILON);
    }

    private static NovaKernel picture(NewtonFormula newton, double cRe, double cIm, int limit) {
        return new NovaKernel(new NovaFormula(newton, cRe, cIm), limit);
    }

    private static NovaMapKernel map(NewtonFormula newton, NovaStart start, int limit) {
        return new NovaMapKernel(new NovaMapFormula(newton, start), limit);
    }

    private static TileData compute(TileKernel kernel, SampleGrid grid) {
        TileData data = new TileData(kernel.channels(), grid.width(), grid.height());
        assertTrue(kernel.compute(new TileRegion(grid, 0, 0, grid.width(), grid.height()), data, Cancellation.NEVER));
        return data;
    }

    /** One sample, exactly there. */
    private static TileData computeAt(TileKernel kernel, double re, double im) {
        return compute(kernel, new SampleGrid(re, im, 1, 1, 1));
    }

    private static SampleGrid grid(double centerRe, double centerIm, double height, int size) {
        return new SampleGrid(centerRe, centerIm, height / size, size, size);
    }

    private static void assertSameData(TileData expected, TileData actual) {
        assertArrayEquals(expected.bytes(ROOT), actual.bytes(ROOT));
        assertArrayEquals(expected.shorts(ITERATIONS), actual.shorts(ITERATIONS));
        assertArrayEquals(expected.floats(Z_RE), actual.floats(Z_RE));
        assertArrayEquals(expected.floats(Z_IM), actual.floats(Z_IM));
        assertArrayEquals(expected.floats(MAX_ABS), actual.floats(MAX_ABS));
    }

    static List<double[]> factorsAndConstants() {
        List<double[]> all = new ArrayList<>();
        for (double[] a : FACTORS) {
            for (double[] c : CONSTANTS) {
                all.add(new double[]{a[0], a[1], c[0], c[1]});
            }
        }
        return all;
    }

    /** With 50 digits. Where a tiny change of the start gives something else, rounding decides, so those points are left out. */
    @ParameterizedTest
    @MethodSource("factorsAndConstants")
    void aPictureMatchesTheReference(double[] values) {
        NewtonParameters parameters = newton(UNEVEN, values[0], values[1]).withIterationLimit(60);
        SampleGrid grid = grid(0.3, 0.1, 5, 14);
        TileData data = compute(picture(newton(UNEVEN, values[0], values[1]), values[2], values[3], 60), grid);
        assertMatches(data, 14, 110, i -> outcome(parameters, values[2], values[3], grid.re(i % 14), grid.im(i / 14)));
    }

    @ParameterizedTest
    @CsvSource({"1, 0", "0.7, 0", "0.9, 0.3", "1.5, -0.4"})
    void aMapMatchesTheReference(double aRe, double aIm) {
        NewtonFormula newton = newton(UNEVEN, aRe, aIm);
        NovaMapFormula formula = new NovaMapFormula(newton, new NovaStart.AtRoot(1));
        CriticalPoint start = formula.startPoint();
        assertTrue(start.isFound());
        SampleGrid grid = grid(-0.3, 0.1, 3, 14);
        TileData data = compute(new NovaMapKernel(formula, 60), grid);
        assertMatches(data, 14, 110, i -> {
            double re = grid.re(i % 14);
            double im = grid.im(i / 14);
            ReferenceNewton.Outcome[] near = new ReferenceNewton.Outcome[5];
            for (int k = 0; k < 5; k++) {
                near[k] = ReferenceNewton.iterateNova(newton.withIterationLimit(60), re + new double[]{0, 1e-9, -1e-9, 0, 0}[k],
                        im + new double[]{0, 0, 0, 1e-9, -1e-9}[k], start.re(), start.im());
            }
            return near;
        });
    }

    private static ReferenceNewton.Outcome[] outcome(NewtonParameters parameters, double cRe, double cIm, double re, double im) {
        ReferenceNewton.Outcome[] near = new ReferenceNewton.Outcome[5];
        for (int k = 0; k < 5; k++) {
            near[k] = ReferenceNewton.iterateNova(parameters, cRe, cIm, re + new double[]{0, 1e-9, -1e-9, 0, 0}[k],
                    im + new double[]{0, 0, 0, 1e-9, -1e-9}[k]);
        }
        return near;
    }

    /** @param outcomes that of a sample, followed by those around it */
    private static void assertMatches(TileData data, int size, int fewest, IntFunction<ReferenceNewton.Outcome[]> outcomes) {
        AtomicInteger stable = new AtomicInteger();
        IntStream.range(0, size * size).parallel().forEach(i -> {
            ReferenceNewton.Outcome[] near = outcomes.apply(i);
            for (ReferenceNewton.Outcome each : near) {
                if (each.root() != near[0].root() || each.iterations() != near[0].iterations()) {
                    return;
                }
            }
            stable.incrementAndGet();
            assertEquals(near[0].root(), data.bytes(ROOT)[i], "sample " + i);
            assertEquals(near[0].iterations(), Short.toUnsignedInt(data.shorts(ITERATIONS)[i]), "sample " + i);
            if (near[0].root() >= 0) {
                double tolerance = 1e-5 * Math.max(1, Math.hypot(near[0].re(), near[0].im()));
                assertEquals(near[0].re(), data.floats(Z_RE)[i], tolerance, "sample " + i);
                assertEquals(near[0].im(), data.floats(Z_IM)[i], tolerance, "sample " + i);
            }
        });
        assertTrue(stable.get() >= fewest, "Only " + stable + " points are stable");
    }

    /** The orbits are the same to the last bit. Only the last comparison is written in another way, so it may be one step apart. */
    @ParameterizedTest
    @CsvSource({"1, 0", "0.7, 0", "0.9, 0.4", "2.1, 0", "0, 1"})
    void withoutCItIsTheNewtonFractal(double aRe, double aIm) {
        for (List<Root> roots : List.of(UNEVEN, Samples.THREE_ROOTS, List.of(new Root(1, 0), new Root(1, 0), new Root(-1, 0)))) {
            NewtonFormula newton = newton(roots, aRe, aIm);
            SampleGrid grid = grid(0.013, -0.027, 4.1, 120);
            TileData expected = compute(new NewtonKernel(newton.withIterationLimit(200)), grid);
            TileData actual = compute(picture(newton, 0, 0, 200), grid);
            assertArrayEquals(expected.bytes(ROOT), actual.bytes(ROOT));
            for (int i = 0; i < 120 * 120; i++) {
                assertEquals(expected.shorts(ITERATIONS)[i], actual.shorts(ITERATIONS)[i], 1);
                assertEquals(expected.floats(MAX_ABS)[i], actual.floats(MAX_ABS)[i], 1e-5 * (1 + expected.floats(MAX_ABS)[i]));
            }
        }
    }

    @ParameterizedTest
    @CsvSource({"1, 0", "0.7, 0", "0.9, 0.4", "1.6, 0.2"})
    void aPointOfTheMapIsThePictureWhereItStarts(double aRe, double aIm) {
        NewtonFormula newton = newton(UNEVEN, aRe, aIm);
        for (NovaStart start : List.of(new NovaStart.AtRoot(0), new NovaStart.AtRoot(3), new NovaStart.At(0.2, -0.1))) {
            CriticalPoint z = new NovaMapFormula(newton, start).startPoint();
            SampleGrid grid = grid(-0.35, 0.05, 2, 24);
            TileData map = compute(map(newton, start, 300), grid);
            for (int i = 0; i < 24 * 24; i++) {
                TileData one = computeAt(picture(newton, grid.re(i % 24), grid.im(i / 24), 300), z.re(), z.im());
                assertEquals(one.bytes(ROOT)[0], map.bytes(ROOT)[i]);
                assertEquals(one.shorts(ITERATIONS)[0], map.shorts(ITERATIONS)[i]);
                assertEquals(one.floats(Z_RE)[0], map.floats(Z_RE)[i]);
                assertEquals(one.floats(MAX_ABS)[0], map.floats(MAX_ABS)[i]);
            }
        }
    }

    /** The black areas are where this saves time, and all their values must be those of the last step, too. */
    @ParameterizedTest
    @ValueSource(ints = {1, 7, 8, 9, 100, 1000, 1001, 1002, 1003})
    void skippingRoundsOfACycleChangesNothing(int limit) {
        for (double[] values : factorsAndConstants()) {
            NewtonFormula newton = newton(Samples.THREE_ROOTS, values[0], values[1]);
            NovaFormula formula = new NovaFormula(newton, values[2], values[3]);
            SampleGrid grid = grid(1.03, 0.02, 5, 40);
            assertSameData(compute(new PlainNovaKernel(formula, limit), grid), compute(new NovaKernel(formula, limit), grid));
        }
    }

    /** A cycle that is found exactly: with the roots -1 and 1 and A = 2, the step is z -> 1 / z, which has only cycles of 2. */
    @Test
    void theLastStepOfACycleIsStored() {
        NewtonFormula newton = newton(List.of(new Root(1, 0), new Root(-1, 0)), 2, 0);
        for (int limit = 1; limit < 40; limit++) {
            TileData data = computeAt(picture(newton, 0, 0, limit), 4, 0);
            assertEquals(NOT_CONVERGED, data.bytes(ROOT)[0]);
            assertEquals(limit, data.shorts(ITERATIONS)[0]);
            assertEquals(limit % 2 == 0 ? 4 : 0.25, data.floats(Z_RE)[0], 1e-6, "limit " + limit);
            assertEquals(limit == 1 ? 0.25 : 4, data.floats(MAX_ABS)[0], 1e-6);
        }
    }

    /** z^3 - 1 stays the same when everything is turned by a third of a circle, or mirrored at the real axis. */
    @Test
    void picturesOfRootsOfUnityAreSymmetric() {
        NewtonFormula newton = newton(Samples.THREE_ROOTS, 0.9, 0);
        double turnRe = -0.5;
        double turnIm = Math.sqrt(0.75);
        double cRe = -0.42;
        double cIm = 0.15;
        int[] turnedRoot = {1, 2, 0};
        int[] mirroredRoot = {0, 2, 1};
        int same = 0;
        for (int i = 0; i < 400; i++) {
            double re = -2 + i % 20 * 0.21;
            double im = -2 + i / 20 * 0.21;
            TileData plain = computeAt(picture(newton, cRe, cIm, 200), re, im);
            TileData turned = computeAt(picture(newton, cRe * turnRe - cIm * turnIm, cRe * turnIm + cIm * turnRe, 200),
                    re * turnRe - im * turnIm, re * turnIm + im * turnRe);
            TileData mirrored = computeAt(picture(newton, cRe, -cIm, 200), re, -im);
            int root = plain.bytes(ROOT)[0];
            same += turned.bytes(ROOT)[0] == (root < 0 ? root : turnedRoot[root]) ? 1 : 0;
            assertEquals(root < 0 ? root : mirroredRoot[root], mirrored.bytes(ROOT)[0]);
            assertEquals(plain.shorts(ITERATIONS)[0], mirrored.shorts(ITERATIONS)[0]);
        }
        assertTrue(same >= 390, same + " of 400"); // rounding decides about the others
    }

    /** The map that starts at another root is turned with it. */
    @Test
    void mapsOfRootsOfUnityAreSymmetric() {
        NewtonFormula newton = newton(Samples.THREE_ROOTS, 0.8, 0);
        int same = 0;
        for (int i = 0; i < 400; i++) {
            double re = -1.5 + i % 20 * 0.13;
            double im = -1.2 + i / 20 * 0.13;
            int root = computeAt(map(newton, new NovaStart.AtRoot(0), 200), re, im).bytes(ROOT)[0];
            int turned = computeAt(map(newton, new NovaStart.AtRoot(1), 200), re * -0.5 - im * Math.sqrt(0.75),
                    re * Math.sqrt(0.75) - im * 0.5).bytes(ROOT)[0];
            same += turned == (root < 0 ? root : (root + 1) % 3) ? 1 : 0;
        }
        assertTrue(same >= 390, same + " of 400");
    }

    @Test
    void stopsWhenAStepIsSmallComparedWithA() {
        // With one root at 0, z settles at c / A, and every step makes the distance to it 1 - A times as long.
        NewtonFormula newton = new NewtonFormula(List.of(new Root(0, 0)), 0.5, 0, 0.01);
        TileData data = computeAt(picture(newton, 1, 0, 100), 3, 0);
        assertEquals(0, data.bytes(ROOT)[0]);
        assertEquals(7, data.shorts(ITERATIONS)[0], "1 / 2^7 is the first distance below epsilon");
        assertEquals(2 + 1.0 / 128, data.floats(Z_RE)[0], 1e-6);
        assertEquals(2.5, data.floats(MAX_ABS)[0], 1e-6);
    }

    @Test
    void withANothingEverSettles() {
        for (double c : new double[]{0, 0.25}) {
            for (double re : new double[]{1, 1 + 1e-9, 0.3}) { // also on a root
                TileData data = computeAt(picture(newton(Samples.THREE_ROOTS, 0, 0), c, 0, 50), re, 0);
                assertEquals(NOT_CONVERGED, data.bytes(ROOT)[0]);
                assertEquals(50, data.shorts(ITERATIONS)[0]);
                assertEquals(re + 50 * c, data.floats(Z_RE)[0], 1e-5);
            }
        }
        TileData map = compute(map(newton(Samples.THREE_ROOTS, 0, 0), new NovaStart.AtRoot(0), 50), grid(0, 0, 2, 8));
        for (byte root : map.bytes(ROOT)) {
            assertEquals(NOT_CONVERGED, root);
        }
    }

    /** There, the step is defined although p' may not be known: it is c alone. */
    @Test
    void startsOnARoot() {
        TileData data = computeAt(picture(newton(Samples.THREE_ROOTS, 1, 0), 0.5, 0, 1), 1, 0);
        assertEquals(1, data.shorts(ITERATIONS)[0]);
        assertEquals(1.5, data.floats(Z_RE)[0]);
        TileData repeated = computeAt(picture(newton(List.of(new Root(2, 1), new Root(2, 1)), 1, 0), 0, 0, 10), 2, 1);
        assertEquals(0, repeated.bytes(ROOT)[0]);
        assertEquals(0, repeated.shorts(ITERATIONS)[0]);
    }

    @Test
    void equalRootsShareTheLowestIndex() {
        NewtonFormula newton = newton(List.of(new Root(-3, 0), new Root(1, 0), new Root(1, 0)), 1, 0);
        assertEquals(1, computeAt(picture(newton, 0.01, 0, 500), 1.2, 0.1).bytes(ROOT)[0]);
    }

    @Test
    void theStepIsNotDefinedWhereTheDerivativeIsZero() {
        NewtonFormula newton = newton(List.of(new Root(1, 0), new Root(-1, 0)), 1, 0);
        TileData data = computeAt(picture(newton, 0.5, 0, 10), 0, 0);
        assertEquals(UNDEFINED, data.bytes(ROOT)[0]);
        assertEquals(0, data.shorts(ITERATIONS)[0]);
        assertEquals(UNDEFINED, computeAt(map(newton, new NovaStart.At(0, 0), 10), 0.5, 0).bytes(ROOT)[0]);
        assertEquals(UNDEFINED, computeAt(map(newton, new NovaStart.At(-0.5, 0), 10), 1.25, 0).bytes(ROOT)[0], "reaches 0 later");
    }

    @Test
    void withoutRootsNothingIsDefined() {
        assertEquals(UNDEFINED, computeAt(picture(newton(List.of(), 1, 0), 0.5, 0, 10), 0.5, 0).bytes(ROOT)[0]);
        assertEquals(UNDEFINED, computeAt(map(newton(List.of(), 1, 0), new NovaStart.AtRoot(0), 10), 0.5, 0).bytes(ROOT)[0]);
    }

    /** Whatever the numbers are, the stored values are finite and the calculation ends. */
    @Test
    void survivesExtremeValues() {
        double max = NewtonFormula.MAX_COORDINATE;
        List<List<Root>> rootSets = List.of(Samples.THREE_ROOTS, List.of(new Root(max, max), new Root(-max, max)),
                List.of(new Root(0, 0), new Root(1e-300, 0)), List.of(new Root(1e-160, 0)));
        for (List<Root> roots : rootSets) {
            for (double a : new double[]{max, -max, 1, 1e-160, 1e-310, 0}) {
                for (double c : new double[]{max, 1, 1e-160, Double.MIN_VALUE, 0}) {
                    NewtonFormula newton = newton(roots, a, a / 3);
                    for (double z : new double[]{1e300, max, 1, 1e-160, 1e-310, 0}) {
                        assertUsable(computeAt(picture(newton, c, -c, 500), z, z / 7));
                    }
                    assertUsable(computeAt(map(newton, new NovaStart.AtRoot(0), 500), c, -c));
                }
            }
        }
        assertEquals(UNDEFINED, computeAt(picture(newton(List.of(new Root(1, 0)), 1, 0), 0, 0, 5), 1.7e308, -1.7e308).bytes(ROOT)[0],
                "even the distance to the root is too large");
    }

    private static void assertUsable(TileData data) {
        int root = data.bytes(ROOT)[0];
        assertTrue(root >= UNDEFINED && root < 3);
        assertTrue(Float.isFinite(data.floats(Z_RE)[0]) && Float.isFinite(data.floats(Z_IM)[0]));
        assertTrue(Float.isFinite(data.floats(MAX_ABS)[0]));
        assertTrue(Short.toUnsignedInt(data.shorts(ITERATIONS)[0]) <= 500);
    }

    @Test
    void theHighestLimitIsStoredAsUnsigned() {
        TileData data = computeAt(map(newton(Samples.THREE_ROOTS, 1, 0), new NovaStart.AtRoot(0), 65_535), -0.44, 0);
        assertEquals(NOT_CONVERGED, data.bytes(ROOT)[0]);
        assertEquals(65_535, Short.toUnsignedInt(data.shorts(ITERATIONS)[0]));
        assertThrows(IllegalArgumentException.class, () -> picture(newton(UNEVEN, 1, 0), 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> picture(newton(UNEVEN, 1, 0), 0, 0, 65_536));
    }

    @Test
    void tilesFitTogether() {
        NovaMapKernel kernel = map(newton(Samples.THREE_ROOTS, 1, 0), new NovaStart.AtRoot(0), 100);
        SampleGrid grid = grid(-0.35, 0, 2, 50);
        TileData whole = compute(kernel, grid);
        TileData part = new TileData(kernel.channels(), 13, 9);
        kernel.compute(new TileRegion(grid, 17, 21, 13, 9), part, Cancellation.NEVER);
        for (int y = 0; y < 9; y++) {
            for (int x = 0; x < 13; x++) {
                assertEquals(whole.shorts(ITERATIONS)[(21 + y) * 50 + 17 + x], part.shorts(ITERATIONS)[y * 13 + x]);
                assertEquals(whole.bytes(ROOT)[(21 + y) * 50 + 17 + x], part.bytes(ROOT)[y * 13 + x]);
            }
        }
        assertThrows(IllegalArgumentException.class,
                () -> kernel.compute(new TileRegion(grid, 0, 0, 5, 5), part, Cancellation.NEVER));
    }

    @Test
    void stopsWithinARowWhenCancelled() {
        NovaKernel kernel = picture(newton(UNEVEN, 1, 0), -0.46, 0.03, 100);
        AtomicInteger rows = new AtomicInteger();
        TileData data = new TileData(kernel.channels(), 10, 10);
        assertFalse(kernel.compute(new TileRegion(grid(0, 0, 4, 10), 0, 0, 10, 10), data, () -> rows.incrementAndGet() > 3));
        assertEquals(4, rows.get());
    }

    /** See {@link KernelVersionTest}. The start points depend on {@link CriticalPoint}, so that is covered, too. */
    @ParameterizedTest
    @CsvSource({"1, 0, 4107168891, 732787777", "0.9, 0.4, 2748335896, 823282721", "0.6, 0, 2371631724, 389887549"})
    void calculatesTheSameAsEver(double aRe, double aIm, long picture, long map) {
        NewtonFormula newton = newton(UNEVEN, aRe, aIm);
        SampleGrid grid = grid(0.013, -0.027, 4.1, 96);
        String message = "The kernel calculates other values than before. If that is intended, raise the kernel version of both Nova "
                + "fractals, and then put the new checksum here";
        assertEquals(picture, checksum(compute(picture(newton, -0.46, 0.03, 60), grid)), message);
        assertEquals(map, checksum(compute(map(newton, new NovaStart.AtRoot(0), 60), grid)), message);
        assertEquals(1, NovaFractal.INSTANCE.kernelVersion(), "The checksums belong to this version");
        assertEquals(1, NovaMapFractal.INSTANCE.kernelVersion(), "The checksums belong to this version");
    }

    private static long checksum(TileData data) {
        int size = data.width() * data.height();
        ByteBuffer bytes = ByteBuffer.allocate(size * 15);
        for (int i = 0; i < size; i++) {
            bytes.put(data.bytes(ROOT)[i]).putShort(data.shorts(ITERATIONS)[i]).putFloat(data.floats(Z_RE)[i])
                    .putFloat(data.floats(Z_IM)[i]).putFloat(data.floats(MAX_ABS)[i]);
        }
        CRC32 checksum = new CRC32();
        checksum.update(bytes.flip());
        return checksum.getValue();
    }
}

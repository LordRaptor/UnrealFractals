package lu.unreal.fractals.fractal.newton;

import lu.unreal.fractals.engine.Cancellation;
import lu.unreal.fractals.engine.SampleGrid;
import lu.unreal.fractals.engine.TileData;
import lu.unreal.fractals.engine.TileKernel;
import lu.unreal.fractals.engine.TileRegion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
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

class NewtonMapKernelTest {

    private static final double EPSILON = NewtonParameters.DEFAULT_EPSILON;
    private static final List<Root> TWO = List.of(new Root(-1, 0), new Root(1, 0));
    private static final List<Root> THREE = List.of(new Root(1, 0), new Root(-0.5, 0.75), new Root(0.3, 1.9));
    private static final List<Root> WITH_EQUAL_ONES = List.of(new Root(-1, 0), new Root(1, 0.2), new Root(1, 0.2));

    private static NewtonMapFormula map(List<Root> fixed, int root, double aRe, double aIm) {
        return new NewtonMapFormula(new NewtonFormula(fixed, aRe, aIm, EPSILON), root);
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

    private static int rootAt(NewtonMapFormula map, int limit, double re, double im) {
        return computeAt(new NewtonMapKernel(map, limit), re, im).bytes(ROOT)[0];
    }

    private static SampleGrid grid(double centerRe, double centerIm, double height, int size) {
        return new SampleGrid(centerRe, centerIm, height / size, size, size);
    }

    /** With 50 digits. Where a tiny change of the position gives something else, rounding decides, so those are left out. */
    @ParameterizedTest
    @CsvSource({"1, 0", "0.7, 0", "0.9, 0.3", "1.5, -0.4"})
    void matchesTheReference(double aRe, double aIm) {
        for (NewtonMapFormula map : List.of(map(TWO, 1, aRe, aIm), map(THREE, 0, aRe, aIm), map(THREE, 3, aRe, aIm),
                map(WITH_EQUAL_ONES, 1, aRe, aIm))) {
            SampleGrid grid = grid(0.1, 0.2, 6, 14);
            TileData data = compute(new NewtonMapKernel(map, 60), grid);
            AtomicInteger stable = new AtomicInteger();
            IntStream.range(0, 14 * 14).parallel().forEach(i -> {
                double re = grid.re(i % 14);
                double im = grid.im(i / 14);
                ReferenceNewton.Outcome expected = reference(map, re, im);
                for (double[] near : new double[][]{{1e-9, 0}, {-1e-9, 0}, {0, 1e-9}, {0, -1e-9}}) {
                    ReferenceNewton.Outcome other = reference(map, re + near[0], im + near[1]);
                    if (other.root() != expected.root() || other.iterations() != expected.iterations()) {
                        return;
                    }
                }
                stable.incrementAndGet();
                assertEquals(expected.root(), data.bytes(ROOT)[i], "sample " + i);
                assertEquals(expected.iterations(), Short.toUnsignedInt(data.shorts(ITERATIONS)[i]), "sample " + i);
                if (expected.root() >= 0) {
                    assertEquals(expected.re(), data.floats(Z_RE)[i], 1e-5 * Math.max(1, Math.abs(expected.re())));
                    assertEquals(expected.im(), data.floats(Z_IM)[i], 1e-5 * Math.max(1, Math.abs(expected.im())));
                }
            });
            assertTrue(stable.get() >= 110, "Only " + stable + " points are stable");
        }
    }

    private static ReferenceNewton.Outcome reference(NewtonMapFormula map, double re, double im) {
        List<Root> all = new ArrayList<>(map.fixed().roots());
        all.add(map.root(), new Root(re, im));
        double startRe = all.stream().mapToDouble(Root::re).sum() / all.size();
        double startIm = all.stream().mapToDouble(Root::im).sum() / all.size();
        return ReferenceNewton.iterate(new NewtonParameters(all, map.fixed().aRe(), map.fixed().aIm(), 60, EPSILON), startRe, startIm);
    }

    /** This is what the link between the two sides promises. The number of steps can differ by one, as for Nova without c. */
    @ParameterizedTest
    @CsvSource({"1, 0", "0.7, 0", "0.9, 0.4", "1.6, 0.2"})
    void aPointOfTheMapIsThePictureAtTheAverage(double aRe, double aIm) {
        for (NewtonMapFormula map : List.of(map(TWO, 2, aRe, aIm), map(THREE, 1, aRe, aIm), map(WITH_EQUAL_ONES, 0, aRe, aIm))) {
            SampleGrid grid = grid(0.03, 0.05, 7, 40);
            TileData data = compute(new NewtonMapKernel(map, 300), grid);
            for (int i = 0; i < 40 * 40; i++) {
                double re = grid.re(i % 40);
                double im = grid.im(i / 40);
                NewtonKernel picture = new NewtonKernel(map.at(new Root(re, im)).withIterationLimit(300));
                Root start = map.start(re, im);
                TileData one = computeAt(picture, start.re(), start.im());
                assertEquals(one.bytes(ROOT)[0], data.bytes(ROOT)[i]);
                assertEquals(one.shorts(ITERATIONS)[0], data.shorts(ITERATIONS)[i], 1);
            }
        }
    }

    /** The "hidden Mandelbrot set" of the video: a disc with a smaller one above it. */
    @Test
    void someThirdRootsNeverLetItSettle() {
        for (int root = 0; root < 3; root++) {
            NewtonMapFormula map = map(TWO, root, 1, 0);
            TileData inside = computeAt(new NewtonMapKernel(map, 5000), 0, 2.95);
            assertEquals(NOT_CONVERGED, inside.bytes(ROOT)[0]);
            assertEquals(5000, inside.shorts(ITERATIONS)[0]);
            assertEquals(NOT_CONVERGED, rootAt(map, 5000, 0, -2.95), "mirrored");
            assertTrue(rootAt(map, 5000, 0.05, 2.95) >= 0);
            assertTrue(rootAt(map, 5000, 0, 2.9) >= 0);
        }
        int black = 0;
        for (byte root : compute(new NewtonMapKernel(map(TWO, 2, 1, 0), 1000), grid(0, 2.95, 0.2, 100)).bytes(ROOT)) {
            black += root == NOT_CONVERGED ? 1 : 0;
        }
        assertEquals(290, black, 60, "about 3% of this square");
    }

    @Test
    void anotherAAlsoHasBlackAreas() {
        int black = 0;
        for (byte root : compute(new NewtonMapKernel(map(TWO, 2, 1.3, 0), 1000), grid(0, 0, 8, 400)).bytes(ROOT)) {
            black += root == NOT_CONVERGED ? 1 : 0;
        }
        assertTrue(black > 0);
    }

    /** Why there is a hint: this picture has a black area, but the average is not in it. */
    @Test
    void withFourRootsTheMapMissesBlackAreas() {
        NewtonMapFormula map = map(List.of(new Root(-1, 0), new Root(1, 0), new Root(0, 2)), 3, 1, 0);
        Root position = new Root(2.0331040606487365, 2.286675996592633);
        assertTrue(rootAt(map, 5000, position.re(), position.im()) >= 0);
        NewtonKernel picture = new NewtonKernel(map.at(position).withIterationLimit(5000));
        // The zeros of p'', which a cycle has to attract. For w = z - average, p'' is 12 w^2 + 2 e.
        Root average = map.start(position.re(), position.im());
        Root e = new Root(0, 0);
        List<Root> shifted = map.at(position).roots().stream()
                .map(root -> new Root(root.re() - average.re(), root.im() - average.im())).toList();
        for (int i = 0; i < 4; i++) {
            for (int k = 0; k < i; k++) {
                Root a = shifted.get(i);
                Root b = shifted.get(k);
                e = new Root(e.re() + a.re() * b.re() - a.im() * b.im(), e.im() + a.re() * b.im() + a.im() * b.re());
            }
        }
        double size = Math.sqrt(Math.hypot(e.re(), e.im()) / 6);
        double angle = Math.atan2(-e.im(), -e.re()) / 2;
        long black = IntStream.of(1, -1).filter(sign -> computeAt(picture, average.re() + sign * size * Math.cos(angle),
                average.im() + sign * size * Math.sin(angle)).bytes(ROOT)[0] == NOT_CONVERGED).count();
        assertEquals(1, black);
    }

    /** Then both are one root of multiplicity 2, and the color is that of the first one, as in the picture. */
    @Test
    void theRootCanBeExactlyOnAnother() {
        for (int root = 0; root < 3; root++) {
            NewtonMapFormula map = map(TWO, root, 1, 0);
            assertEquals(map.at(new Root(1, 0)).roots().indexOf(new Root(1, 0)), rootAt(map, 100, 1, 0));
            assertEquals(map.at(new Root(-1, 0)).roots().indexOf(new Root(-1, 0)), rootAt(map, 100, -1, 0));
        }
        assertEquals(0, rootAt(map(List.of(new Root(1, 1), new Root(1, 1)), 1, 1, 0), 100, 1, 1), "all of them");
        assertEquals(0, computeAt(new NewtonMapKernel(map(List.of(new Root(1, 1), new Root(1, 1)), 1, 1, 0), 100), 1, 1)
                .shorts(ITERATIONS)[0]);
    }

    /** It ends at the root that is moved, wherever that is. */
    @Test
    void theMovedRootHasItsOwnIndex() {
        for (int root = 0; root < 3; root++) {
            assertEquals(root, rootAt(map(TWO, root, 1, 0), 100, 0, 0.1));
        }
    }

    /** The average of two is where a step is not defined. Rounding must not make a pattern of that. */
    @Test
    void withFewerThanThreeRootsThereIsNothing() {
        for (NewtonMapFormula map : List.of(map(List.of(new Root(-0.5, Math.sqrt(0.75))), 0, 1, 0),
                map(List.of(), 0, 1, 0), map(List.of(), NewtonMapFormula.NONE, 1, 0))) {
            TileData data = compute(new NewtonMapKernel(map, 100), grid(-0.5, 0, 6, 90));
            for (int i = 0; i < 90 * 90; i++) {
                assertEquals(UNDEFINED, data.bytes(ROOT)[i]);
                assertEquals(0, data.shorts(ITERATIONS)[i]);
                assertEquals(0, data.floats(Z_RE)[i]);
            }
        }
    }

    @Test
    void withANothingEverSettles() {
        for (byte root : compute(new NewtonMapKernel(map(TWO, 2, 0, 0), 50), grid(0, 0, 4, 9)).bytes(ROOT)) {
            assertEquals(NOT_CONVERGED, root);
        }
    }

    @Test
    void survivesExtremeValues() {
        double max = NewtonFormula.MAX_COORDINATE;
        for (List<Root> fixed : List.of(TWO, List.of(new Root(max, max), new Root(-max, max)),
                List.of(new Root(0, 0), new Root(1e-300, 0)), List.of(new Root(1e-160, 0), new Root(0, 1e-160)))) {
            for (double a : new double[]{max, -max, 1, 1e-160, 1e-310, 0}) {
                NewtonMapKernel kernel = new NewtonMapKernel(map(fixed, 1, a, a / 3), 500);
                for (double position : new double[]{1.7e308, 1e300, max, 1, 1e-160, 1e-310, 0}) {
                    TileData data = computeAt(kernel, position, -position);
                    assertTrue(data.bytes(ROOT)[0] >= UNDEFINED && data.bytes(ROOT)[0] < 3);
                    assertTrue(Float.isFinite(data.floats(Z_RE)[0]) && Float.isFinite(data.floats(Z_IM)[0]));
                    assertTrue(Float.isFinite(data.floats(MAX_ABS)[0]));
                    assertTrue(Short.toUnsignedInt(data.shorts(ITERATIONS)[0]) <= 500);
                }
            }
        }
    }

    @Test
    void theHighestLimitIsStoredAsUnsigned() {
        TileData data = computeAt(new NewtonMapKernel(map(TWO, 2, 1, 0), 65_535), 0, 2.95);
        assertEquals(65_535, Short.toUnsignedInt(data.shorts(ITERATIONS)[0]));
        assertThrows(IllegalArgumentException.class, () -> new NewtonMapKernel(map(TWO, 2, 1, 0), 0));
        assertThrows(IllegalArgumentException.class, () -> new NewtonMapKernel(map(TWO, 2, 1, 0), 65_536));
    }

    /** Every tile moves the root for itself, although all threads share the kernel. */
    @Test
    void tilesCanBeCalculatedAtTheSameTime() {
        NewtonMapKernel kernel = new NewtonMapKernel(map(THREE, 1, 1, 0), 200);
        SampleGrid grid = grid(0, 0, 6, 160);
        TileData whole = compute(kernel, grid);
        IntStream.range(0, 256).parallel().forEach(tile -> {
            int x = tile % 16 * 10;
            int y = tile / 16 * 10;
            TileData part = new TileData(kernel.channels(), 10, 10);
            kernel.compute(new TileRegion(grid, x, y, 10, 10), part, Cancellation.NEVER);
            for (int i = 0; i < 100; i++) {
                int index = (y + i / 10) * 160 + x + i % 10;
                assertEquals(whole.bytes(ROOT)[index], part.bytes(ROOT)[i]);
                assertEquals(whole.floats(Z_RE)[index], part.floats(Z_RE)[i]);
            }
        });
    }

    @Test
    void stopsWithinATileWhenCancelled() {
        NewtonMapKernel kernel = new NewtonMapKernel(map(TWO, 2, 1, 0), 100);
        AtomicInteger rows = new AtomicInteger();
        assertFalse(kernel.compute(new TileRegion(grid(0, 0, 4, 10), 0, 0, 10, 10), new TileData(kernel.channels(), 10, 10),
                () -> rows.incrementAndGet() > 3));
        assertEquals(4, rows.get());
    }

    /** See {@link KernelVersionTest}. */
    @ParameterizedTest
    @CsvSource({"1, 0, 286588809", "0.9, 0.4, 1331872679"})
    void calculatesTheSameAsEver(double aRe, double aIm, long expected) {
        TileData data = compute(new NewtonMapKernel(map(THREE, 1, aRe, aIm), 60), grid(0.013, -0.027, 6.1, 96));
        ByteBuffer bytes = ByteBuffer.allocate(96 * 96 * 15);
        for (int i = 0; i < 96 * 96; i++) {
            bytes.put(data.bytes(ROOT)[i]).putShort(data.shorts(ITERATIONS)[i]).putFloat(data.floats(Z_RE)[i])
                    .putFloat(data.floats(Z_IM)[i]).putFloat(data.floats(MAX_ABS)[i]);
        }
        CRC32 checksum = new CRC32();
        checksum.update(bytes.flip());
        assertEquals(expected, checksum.getValue(), "The kernel calculates other values than before. If that is intended, raise the "
                + "kernel version of the map, and then put the new checksum here");
        assertEquals(1, NewtonMapFractal.INSTANCE.kernelVersion(), "The checksums belong to this version");
    }

    @Test
    void differentColumnsDoNotInfluenceEachOther() {
        NewtonMapKernel kernel = new NewtonMapKernel(map(THREE, 2, 1, 0), 100);
        SampleGrid grid = grid(0, 0, 5, 12);
        TileData whole = compute(kernel, grid);
        for (int i = 0; i < 144; i++) {
            assertArrayEquals(new float[]{whole.floats(Z_RE)[i]}, computeAt(kernel, grid.re(i % 12), grid.im(i / 12)).floats(Z_RE));
        }
    }
}

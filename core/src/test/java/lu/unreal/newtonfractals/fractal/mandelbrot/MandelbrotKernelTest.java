package lu.unreal.newtonfractals.fractal.mandelbrot;

import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.engine.Channel;
import lu.unreal.newtonfractals.engine.SampleGrid;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileKernel;
import lu.unreal.newtonfractals.engine.TileRegion;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.escape.EscapeTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.CRC32;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MandelbrotKernelTest {

    private static final int SIZE = 96;

    private static TileData calculate(TileKernel kernel, Viewport viewport, int size) {
        TileData data = new TileData(kernel.channels(), size, size);
        assertTrue(kernel.compute(new TileRegion(viewport.grid(size, size), 0, 0, size, size), data, Cancellation.NEVER));
        return data;
    }

    /** The steps for a single c, or 0 if it does not escape. */
    private static int steps(double re, double im, int limit) {
        SampleGrid grid = new SampleGrid(re, im, 1, 1, 1);
        assertEquals(re, grid.re(0));
        assertEquals(im, grid.im(0));
        TileData data = new TileData(EscapeTime.CHANNELS, 1, 1);
        new MandelbrotKernel(limit).compute(new TileRegion(grid, 0, 0, 1, 1), data, Cancellation.NEVER);
        return Short.toUnsignedInt(data.shorts(EscapeTime.ITERATIONS)[0]);
    }

    /** The definition, as simple as possible: {re, im, steps}. */
    private static double[] reference(double cRe, double cIm, int limit) {
        double re = 0;
        double im = 0;
        for (int n = 1; n <= limit; n++) {
            double nextRe = re * re - im * im + cRe;
            im = re * im + im * re + cIm;
            re = nextRe;
            if (Math.hypot(re, im) > 256) {
                return new double[]{re, im, n};
            }
        }
        return new double[3];
    }

    @ParameterizedTest
    @CsvSource({"-0.6, 0, 2.7, 300", "-0.7453, 0.1127, 0.01, 1000", "-1.7548776662466927, 0, 0.04, 500", "0, 0, 2000, 50",
            "0.25, 0, 0.001, 1000", "-0.75, 0, 0.01, 400"})
    void calculatesTheSameAsTheDefinition(double re, double im, double height, int limit) {
        Viewport viewport = new Viewport(re, im, height);
        TileData data = calculate(new MandelbrotKernel(limit), viewport, SIZE);
        SampleGrid grid = viewport.grid(SIZE, SIZE);
        for (int i = 0; i < SIZE * SIZE; i++) {
            double[] expected = reference(grid.re(i % SIZE), grid.im(i / SIZE), limit);
            String place = grid.re(i % SIZE) + ", " + grid.im(i / SIZE);
            assertEquals(expected[2], Short.toUnsignedInt(data.shorts(EscapeTime.ITERATIONS)[i]), place);
            assertEquals(expected[0], data.floats(EscapeTime.Z_RE)[i], 1e-6 * Math.abs(expected[0]), place);
            assertEquals(expected[1], data.floats(EscapeTime.Z_IM)[i], 1e-6 * Math.abs(expected[1]), place);
        }
    }

    /**
     * Everywhere the shortcuts could be wrong: at the edges of the parts with a formula, in small parts with cycles of many
     * lengths, and where points stay close to an older value for a long time before they escape.
     */
    @ParameterizedTest
    @CsvSource({"-0.6, 0, 2.7", "0.25, 0, 1e-3", "0.25, 0, 1e-7", "0.25, 0, 1e-13", "-0.75, 0, 1e-3", "-0.75, 0, 1e-9",
            "-0.75, 0, 1e-13", "-1.25, 0, 1e-3", "-1.25, 0, 1e-12", "-0.125, 0.649519052838329, 1e-4",
            "-0.125, 0.649519052838329, 1e-13", "0.25, 0.5, 1e-6", "0.25, 0.5, 1e-13", "-0.1225611668766536, 0.7448617666197442, 0.2",
            "-1.3107, 0, 0.02", "-1.7548776662466927, 0, 0.05", "-0.7436438870371587, 0.13182590420531198, 1e-9",
            "-1.9999, 0, 0.001", "-1.4011551890, 0, 1e-6", "0.2549870375144766, 0.0005679790528465, 1e-9"})
    void theShortcutsChangeNothing(double re, double im, double height) {
        Viewport viewport = new Viewport(re, im, height);
        for (int limit : new int[]{1, 7, 8, 9, 100, 3000}) {
            assertSameValues(calculate(new PlainKernel(limit), viewport, SIZE),
                    calculate(new MandelbrotKernel(limit), viewport, SIZE));
        }
    }

    /** The highest possible limit gives an orbit the most time to escape after a cycle was found. */
    @ParameterizedTest
    @CsvSource({"-0.6, 0, 2.7", "0.25, 0, 1e-9", "-0.75, 0, 1e-5", "-0.7436438870371587, 0.13182590420531198, 1e-12"})
    void theShortcutsChangeNothingWithTheHighestLimit(double re, double im, double height) {
        Viewport viewport = new Viewport(re, im, height);
        assertSameValues(calculate(new PlainKernel(65_535), viewport, 40), calculate(new MandelbrotKernel(65_535), viewport, 40));
    }

    private static void assertSameValues(TileData expected, TileData actual) {
        assertArrayEquals(expected.shorts(EscapeTime.ITERATIONS), actual.shorts(EscapeTime.ITERATIONS));
        assertArrayEquals(expected.floats(EscapeTime.Z_RE), actual.floats(EscapeTime.Z_RE));
        assertArrayEquals(expected.floats(EscapeTime.Z_IM), actual.floats(EscapeTime.Z_IM));
    }

    /** Centers of parts with cycles of 1, 2, 3 and 4, and the tips, which are the last points inside. */
    @ParameterizedTest
    @CsvSource({"0, 0", "-1, 0", "-0.1225611668766536, 0.7448617666197442", "-0.1225611668766536, -0.7448617666197442",
            "-1.7548776662466927, 0", "0.2822713907669139, 0.5300606175785253", "-2, 0", "0.25, 0", "0, 1", "0, -1", "-0.75, 0"})
    void knownPointsInsideNeverEscape(double re, double im) {
        assertEquals(EscapeTime.NEVER, steps(re, im, 65_535));
    }

    /** For c = 1, z is 1, 2, 5, 26 and 677. */
    @Test
    void knownPointsOutsideEscape() {
        assertEquals(5, steps(1, 0, 100));
        assertEquals(5, steps(1, 0, 5));
        assertEquals(EscapeTime.NEVER, steps(1, 0, 4));
        assertEquals(1, steps(300, 0, 100));
        assertEquals(1, steps(1e200, 1e200, 100));
        assertTrue(steps(-2.0001, 0, 1000) > 5);
        assertTrue(steps(0.2501, 0, 1000) > 300, "close to the tip it takes about pi / sqrt(distance) steps");
        assertTrue(steps(-0.75, 0.001, 5000) > 3000);
    }

    /** With 40,000 steps, a short is negative. */
    @Test
    void stepsAreUnsigned() {
        int steps = steps(0.25 + 6e-9, 0, 65_535);
        assertTrue(steps > 40_000 && steps < 42_000, "" + steps);
    }

    @Test
    void isSymmetricToTheRealAxis() {
        TileData data = calculate(new MandelbrotKernel(200), new Viewport(-0.6, 0, 2.7), SIZE);
        for (int row = 0; row < SIZE; row++) {
            for (int column = 0; column < SIZE; column++) {
                int here = row * SIZE + column;
                int mirrored = (SIZE - 1 - row) * SIZE + column;
                assertEquals(data.shorts(EscapeTime.ITERATIONS)[here], data.shorts(EscapeTime.ITERATIONS)[mirrored]);
                assertEquals(data.floats(EscapeTime.Z_RE)[here], data.floats(EscapeTime.Z_RE)[mirrored]);
                assertEquals(data.floats(EscapeTime.Z_IM)[here], 0f - data.floats(EscapeTime.Z_IM)[mirrored]);
            }
        }
    }

    @Test
    void tilesFitTogether() {
        SampleGrid grid = new Viewport(-0.7453, 0.1127, 0.01).grid(64, 64);
        MandelbrotKernel kernel = new MandelbrotKernel(500);
        TileData whole = new TileData(kernel.channels(), 64, 64);
        kernel.compute(new TileRegion(grid, 0, 0, 64, 64), whole, Cancellation.NEVER);
        TileData part = new TileData(kernel.channels(), 20, 10);
        kernel.compute(new TileRegion(grid, 30, 40, 20, 10), part, Cancellation.NEVER);
        for (int i = 0; i < 200; i++) {
            int inWhole = (40 + i / 20) * 64 + 30 + i % 20;
            assertEquals(whole.shorts(EscapeTime.ITERATIONS)[inWhole], part.shorts(EscapeTime.ITERATIONS)[i]);
            assertEquals(whole.floats(EscapeTime.Z_RE)[inWhole], part.floats(EscapeTime.Z_RE)[i]);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 5})
    void stopsWhenCancelled(int rows) {
        AtomicInteger asked = new AtomicInteger();
        TileData data = new TileData(EscapeTime.CHANNELS, 10, 10);
        assertFalse(new MandelbrotKernel(100).compute(new TileRegion(Viewport.DEFAULT.grid(10, 10), 0, 0, 10, 10), data,
                () -> asked.getAndIncrement() == rows));
        assertEquals(rows + 1, asked.get());
    }

    @Test
    void refusesDataOfAnotherSize() {
        TileData data = new TileData(EscapeTime.CHANNELS, 9, 10);
        TileRegion region = new TileRegion(Viewport.DEFAULT.grid(10, 10), 0, 0, 10, 10);
        assertThrows(IllegalArgumentException.class, () -> new MandelbrotKernel(9).compute(region, data, Cancellation.NEVER));
    }

    /** Notices when the kernel calculates other values than before. It needs only arithmetic that is the same on every computer. */
    @ParameterizedTest
    @CsvSource({"-0.6, 0.013, 2.7, 3876984920", "-0.7453, 0.1127, 0.01, 2422295787"})
    void calculatesTheSameAsEver(double re, double im, double height, long expected) {
        TileData data = calculate(new MandelbrotKernel(300), new Viewport(re, im, height), SIZE);
        ByteBuffer bytes = ByteBuffer.allocate(SIZE * SIZE * 10);
        for (int i = 0; i < SIZE * SIZE; i++) {
            bytes.putShort(data.shorts(EscapeTime.ITERATIONS)[i]).putFloat(data.floats(EscapeTime.Z_RE)[i])
                    .putFloat(data.floats(EscapeTime.Z_IM)[i]);
        }
        CRC32 checksum = new CRC32();
        checksum.update(bytes.flip());
        assertEquals(expected, checksum.getValue(), "The kernel calculates other values than before. If that is intended, "
                + "raise MandelbrotFractal.kernelVersion(), so that stored renders are not continued with values that do not "
                + "fit, and then put the new checksum here");
        assertEquals(1, MandelbrotFractal.INSTANCE.kernelVersion(), "The checksums belong to this version");
    }
}

package lu.unreal.fractals.fractal.mandelbrot;

import lu.unreal.fractals.engine.Cancellation;
import lu.unreal.fractals.engine.SampleGrid;
import lu.unreal.fractals.engine.TileData;
import lu.unreal.fractals.engine.TileKernel;
import lu.unreal.fractals.engine.TileRegion;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.escape.EscapeTime;
import lu.unreal.fractals.json.FileFormatException;
import lu.unreal.fractals.json.JsonFields;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.ByteBuffer;
import java.util.zip.CRC32;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JuliaKernelTest {

    private static final int SIZE = 96;
    private static final Viewport WHOLE = new Viewport(0, 0, 4);

    private static TileData calculate(TileKernel kernel, Viewport viewport, int size) {
        TileData data = new TileData(EscapeTime.CHANNELS, size, size);
        assertTrue(kernel.compute(new TileRegion(viewport.grid(size, size), 0, 0, size, size), data, Cancellation.NEVER));
        return data;
    }

    private static TileData single(TileKernel kernel, double re, double im) {
        TileData data = new TileData(EscapeTime.CHANNELS, 1, 1);
        kernel.compute(new TileRegion(new SampleGrid(re, im, 1, 1, 1), 0, 0, 1, 1), data, Cancellation.NEVER);
        return data;
    }

    private static int steps(double cRe, double cIm, double re, double im, int limit) {
        return Short.toUnsignedInt(single(new JuliaKernel(cRe, cIm, limit), re, im).shorts(EscapeTime.ITERATIONS)[0]);
    }

    /** The definition, as simple as possible: {re, im, steps}. */
    private static double[] reference(double re, double im, double cRe, double cIm, int limit) {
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
    @CsvSource({"0, 0", "-1, 0", "0, 1", "-0.8, 0.156", "-0.1226, 0.7449", "-0.75, 0", "0.3, 0.5", "-0.390541, -0.586788"})
    void calculatesTheSameAsTheDefinition(double cRe, double cIm) {
        TileData data = calculate(new JuliaKernel(cRe, cIm, 300), WHOLE, SIZE);
        SampleGrid grid = WHOLE.grid(SIZE, SIZE);
        for (int i = 0; i < SIZE * SIZE; i++) {
            double[] expected = reference(grid.re(i % SIZE), grid.im(i / SIZE), cRe, cIm, 300);
            String place = grid.re(i % SIZE) + ", " + grid.im(i / SIZE);
            assertEquals(expected[2], Short.toUnsignedInt(data.shorts(EscapeTime.ITERATIONS)[i]), place);
            assertEquals(expected[0], data.floats(EscapeTime.Z_RE)[i], 1e-6 * Math.abs(expected[0]), place);
            assertEquals(expected[1], data.floats(EscapeTime.Z_IM)[i], 1e-6 * Math.abs(expected[1]), place);
        }
    }

    /**
     * With c = 0.25 orbits creep, with -0.75 they settle very slowly, and with c just outside of the Mandelbrot set they stay
     * close to older values for long before they escape.
     */
    @ParameterizedTest
    @CsvSource({"0, 0", "-1, 0", "0, 1", "0.25, 0", "0.2501, 0", "-0.75, 0", "-0.75, 0.001", "-0.8, 0.156", "-0.1226, 0.7449",
            "-0.390541, -0.586788", "-2, 0", "0.5, 0"})
    void theShortcutChangesNothing(double cRe, double cIm) {
        JuliaFractal.Parameter c = new JuliaFractal.Parameter(cRe, cIm);
        for (Viewport viewport : new Viewport[]{WHOLE, new Viewport(0.5, 0, 1e-6), new Viewport(0, 0, 1e-9)}) {
            for (int limit : new int[]{1, 7, 8, 9, 100, 3000}) {
                TileData expected = calculate(new PlainKernel(c, limit), viewport, SIZE);
                TileData actual = calculate(new JuliaKernel(cRe, cIm, limit), viewport, SIZE);
                assertArrayEquals(expected.shorts(EscapeTime.ITERATIONS), actual.shorts(EscapeTime.ITERATIONS));
                assertArrayEquals(expected.floats(EscapeTime.Z_RE), actual.floats(EscapeTime.Z_RE));
                assertArrayEquals(expected.floats(EscapeTime.Z_IM), actual.floats(EscapeTime.Z_IM));
            }
        }
    }

    /** For c = -4, 2 leads to 0, which then escapes. Only for the Mandelbrot set 0 is an older value from the beginning. */
    @Test
    void reachingZeroIsNoCycle() {
        assertEquals(EscapeTime.NEVER, steps(-1, 0, 1, 0, 1000), "0 and -1 take turns");
        assertEquals(steps(-4, 0, 0, 0, 1000) + 1, steps(-4, 0, 2, 0, 1000), "2 * 2 - 4 = 0");
    }

    @Test
    void forZeroItIsTheUnitDisc() {
        assertEquals(EscapeTime.NEVER, steps(0, 0, 1, 0, 60_000));
        assertEquals(EscapeTime.NEVER, steps(0, 0, 0, -1, 60_000));
        SampleGrid grid = WHOLE.grid(SIZE, SIZE);
        TileData data = calculate(new JuliaKernel(0, 0, 1000), WHOLE, SIZE);
        for (int i = 0; i < SIZE * SIZE; i++) {
            boolean inside = Math.hypot(grid.re(i % SIZE), grid.im(i / SIZE)) <= 1;
            assertEquals(inside, data.shorts(EscapeTime.ITERATIONS)[i] == EscapeTime.NEVER);
        }
    }

    @Test
    void knownPointsForMinusOne() {
        double golden = (1 + Math.sqrt(5)) / 2; // stays where it is, but repels everything near it
        assertEquals(EscapeTime.NEVER, steps(-1, 0, 0, 0, 60_000));
        assertEquals(EscapeTime.NEVER, steps(-1, 0, -1.6, 0, 60_000));
        assertTrue(steps(-1, 0, golden + 1e-6, 0, 1000) > 10);
        assertTrue(steps(-1, 0, 1.7, 0, 1000) > 0);
    }

    /** A dendrite is infinitely thin, so nearly every sample is outside. 0 belongs to it: it leads to i, i - 1, -i, i - 1... */
    @Test
    void forTheDendriteThereIsNoInside() {
        assertEquals(EscapeTime.NEVER, steps(0, 1, 0, 0, 60_000));
        TileData data = calculate(new JuliaKernel(0, 1, 5000), new Viewport(0.0001, 0.0003, 3.1), SIZE);
        for (short iterations : data.shorts(EscapeTime.ITERATIONS)) {
            assertTrue(iterations != EscapeTime.NEVER);
        }
    }

    @ParameterizedTest
    @CsvSource({"-0.8, 0.156", "0, 1", "-0.1226, 0.7449"})
    void isSymmetricToThePointZero(double cRe, double cIm) {
        TileData data = calculate(new JuliaKernel(cRe, cIm, 500), WHOLE, SIZE);
        int last = SIZE * SIZE - 1;
        for (int i = 0; i <= last; i++) {
            assertEquals(data.shorts(EscapeTime.ITERATIONS)[i], data.shorts(EscapeTime.ITERATIONS)[last - i]);
            assertEquals(data.floats(EscapeTime.Z_RE)[i], data.floats(EscapeTime.Z_RE)[last - i]);
            assertEquals(data.floats(EscapeTime.Z_IM)[i], data.floats(EscapeTime.Z_IM)[last - i]);
        }
    }

    /** This is what links the two sides: the Mandelbrot set asks what becomes of 0. */
    @Test
    void atZeroItAgreesWithTheMap() {
        MandelbrotKernel map = new MandelbrotKernel(700);
        for (double cRe = -2.2; cRe < 0.8; cRe += 0.037) {
            for (double cIm = -1.3; cIm < 1.3; cIm += 0.043) {
                TileData onTheMap = single(map, cRe, cIm);
                TileData atZero = single(new JuliaKernel(cRe, cIm, 700), 0, 0);
                assertArrayEquals(onTheMap.shorts(EscapeTime.ITERATIONS), atZero.shorts(EscapeTime.ITERATIONS));
                assertArrayEquals(onTheMap.floats(EscapeTime.Z_RE), atZero.floats(EscapeTime.Z_RE));
                assertArrayEquals(onTheMap.floats(EscapeTime.Z_IM), atZero.floats(EscapeTime.Z_IM));
            }
        }
    }

    @Test
    void stopsWhenCancelled() {
        TileData data = new TileData(EscapeTime.CHANNELS, 10, 10);
        assertFalse(new JuliaKernel(0, 0, 100).compute(new TileRegion(WHOLE.grid(10, 10), 0, 0, 10, 10), data, () -> true));
    }

    @Test
    void parametersSurviveAsJson() throws Exception {
        JuliaFractal julia = JuliaFractal.INSTANCE;
        JuliaFractal.Parameter c = new JuliaFractal.Parameter(-0.1 - 0.2, 1.0 / 3);
        assertEquals("{\"cRe\":-0.30000000000000004,\"cIm\":0.3333333333333333}", julia.writeParameters(c).toString());
        assertEquals(c, julia.readParameters(JsonFields.of(julia.writeParameters(c))));
        assertEquals(new JuliaFractal.Parameter(0, 0), new JuliaFractal.Parameter(-0.0, -0.0), "the same picture");
        for (String wrong : new String[]{"{}", "{\"cRe\":0}", "{\"cRe\":0,\"cIm\":1001}", "{\"cRe\":0,\"cIm\":\"1\"}"}) {
            assertThrows(FileFormatException.class, () -> julia.readParameters(JsonFields.parse(wrong)));
        }
        assertThrows(IllegalArgumentException.class, () -> new JuliaFractal.Parameter(Double.NaN, 0));
    }

    /** See {@link MandelbrotKernelTest}. */
    @ParameterizedTest
    @CsvSource({"-0.8, 0.156, 3492136030", "-0.1226, 0.7449, 4193669454"})
    void calculatesTheSameAsEver(double cRe, double cIm, long expected) {
        TileData data = calculate(new JuliaKernel(cRe, cIm, 300), new Viewport(0.1, 0.013, 2.7), SIZE);
        ByteBuffer bytes = ByteBuffer.allocate(SIZE * SIZE * 10);
        for (int i = 0; i < SIZE * SIZE; i++) {
            bytes.putShort(data.shorts(EscapeTime.ITERATIONS)[i]).putFloat(data.floats(EscapeTime.Z_RE)[i])
                    .putFloat(data.floats(EscapeTime.Z_IM)[i]);
        }
        CRC32 checksum = new CRC32();
        checksum.update(bytes.flip());
        assertEquals(expected, checksum.getValue(), "The kernel calculates other values than before. If that is intended, "
                + "raise JuliaFractal.kernelVersion(), and then put the new checksum here");
        assertEquals(1, JuliaFractal.INSTANCE.kernelVersion(), "The checksums belong to this version");
    }
}

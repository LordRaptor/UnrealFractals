package lu.unreal.newtonfractals.fractal.newton;

import lu.unreal.newtonfractals.coloring.SettingValues;
import lu.unreal.newtonfractals.engine.TileData;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static lu.unreal.newtonfractals.fractal.newton.Samples.brightness;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Compares the fast models with the formulas of the old project, written down as they were there. */
class ClassicModelsTest {

    private static final PeriodicModel PERIODIC = PeriodicModel.INSTANCE;
    private static final SmoothModel SMOOTH = SmoothModel.INSTANCE;
    private static final GrayscaleModel GRAY = GrayscaleModel.INSTANCE;

    private final SettingValues periodic = SettingValues.defaults(PERIODIC);
    private final SettingValues smooth = SettingValues.defaults(SMOOTH);
    private final SettingValues gray = SettingValues.defaults(GRAY);

    /** From AbstractNewtonColorModel, NewtonPixel, PeriodicColorModel, SmoothColorModel and SmoothGrayPeriodicColorModel. */
    private static final class Old {

        static int periodic(double re, double im, long count, double maxAbs) {
            long limitedCount = Math.min(count, 100);
            float sat = (float) ((Math.sin((limitedCount / 64.0) * Math.PI + (Math.PI / 2.0)) + 1.0) / 2.0);
            return hsbToRgb(hue(re, im), clamp01(sat), applySinAndNormalize(maxAbs, 1.0 / Math.PI));
        }

        static int smooth(double re, double im, long count, double maxAbs, int iterationLimit, float baseHue,
                          float brightnessMultiplier) {
            float sat = (float) ((Math.sin((count / (double) iterationLimit) * Math.PI + (Math.PI / 2.0)) + 1.0) / 2.0);
            float brightness = brightnessMultiplier * ((float) Math.cos(maxAbs + Math.PI) + 1f) / 2f;
            return hsbToRgb(baseHue + hue(re, im), clamp01(sat), clamp01(brightness));
        }

        static int gray(double maxAbs, double frequency) {
            return hsbToRgb(0.5f, 0, applySinAndNormalize(maxAbs, frequency));
        }

        private static float hue(double re, double im) {
            double angle = Math.atan2(im, re);
            if (angle < 0) {
                angle = (2 * Math.PI) + angle;
            }
            return (float) (angle / (2 * Math.PI));
        }

        private static float applySinAndNormalize(double value, double frequency) {
            double a = value * frequency * Math.PI - (Math.PI / 2.0);
            return (float) (Math.sin(a) + 1.0) / 2f;
        }

        private static float clamp01(float value) {
            return Math.min(Math.max(0f, value), 1f);
        }

        /** The definition of java.awt.Color.HSBtoRGB, which is in a module that this project does not use. */
        private static int hsbToRgb(float hue, float saturation, float brightness) {
            float h = (hue - (float) Math.floor(hue)) * 6.0f;
            float f = h - (float) Math.floor(h);
            int v = level(brightness);
            int p = level(brightness * (1.0f - saturation));
            int q = level(brightness * (1.0f - saturation * f));
            int t = level(brightness * (1.0f - (saturation * (1.0f - f))));
            return switch ((int) h) {
                case 0 -> rgb(v, t, p);
                case 1 -> rgb(q, v, p);
                case 2 -> rgb(p, v, t);
                case 3 -> rgb(p, q, v);
                case 4 -> rgb(t, p, v);
                default -> rgb(v, p, q);
            };
        }

        private static int level(float value) {
            return (int) (value * 255.0f + 0.5f);
        }

        private static int rgb(int red, int green, int blue) {
            return 0xFF000000 | red << 16 | green << 8 | blue;
        }
    }

    private static void assertClose(int expected, int actual, String sample) {
        assertEquals(0xFF, actual >>> 24);
        for (int shift = 0; shift <= 16; shift += 8) {
            assertTrue(Math.abs((expected >> shift & 0xFF) - (actual >> shift & 0xFF)) <= 1,
                    () -> String.format("%08x instead of %08x for %s", actual, expected, sample));
        }
    }

    @Test
    void theColorsAreThoseOfTheOldProject() {
        Random random = new Random(6);
        SettingValues like64 = smooth.with(SmoothModel.SATURATION_PERIOD, 64.0).with(SmoothModel.HUE_SHIFT, 90.0)
                .with(SmoothModel.BRIGHTNESS, 2.5);
        SettingValues grayLarge = gray.with(GrayscaleModel.WAVE_SPEED, 2.5);
        for (int i = 0; i < 20_000; i++) {
            float re = (float) (random.nextGaussian() * 2);
            float im = (float) (random.nextGaussian() * 2);
            int count = random.nextInt(i % 10 == 0 ? 65_536 : 150);
            float maxAbs = (float) Math.exp(random.nextDouble(-3, i % 10 == 0 ? 13 : 4));
            String sample = re + " " + im + " " + count + " " + maxAbs;
            assertClose(Old.periodic(re, im, count, maxAbs),
                    Samples.color(PERIODIC, periodic, 0, count, re, im, maxAbs), sample);
            assertClose(Old.gray(maxAbs, 1 / Math.PI), Samples.color(GRAY, gray, 0, count, re, im, maxAbs), sample);
            assertClose(Old.gray(maxAbs, 2.5 / Math.PI), Samples.color(GRAY, grayLarge, 0, count, re, im, maxAbs), sample);
            if (i % 10 == 0) { // creating these takes longer
                assertClose(Old.smooth(re, im, count, maxAbs, 500, 0, 1),
                        Samples.color(SMOOTH, smooth, 0, count, re, im, maxAbs), sample);
                assertClose(Old.smooth(re, im, count, maxAbs, 64, 0.25f, 2.5f),
                        Samples.color(SMOOTH, like64, 0, count, re, im, maxAbs), sample);
            }
        }
    }

    @Test
    void aRootOnThePositiveAxisHasOneColor() {
        for (double noise : new double[]{0, -0.0, 1e-7, -1e-7, 1e-12, -1e-12, -9e-4}) {
            assertEquals(0, ClassicColoring.angle(1, (float) noise), 1e-6, "noise " + noise);
        }
        assertEquals(0.25f, ClassicColoring.angle(0, 1));
        assertEquals(0.5f, ClassicColoring.angle(-1, 0));
        assertEquals(0.75f, ClassicColoring.angle(-0f, -1));
        assertEquals(0.5f, ClassicColoring.angle(-1, -1e-7f), 1e-6);
        assertEquals(1 - 0.01 / (2 * Math.PI), ClassicColoring.angle(1, -0.01f), 1e-4, "but others keep theirs");
    }

    @Test
    void aRootAtZeroHasOneColor() {
        Random random = new Random(1);
        for (int i = 0; i < 100; i++) {
            assertEquals(0, ClassicColoring.angle((float) random.nextGaussian() * 1e-6f, (float) random.nextGaussian() * 1e-6f));
        }
    }

    /** All angles of the final z of a real calculation, where one root is at 0 and one on the positive axis. */
    @Test
    void everyRootHasExactlyOneHue() {
        TileData data = Samples.calculate(new NewtonParameters(List.of(new Root(0, 0), new Root(1.3, 0), new Root(-1, 1)),
                0.9, 0.2, 500, 1e-6), 64);
        float[] expected = {0, 0, 0.375f};
        for (int i = 0; i < 64 * 64; i++) {
            int root = data.bytes(NewtonKernel.ROOT)[i];
            if (root >= 0) {
                assertEquals(expected[root], ClassicColoring.angle(data.floats(NewtonKernel.Z_RE)[i],
                        data.floats(NewtonKernel.Z_IM)[i]), 1e-3);
            }
        }
    }

    @Test
    void theLastIterationLimitsTheSaturation() {
        SettingValues values = periodic.with(PeriodicModel.SATURATION_PERIOD, 10.0);
        double white = Math.PI; // the brightest ring
        assertEquals(0xFFFFFFFF, Samples.color(PERIODIC, values, 0, 10, 1, 0, white));
        assertEquals(0xFFFF0000, Samples.color(PERIODIC, values, 0, 20, 1, 0, white));
        values = values.with(PeriodicModel.MAX_ITERATIONS, 10.0);
        assertEquals(0xFFFFFFFF, Samples.color(PERIODIC, values, 0, 20, 1, 0, white));
        assertEquals(0xFF0000FF, Samples.color(PERIODIC, periodic.with(PeriodicModel.HUE_SHIFT, 240.0), 0, 0, 1, 0, white));
        assertEquals(0xFFFF0000, Samples.color(PERIODIC, periodic.with(PeriodicModel.HUE_SHIFT, 360.0), 0, 0, 1, 0, white));
    }

    @Test
    void grayCanBeInverted() {
        SettingValues inverted = gray.with(GrayscaleModel.INVERTED, true);
        assertEquals(255, brightness(Samples.color(GRAY, inverted, 0, 1, 0, 0, 0)));
        assertEquals(0, brightness(Samples.color(GRAY, inverted, 0, 1, 0, 0, Math.PI)));
    }
}

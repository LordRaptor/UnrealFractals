package lu.unreal.newtonfractals.fractal.escape;

import lu.unreal.newtonfractals.coloring.ColorListSetting.ReadyMade;
import lu.unreal.newtonfractals.coloring.ColorModel;
import lu.unreal.newtonfractals.coloring.Gradient;
import lu.unreal.newtonfractals.coloring.SettingValues;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.fractal.mandelbrot.MandelbrotFractal;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Both color models for escape time. */
class PaletteModelTest {

    private static final PaletteModel PALETTE = PaletteModel.INSTANCE;
    private static final SettingValues DEFAULTS = SettingValues.defaults(PALETTE);

    private static int color(ColorModel model, SettingValues values, int iterations, double zRe, double zIm) {
        TileData data = new TileData(EscapeTime.CHANNELS, 1, 1);
        data.shorts(EscapeTime.ITERATIONS)[0] = (short) iterations;
        data.floats(EscapeTime.Z_RE)[0] = (float) zRe;
        data.floats(EscapeTime.Z_IM)[0] = (float) zIm;
        int[] argb = new int[1];
        model.createColoring(values, MandelbrotFractal.DEFINITION).color(data, argb);
        return argb[0];
    }

    /** With |z| = radius², the smooth number of iterations is the whole one. */
    private static int colorAfter(SettingValues values, int iterations) {
        return color(PALETTE, values, iterations, 256 * 256, 0);
    }

    private static int distance(int argb, int other) {
        int largest = 0;
        for (int shift = 0; shift < 24; shift += 8) {
            largest = Math.max(largest, Math.abs((argb >> shift & 0xFF) - (other >> shift & 0xFF)));
        }
        return largest;
    }

    @Test
    void theInsideHasItsOwnColor() {
        assertEquals(0xFF000000, color(PALETTE, DEFAULTS, 0, 0, 0));
        SettingValues red = DEFAULTS.with(EscapeColoring.INSIDE, 0xFF0000);
        assertEquals(0xFFFF0000, color(PALETTE, red, 0, 0, 0));
        assertEquals(colorAfter(DEFAULTS, 1), colorAfter(red, 1));
    }

    /** Where a point escapes one step later, the number of iterations and z both change, but not the color. */
    @Test
    void thereIsNoEdgeWhereTheNumberOfIterationsChanges() {
        for (int n : new int[]{1, 2, 10, 1000, 40_000, 65_534}) {
            assertEquals(n + 1, EscapeColoring.smooth(n, 256.01f, 0), 0.001);
            assertEquals(n + 1, EscapeColoring.smooth(n + 1, 255.99f * 255.99f, 0), 0.001);
        }
        double before = 100;
        for (double z = 256 * 256; z >= 256; z *= 0.999) {
            double smooth = EscapeColoring.smooth(99, (float) (z * 0.6), (float) (-z * 0.8));
            assertEquals(100 - Math.log(Math.log(z) / Math.log(256)) / Math.log(2), smooth, 0.0005);
            assertTrue(smooth >= before - 1.0011 && smooth <= 100.001, "" + smooth);
        }
        assertEquals(0, EscapeColoring.smooth(1, Float.MAX_VALUE, Float.MAX_VALUE), "not negative");
    }

    /** All kinds of growth begin again after the same number of iterations, but then need more and more. */
    @Test
    void repeatsAfterTheLength() {
        SettingValues linear = DEFAULTS.with(EscapeColoring.LENGTH, 20.0).with(EscapeColoring.GROWTH, EscapeColoring.LINEAR);
        assertEquals(colorAfter(linear, 7), colorAfter(linear, 27), "linear");
        assertEquals(colorAfter(linear, 7), colorAfter(linear, 20_007));
        SettingValues root = linear.with(EscapeColoring.GROWTH, EscapeColoring.SQUARE_ROOT);
        SettingValues logarithmic = linear.with(EscapeColoring.GROWTH, EscapeColoring.LOGARITHMIC);
        int first = 0xFF000000 | DEFAULTS.get(PaletteModel.COLORS).getFirst();
        for (int n : new int[]{20, 80, 180, 2000}) {
            assertTrue(distance(first, colorAfter(root, n)) <= 2, "" + n);
        }
        for (int n : new int[]{20, 60, 140, 20_460}) {
            assertTrue(distance(first, colorAfter(logarithmic, n)) <= 2, "" + n);
        }
        assertTrue(distance(first, colorAfter(root, 40)) > 20);
        assertTrue(distance(first, colorAfter(logarithmic, 40)) > 20);
    }

    @Test
    void theShiftMovesTheColorsAlong() {
        SettingValues linear = DEFAULTS.with(EscapeColoring.LENGTH, 20.0).with(EscapeColoring.GROWTH, EscapeColoring.LINEAR);
        assertEquals(colorAfter(linear, 9), colorAfter(linear.with(EscapeColoring.SHIFT, 0.25), 4));
        assertEquals(colorAfter(linear, 9), colorAfter(linear.with(EscapeColoring.SHIFT, 1.0), 9));
    }

    /** Neighbors in the table are so similar that no bands can be seen. */
    @Test
    void theReadyMadePalettesAreSmooth() {
        for (ReadyMade palette : PaletteModel.COLORS.readyMade()) {
            int[] colors = Gradient.repeating(palette.colors(), EscapeColoring.STEPS);
            for (int i = 0; i < colors.length; i++) {
                assertTrue(distance(colors[i], colors[(i + 1) % colors.length]) <= 2, palette.name() + " at " + i);
            }
        }
    }

    @Test
    void onePaletteOnlyChangesInBrightness() {
        ReadyMade gray = readyMade("Black and white");
        for (int argb : Gradient.repeating(gray.colors(), 200)) {
            assertEquals(argb >> 16 & 0xFF, argb >> 8 & 0xFF, 1);
            assertEquals(argb >> 8 & 0xFF, argb & 0xFF, 1);
        }
    }

    /**
     * Each color of the palette is still clearly another one for people who see red and green alike. For comparison, the test
     * shows that this is not the case for any palette.
     */
    @Test
    void onePaletteCanBeToldApartWithAColorDeficiency() {
        assertTrue(smallestDifference(readyMade("Blue and yellow (color-blind safe)").colors()) > 60);
        assertTrue(smallestDifference(List.of(0xD7263D, 0x4C8A2B)) < 60, "red and green");
    }

    private static ReadyMade readyMade(String name) {
        return PaletteModel.COLORS.readyMade().stream().filter(palette -> palette.name().equals(name)).findFirst().orElseThrow();
    }

    /** Between any two colors, as someone without red or without green receptors sees them (Machado and others, 2009). */
    private static double smallestDifference(List<Integer> colors) {
        double[][] protanopia = {{0.152286, 1.052583, -0.204868}, {0.114503, 0.786281, 0.099216}, {-0.003882, -0.048116, 1.051998}};
        double[][] deuteranopia = {{0.367322, 0.860646, -0.227968}, {0.280085, 0.672501, 0.047413}, {-0.011820, 0.042940, 0.968881}};
        double smallest = Double.MAX_VALUE;
        for (double[][] seen : List.of(protanopia, deuteranopia)) {
            for (int i = 0; i < colors.size(); i++) {
                for (int k = 0; k < i; k++) {
                    double[] a = transform(seen, colors.get(i));
                    double[] b = transform(seen, colors.get(k));
                    smallest = Math.min(smallest, Math.hypot(Math.hypot(a[0] - b[0], a[1] - b[1]), a[2] - b[2]));
                }
            }
        }
        return smallest;
    }

    /** The matrices are for linear light, but the distance is that of the codes, which is closer to what the eye sees. */
    private static double[] transform(double[][] matrix, int rgb) {
        double[] linear = new double[3];
        for (int i = 0; i < 3; i++) {
            linear[i] = Math.pow((rgb >> 16 - 8 * i & 0xFF) / 255.0, 2.2);
        }
        double[] result = new double[3];
        for (int i = 0; i < 3; i++) {
            double sum = matrix[i][0] * linear[0] + matrix[i][1] * linear[1] + matrix[i][2] * linear[2];
            result[i] = 255 * Math.pow(Math.clamp(sum, 0, 1), 1 / 2.2);
        }
        return result;
    }

    @Test
    void grayscaleHasTheSameRings() {
        EscapeGrayscaleModel model = EscapeGrayscaleModel.INSTANCE;
        SettingValues values = SettingValues.defaults(model).with(EscapeColoring.LENGTH, 20.0)
                .with(EscapeColoring.GROWTH, EscapeColoring.LINEAR);
        assertEquals(0xFFFFFFFF, color(model, values, 10, 65536, 0));
        assertTrue(distance(0xFF000000, color(model, values, 20, 65536, 0)) <= 1);
        SettingValues inverted = values.with(EscapeGrayscaleModel.INVERTED, true);
        assertTrue(distance(0xFF000000, color(model, inverted, 10, 65536, 0)) <= 1);
        assertEquals(0xFF000000, color(model, inverted, 0, 0, 0), "the inside keeps its color");
    }
}

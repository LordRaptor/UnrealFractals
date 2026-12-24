package lu.unreal.newtonfractals.fractal.escape;

import lu.unreal.newtonfractals.coloring.ChoiceSetting;
import lu.unreal.newtonfractals.coloring.ColorSetting;
import lu.unreal.newtonfractals.coloring.NumberSetting;
import lu.unreal.newtonfractals.coloring.NumberSetting.Slider;
import lu.unreal.newtonfractals.coloring.SettingValues;
import lu.unreal.newtonfractals.engine.TileColoring;
import lu.unreal.newtonfractals.engine.TileData;

import java.util.List;

/**
 * Colors that repeat, and how they follow the iterations. What all color models for escape time have in common.
 *
 * <p>The number of iterations is made smooth with the distance of the last z: {@code n + 1 - log2(ln|z| / ln(radius))}. It changes
 * without a jump where n changes, so there are no bands.
 */
final class EscapeColoring implements TileColoring {

    static final ChoiceSetting.Option LINEAR = new ChoiceSetting.Option("linear", "Linear");
    static final ChoiceSetting.Option SQUARE_ROOT = new ChoiceSetting.Option("square-root", "Square root");
    static final ChoiceSetting.Option LOGARITHMIC = new ChoiceSetting.Option("logarithmic", "Logarithmic");
    static final ChoiceSetting GROWTH = new ChoiceSetting("growth", "Growth",
            "How the colors follow the iterations. Linear repeats them evenly. With the others, every repetition takes more "
                    + "iterations than the one before, which keeps deep zooms calm.",
            List.of(LINEAR, SQUARE_ROOT, LOGARITHMIC), SQUARE_ROOT);
    static final NumberSetting LENGTH = new NumberSetting("length", "Repeat after",
            "The number of iterations after which the colors begin again for the first time", 1, 10_000, 1, 80.0,
            Slider.LOGARITHMIC);
    static final NumberSetting SHIFT = new NumberSetting("shift", "Shift",
            "Moves all colors along, by a part of their length", 0, 1, 0.01, 0.0, Slider.LINEAR);
    static final ColorSetting INSIDE = new ColorSetting("inside", "Inside",
            "Where a point did not escape within the iteration limit", 0x000000);

    /** Colors in a table until they repeat. Enough that two neighbors are hardly ever different. */
    static final int STEPS = 4096;

    private static final int OPAQUE = 0xFF000000;

    /**
     * The smooth part is looked up by the leading bits of |z|² as a {@code float}: the exponent and 9 more. That is exact to
     * 0.0003 iterations. The first entry is for the square of the radius, the last for the largest float.
     */
    private static final int SHIFT_OF_BITS = 14;
    private static final int FIRST_ENTRY =
            Float.floatToRawIntBits((float) (EscapeTime.RADIUS * EscapeTime.RADIUS)) >> SHIFT_OF_BITS;
    private static final float[] SMOOTH_PART = smoothPart();

    private final int[] colors;
    private final int inside;
    private final ChoiceSetting.Option growth;
    private final double perIteration;
    private final double shift;

    /**
     * @param values of a model that has all settings of this class
     * @param colors {@link #STEPS} opaque colors
     */
    EscapeColoring(SettingValues values, int[] colors) {
        this.colors = colors;
        inside = OPAQUE | values.get(INSIDE);
        growth = values.get(GROWTH);
        perIteration = 1 / values.get(LENGTH);
        shift = values.get(SHIFT);
    }

    private static float[] smoothPart() {
        int entries = (Float.floatToRawIntBits(Float.MAX_VALUE) >> SHIFT_OF_BITS) - FIRST_ENTRY + 1;
        float[] table = new float[entries];
        double radius = Math.log(EscapeTime.RADIUS * EscapeTime.RADIUS);
        for (int i = 0; i < entries; i++) {
            double middle = Float.intBitsToFloat((FIRST_ENTRY + i << SHIFT_OF_BITS) + (1 << SHIFT_OF_BITS - 1));
            table[i] = (float) (1 - Math.log(Math.log(middle) / radius) / Math.log(2));
        }
        return table;
    }

    /** @param iterations at least 1 */
    static double smooth(int iterations, float zRe, float zIm) {
        int entry = (Float.floatToRawIntBits(zRe * zRe + zIm * zIm) >> SHIFT_OF_BITS) - FIRST_ENTRY;
        // Far outside, where a single step is more than enough, this could become negative.
        return Math.max(0, iterations + SMOOTH_PART[Math.clamp(entry, 0, SMOOTH_PART.length - 1)]);
    }

    /** How often the colors have repeated after this many iterations. All kinds of growth begin at 0 and meet again at 1. */
    private double repetitions(double iterations) {
        double linear = iterations * perIteration;
        if (growth == SQUARE_ROOT) {
            return Math.sqrt(linear);
        }
        return growth == LINEAR ? linear : Math.log(1 + linear) * (1 / Math.log(2));
    }

    @Override
    public void color(TileData data, int[] argb) {
        final short[] iterations = data.shorts(EscapeTime.ITERATIONS);
        final float[] zRe = data.floats(EscapeTime.Z_RE);
        final float[] zIm = data.floats(EscapeTime.Z_IM);
        final int[] colors = this.colors;
        for (int i = 0; i < iterations.length; i++) {
            int n = iterations[i];
            if (n == EscapeTime.NEVER) {
                argb[i] = inside;
                continue;
            }
            double position = repetitions(smooth(n & 0xFFFF, zRe[i], zIm[i])) + shift;
            argb[i] = colors[(int) ((position - (long) position) * STEPS)];
        }
    }
}

package lu.unreal.newtonfractals.fractal.newton;

import lu.unreal.newtonfractals.coloring.ChoiceSetting;
import lu.unreal.newtonfractals.coloring.ColorModel;
import lu.unreal.newtonfractals.coloring.FlagSetting;
import lu.unreal.newtonfractals.coloring.NumberSetting;
import lu.unreal.newtonfractals.coloring.NumberSetting.Slider;
import lu.unreal.newtonfractals.coloring.Setting;
import lu.unreal.newtonfractals.coloring.SettingValues;
import lu.unreal.newtonfractals.engine.Channel;
import lu.unreal.newtonfractals.engine.TileColoring;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.fractal.FractalDefinition;

import java.util.List;
import java.util.stream.IntStream;

/**
 * One color for each root, darker the more iterations it took to get there, or the further the orbit went away.
 *
 * <p>The shade of a value v is {@code x / (1 + x)} with {@code x = (v / half) ^ contrast}. It depends on ratios instead of
 * differences, so 5 and 10 iterations can be told apart as well as 50 and 100, and slow fractals do not become black.
 * Iterations that only A and multiple roots cause are left out, see {@link EvenedIterations}.
 *
 * <p>Of roots at the same position, only the color of the first one appears, because the kernel reports the lowest index for
 * all of them.
 */
public final class ByRootModel implements ColorModel {

    public static final ByRootModel INSTANCE = new ByRootModel();

    static final ChoiceSetting.Option BY_ITERATIONS = new ChoiceSetting.Option("iterations", "Iterations");
    static final ChoiceSetting.Option BY_DISTANCE = new ChoiceSetting.Option("distance", "Distance");
    static final ChoiceSetting.Option BY_BOTH = new ChoiceSetting.Option("both", "Both");
    static final ChoiceSetting SHADE_BY = new ChoiceSetting("shadeBy", "Shade by",
            "What makes a color darker: the number of iterations, the largest distance from 0 on the way to the root, or both",
            List.of(BY_ITERATIONS, BY_DISTANCE, BY_BOTH), BY_ITERATIONS);
    static final FlagSetting EVEN_OUT = new FlagSetting("evenOut", "Even out A",
            "Does not count the iterations that A and multiple roots only add at the end, so that they change the shape and "
                    + "hardly the brightness. Not used when shading by distance.", true);
    static final NumberSetting STRENGTH = new NumberSetting("strength", "Shading",
            "How dark the darkest shade is: 0 for plain colors, 1 for black", 0, 1, 0.01, 0.85, Slider.LINEAR);
    static final NumberSetting CONTRAST = new NumberSetting("contrast", "Contrast",
            "How quickly the shade changes around its middle", 0.2, 5, 0.05, 1.4, Slider.LOGARITHMIC);
    static final NumberSetting HALF_ITERATIONS = new NumberSetting("halfIterations", "Middle iterations",
            "The number of iterations with the middle shade. More makes the picture brighter. "
                    + "Not used when shading by distance.", 1, 1000, 1, 30.0,
            Slider.LOGARITHMIC);
    static final NumberSetting HALF_DISTANCE = new NumberSetting("halfDistance", "Middle distance",
            "The distance with the middle shade. More makes the picture brighter. "
                    + "Not used when shading by iterations.", 0.1, 1000, 0.1, 10.0,
            Slider.LOGARITHMIC);

    /** The hues follow the golden angle, which keeps any number of them well apart. */
    private static final double FIRST_HUE = 0.57;
    private static final double HUE_STEP = 0.381966;
    private static final double[] SATURATIONS = {0.68, 0.9, 0.42};

    private ByRootModel() {
    }

    @Override
    public String id() {
        return "by-root";
    }

    @Override
    public String displayName() {
        return "By root";
    }

    @Override
    public List<Channel> channels() {
        return List.of(NewtonKernel.ROOT, NewtonKernel.ITERATIONS, NewtonKernel.MAX_ABS);
    }

    @Override
    public List<Setting<?>> settings() {
        return List.of(NewtonColors.ROOT_COLORS, SHADE_BY, EVEN_OUT, STRENGTH, CONTRAST, HALF_ITERATIONS, HALF_DISTANCE,
                NewtonColors.UNCONVERGED, NewtonColors.UNDEFINED);
    }

    @Override
    public TileColoring createColoring(SettingValues values, FractalDefinition<?> definition) {
        return new ByRoot(values, (NewtonFormula) definition.parameters());
    }

    /** One of {@link NewtonParameters#MAX_ROOTS} distinct colors for new roots, and for all roots without a color. */
    public static int defaultColor(int index) {
        double hue = (FIRST_HUE + index * HUE_STEP) % 1;
        double saturation = SATURATIONS[index / 8 % SATURATIONS.length];
        return channel(5, hue, saturation) << 16 | channel(3, hue, saturation) << 8 | channel(1, hue, saturation);
    }

    /** One channel of the brightest color with this hue and saturation: 5 for red, 3 for green, 1 for blue. */
    private static int channel(int offset, double hue, double saturation) {
        double k = (offset + hue * 6) % 6;
        return (int) Math.round(255 * (1 - saturation * Math.clamp(Math.min(k, 4 - k), 0, 1)));
    }

    private static final class ByRoot implements TileColoring {

        /** Brightness is one of this many levels. */
        private static final int LEVELS = 256;

        /** Up to here, every number of iterations has its own entry in the table. */
        private static final int EXACT_ITERATIONS = 4096;

        /** Above that, this many share one, which are steps of less than 0.4%. */
        private static final int ITERATIONS_PER_ENTRY = 16;
        private static final int ITERATION_ENTRIES = EXACT_ITERATIONS
                + (0x10000 - EXACT_ITERATIONS) / ITERATIONS_PER_ENTRY;

        /**
         * Distances are looked up by the leading bits of the {@code float}: the exponent and 8 more, which are steps of less
         * than 0.4%. The table covers 2^-10 to 2^30; what is outside has the first or last shade.
         */
        private static final int DISTANCE_SHIFT = 15;
        private static final int FIRST_DISTANCE = Float.floatToRawIntBits(0x1p-10f) >> DISTANCE_SHIFT;
        private static final int DISTANCES = (Float.floatToRawIntBits(0x1p30f) >> DISTANCE_SHIFT) - FIRST_DISTANCE;

        /** The colors at root * LEVELS + level; the last level is the full color. */
        private final int[] shades = new int[NewtonParameters.MAX_ROOTS * LEVELS];
        /**
         * From 0 for the darkest to 1; null if not used. There is one table of ITERATION_ENTRIES for each multiplicity of a
         * root, or for all together.
         */
        private final float[] lightByIterations;
        /** Where the table of each root begins. */
        private final int[] iterationTables = new int[NewtonParameters.MAX_ROOTS];
        private final float[] lightByDistance;
        private final int unconverged;
        private final int undefined;

        ByRoot(SettingValues values, NewtonFormula formula) {
            unconverged = NewtonColors.unconverged(values);
            undefined = NewtonColors.undefined(values);
            List<Integer> colors = values.get(NewtonColors.ROOT_COLORS);
            double strength = values.get(STRENGTH);
            for (int root = 0; root < NewtonParameters.MAX_ROOTS; root++) {
                int rgb = root < colors.size() ? colors.get(root) : defaultColor(root);
                for (int level = 0; level < LEVELS; level++) {
                    double brightness = 1 - strength * (1 - level / (LEVELS - 1.0));
                    shades[root * LEVELS + level] = NewtonColors.OPAQUE | scale(rgb >> 16, brightness) << 16
                            | scale(rgb >> 8, brightness) << 8 | scale(rgb, brightness);
                }
            }
            ChoiceSetting.Option shadeBy = values.get(SHADE_BY);
            double contrast = values.get(CONTRAST);
            if (shadeBy.equals(BY_DISTANCE)) {
                lightByIterations = null;
            } else {
                lightByIterations = createLightByIterations(values, formula, contrast);
            }
            if (shadeBy.equals(BY_ITERATIONS)) {
                lightByDistance = null;
            } else {
                lightByDistance = new float[DISTANCES];
                for (int i = 0; i < DISTANCES; i++) {
                    float distance = Float.intBitsToFloat(FIRST_DISTANCE + i << DISTANCE_SHIFT);
                    lightByDistance[i] = light(distance, values.get(HALF_DISTANCE), contrast);
                }
            }
        }

        private float[] createLightByIterations(SettingValues values, NewtonFormula formula, double contrast) {
            double half = values.get(HALF_ITERATIONS);
            if (!values.get(EVEN_OUT)) {
                float[] light = new float[ITERATION_ENTRIES];
                for (int i = 0; i < ITERATION_ENTRIES; i++) {
                    light[i] = light(iterations(i), half, contrast);
                }
                return light;
            }
            EvenedIterations evened = new EvenedIterations(formula);
            int[] multiplicities = IntStream.range(0, NewtonParameters.MAX_ROOTS).map(evened::multiplicity).toArray();
            int[] different = IntStream.of(multiplicities).distinct().toArray();
            float[] light = new float[different.length * ITERATION_ENTRIES];
            for (int table = 0; table < different.length; table++) {
                int start = table * ITERATION_ENTRIES;
                EvenedIterations.Correction correction = evened.correction(different[table]);
                for (int i = 0; i < ITERATION_ENTRIES; i++) {
                    light[start + i] = light(correction.apply(iterations(i)), half, contrast);
                }
                for (int root = 0; root < iterationTables.length; root++) {
                    if (multiplicities[root] == different[table]) {
                        iterationTables[root] = start;
                    }
                }
            }
            return light;
        }

        /** The first number of iterations that uses this entry of a table. */
        private static int iterations(int entry) {
            return entry < EXACT_ITERATIONS ? entry
                    : EXACT_ITERATIONS + (entry - EXACT_ITERATIONS) * ITERATIONS_PER_ENTRY;
        }

        private static int scale(int channel, double brightness) {
            return (int) Math.round((channel & 0xFF) * brightness);
        }

        private static float light(double value, double half, double contrast) {
            return (float) (1 / (1 + Math.pow(value / half, contrast)));
        }

        @Override
        public void color(TileData data, int[] argb) {
            if (lightByDistance == null) {
                colorByIterations(data, argb);
            } else if (lightByIterations == null) {
                colorByDistance(data, argb);
            } else {
                colorByBoth(data, argb);
            }
        }

        private void colorByIterations(TileData data, int[] argb) {
            final byte[] roots = data.bytes(NewtonKernel.ROOT);
            final short[] iterations = data.shorts(NewtonKernel.ITERATIONS);
            final int[] shades = this.shades;
            final float[] light = lightByIterations;
            final int[] tables = iterationTables;
            for (int i = 0; i < roots.length; i++) {
                int root = roots[i];
                argb[i] = root < 0 ? missing(root)
                        : shades[root * LEVELS + level(light[tables[root] + iterationIndex(iterations[i] & 0xFFFF)])];
            }
        }

        private void colorByDistance(TileData data, int[] argb) {
            final byte[] roots = data.bytes(NewtonKernel.ROOT);
            final float[] maxAbs = data.floats(NewtonKernel.MAX_ABS);
            final int[] shades = this.shades;
            final float[] light = lightByDistance;
            for (int i = 0; i < roots.length; i++) {
                int root = roots[i];
                argb[i] = root < 0 ? missing(root) : shades[root * LEVELS + level(light[distanceIndex(maxAbs[i])])];
            }
        }

        private void colorByBoth(TileData data, int[] argb) {
            final byte[] roots = data.bytes(NewtonKernel.ROOT);
            final short[] iterations = data.shorts(NewtonKernel.ITERATIONS);
            final float[] maxAbs = data.floats(NewtonKernel.MAX_ABS);
            final int[] shades = this.shades;
            final float[] light1 = lightByIterations;
            final int[] tables = iterationTables;
            final float[] light2 = lightByDistance;
            for (int i = 0; i < roots.length; i++) {
                int root = roots[i];
                argb[i] = root < 0 ? missing(root) : shades[root * LEVELS
                        + level(light1[tables[root] + iterationIndex(iterations[i] & 0xFFFF)]
                        * light2[distanceIndex(maxAbs[i])])];
            }
        }

        private int missing(int root) {
            return root == NewtonKernel.UNDEFINED ? undefined : unconverged;
        }

        private static int level(float light) {
            return (int) (light * (LEVELS - 1) + 0.5f);
        }

        private static int iterationIndex(int n) {
            return n < EXACT_ITERATIONS ? n : EXACT_ITERATIONS + (n - EXACT_ITERATIONS) / ITERATIONS_PER_ENTRY;
        }

        private static int distanceIndex(float distance) {
            int index = (Float.floatToRawIntBits(distance) >> DISTANCE_SHIFT) - FIRST_DISTANCE;
            return Math.clamp(index, 0, DISTANCES - 1);
        }
    }
}

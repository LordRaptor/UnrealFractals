package lu.unreal.newtonfractals.fractal.newton;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import lu.unreal.newtonfractals.engine.TileColoring;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.fractal.ColoringSettings;
import lu.unreal.newtonfractals.json.FileFormatException;
import lu.unreal.newtonfractals.json.JsonFields;

import java.util.ArrayList;
import java.util.List;

/**
 * One color for each root, darker the more iterations it took to get there. Samples that did not converge or are
 * undefined are black. The shade depends only on the iterations of the sample, never on the iteration limit.
 *
 * <p>Colors are given as 0xRRGGBB. Of roots at the same position, only the color of the first one appears, because the
 * kernel reports the lowest index for all of them.
 */
public final class RootColoring implements TileColoring {

    /** Identifies this color model in files. */
    public static final String ID = "by-root";

    private static final String ROOT_COLORS = "rootColors";
    private static final int BLACK = 0xFF000000;

    /** From this many iterations on, the shade no longer changes. */
    private static final int SHADES = 256;
    /** Iterations after which the variable part of the brightness has dropped to about a third. */
    private static final double FADE = 14;
    private static final double DARKEST = 0.18;
    private static final double[] BRIGHTNESS = createBrightness();

    /** The hues follow the golden angle, which keeps any number of them well apart. */
    private static final double FIRST_HUE = 0.57;
    private static final double HUE_STEP = 0.381966;
    private static final double[] SATURATIONS = {0.68, 0.9, 0.42};

    /** Color of root r after n iterations, at r * SHADES + n. */
    private final int[] shades;

    /** @param rootColors one for each root of the kernel, in the same order */
    public RootColoring(List<Integer> rootColors) {
        shades = new int[rootColors.size() * SHADES];
        for (int root = 0; root < rootColors.size(); root++) {
            int rgb = rootColors.get(root);
            for (int n = 0; n < SHADES; n++) {
                shades[root * SHADES + n] = BLACK | shade(rgb >> 16, n) << 16 | shade(rgb >> 8, n) << 8 | shade(rgb, n);
            }
        }
    }

    /** One of {@link NewtonParameters#MAX_ROOTS} distinct colors to choose from for new roots. */
    public static int defaultColor(int index) {
        double hue = (FIRST_HUE + index * HUE_STEP) % 1;
        double saturation = SATURATIONS[index / 8 % SATURATIONS.length];
        return channel(5, hue, saturation) << 16 | channel(3, hue, saturation) << 8 | channel(1, hue, saturation);
    }

    public static ColoringSettings toSettings(List<Integer> rootColors) {
        JsonArray colors = new JsonArray();
        rootColors.forEach(rgb -> colors.add(String.format("#%06x", rgb)));
        JsonObject settings = new JsonObject();
        settings.add(ROOT_COLORS, colors);
        return new ColoringSettings(ID, settings);
    }

    /** Reads the colors from {@link #toSettings}, which must be as many as there are roots. */
    public static List<Integer> fromSettings(ColoringSettings coloring, int roots) throws FileFormatException {
        if (!coloring.model().equals(ID)) {
            throw new FileFormatException("This version of the app does not know the color model \"" + coloring.model() + "\"");
        }
        List<Integer> colors = new ArrayList<>();
        for (String text : JsonFields.of(coloring.settings()).strings(ROOT_COLORS)) {
            if (!text.matches("#[0-9a-fA-F]{6}")) {
                throw new FileFormatException("\"" + text + "\" is not a color such as \"#4a8fd6\"");
            }
            colors.add(Integer.parseInt(text.substring(1), 16));
        }
        if (colors.size() != roots) {
            throw new FileFormatException("There are " + roots + " roots, but " + colors.size() + " root colors");
        }
        return colors;
    }

    @Override
    public void color(TileData data, int[] argb) {
        final byte[] roots = data.bytes(NewtonKernel.ROOT);
        final short[] iterations = data.shorts(NewtonKernel.ITERATIONS);
        final int[] shades = this.shades;
        for (int i = 0; i < roots.length; i++) {
            int root = roots[i];
            argb[i] = root < 0 ? BLACK : shades[root * SHADES + Math.min(iterations[i] & 0xFFFF, SHADES - 1)];
        }
    }

    private static int shade(int channel, int iterations) {
        return (int) Math.round((channel & 0xFF) * BRIGHTNESS[iterations]);
    }

    private static double[] createBrightness() {
        double[] brightness = new double[SHADES];
        for (int n = 0; n < SHADES; n++) {
            brightness[n] = DARKEST + (1 - DARKEST) * Math.exp(-n / FADE);
        }
        return brightness;
    }

    /** One channel of the brightest color with this hue and saturation: 5 for red, 3 for green, 1 for blue. */
    private static int channel(int offset, double hue, double saturation) {
        double k = (offset + hue * 6) % 6;
        return (int) Math.round(255 * (1 - saturation * Math.clamp(Math.min(k, 4 - k), 0, 1)));
    }
}

package lu.unreal.newtonfractals.fractal.newton;

import lu.unreal.newtonfractals.engine.TileColoring;
import lu.unreal.newtonfractals.engine.TileData;

/**
 * A distinct color for each root, darker the more iterations it took to get there. Samples that did not converge or are
 * undefined are black. The shade depends only on the iterations of the sample, never on the iteration limit.
 */
public final class RootColoring implements TileColoring {

    private static final int BLACK = 0xFF000000;

    /** From this many iterations on, the shade no longer changes. */
    private static final int SHADES = 256;
    /** Iterations after which the variable part of the brightness has dropped to about a third. */
    private static final double FADE = 14;
    private static final double DARKEST = 0.18;

    /** The hues follow the golden angle, which keeps any number of them well apart. */
    private static final double FIRST_HUE = 0.57;
    private static final double HUE_STEP = 0.381966;
    private static final double[] SATURATIONS = {0.68, 0.9, 0.42};

    /** Color of root r after n iterations, at r * SHADES + n. */
    private static final int[] COLORS = createColors();

    @Override
    public void color(TileData data, int[] argb) {
        final byte[] roots = data.bytes(NewtonKernel.ROOT);
        final short[] iterations = data.shorts(NewtonKernel.ITERATIONS);
        final int[] colors = COLORS;
        for (int i = 0; i < roots.length; i++) {
            int root = roots[i];
            argb[i] = root < 0 ? BLACK : colors[root * SHADES + Math.min(iterations[i] & 0xFFFF, SHADES - 1)];
        }
    }

    private static int[] createColors() {
        int[] colors = new int[NewtonParameters.MAX_ROOTS * SHADES];
        for (int root = 0; root < NewtonParameters.MAX_ROOTS; root++) {
            double hue = (FIRST_HUE + root * HUE_STEP) % 1;
            double saturation = SATURATIONS[root / 8 % SATURATIONS.length];
            for (int n = 0; n < SHADES; n++) {
                double brightness = DARKEST + (1 - DARKEST) * Math.exp(-n / FADE);
                colors[root * SHADES + n] = BLACK
                        | channel(5, hue, saturation, brightness) << 16
                        | channel(3, hue, saturation, brightness) << 8
                        | channel(1, hue, saturation, brightness);
            }
        }
        return colors;
    }

    /** One channel of a color given as hue, saturation and brightness: 5 for red, 3 for green, 1 for blue. */
    private static int channel(int offset, double hue, double saturation, double brightness) {
        double k = (offset + hue * 6) % 6;
        double value = brightness * (1 - saturation * Math.clamp(Math.min(k, 4 - k), 0, 1));
        return (int) Math.round(value * 255);
    }
}

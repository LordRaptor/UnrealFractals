package lu.unreal.newtonfractals.coloring;

import java.util.List;

/**
 * Blends colors that follow each other and begin again after the last one.
 *
 * <p>The blending happens in the Oklab color space, where equal distances look about equal. Between blue and yellow, for
 * example, the plain average of the codes would be a dark, muddy gray. The curve through the colors has no corners, because the eye
 * sees every corner as a line, and it never goes beyond the two colors that it connects.
 */
public final class Gradient {

    private Gradient() {
    }

    /**
     * Color number {@code k * steps / colors.size()} is exactly color k.
     *
     * @param colors at least one, as 0xRRGGBB
     * @param steps  how many colors to make until the list begins again
     * @return opaque colors as 0xAARRGGBB
     */
    public static int[] repeating(List<Integer> colors, int steps) {
        int count = colors.size();
        double[][] stops = colors.stream().map(Gradient::toLab).toArray(double[][]::new);
        double[][] slopes = new double[count][3];
        for (int i = 0; i < count; i++) {
            for (int part = 0; part < 3; part++) {
                double before = stops[i][part] - stops[Math.floorMod(i - 1, count)][part];
                double after = stops[(i + 1) % count][part] - stops[i][part];
                // The harmonic mean keeps the curve between the colors. At a highest or lowest value it has to be level.
                slopes[i][part] = before * after <= 0 ? 0 : 2 * before * after / (before + after);
            }
        }
        int[] blended = new int[steps];
        double[] lab = new double[3];
        for (int step = 0; step < steps; step++) {
            double position = (double) step * count / steps;
            int from = Math.min((int) position, count - 1);
            int to = (from + 1) % count;
            double t = position - from;
            for (int part = 0; part < 3; part++) {
                double difference = stops[to][part] - stops[from][part];
                double startSlope = slopes[from][part];
                double endSlope = slopes[to][part];
                lab[part] = stops[from][part] + t * (startSlope + t * (3 * difference - 2 * startSlope - endSlope
                        + t * (startSlope + endSlope - 2 * difference)));
            }
            blended[step] = 0xFF000000 | toRgb(lab);
        }
        return blended;
    }

    // The numbers are from https://bottosson.github.io/posts/oklab

    private static double[] toLab(int rgb) {
        double red = toLinear(rgb >> 16 & 0xFF);
        double green = toLinear(rgb >> 8 & 0xFF);
        double blue = toLinear(rgb & 0xFF);
        double l = Math.cbrt(0.4122214708 * red + 0.5363325363 * green + 0.0514459929 * blue);
        double m = Math.cbrt(0.2119034982 * red + 0.6806995451 * green + 0.1073969566 * blue);
        double s = Math.cbrt(0.0883024619 * red + 0.2817188376 * green + 0.6299787005 * blue);
        return new double[]{0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s,
                1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s,
                0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s};
    }

    private static int toRgb(double[] lab) {
        double l = cube(lab[0] + 0.3963377774 * lab[1] + 0.2158037573 * lab[2]);
        double m = cube(lab[0] - 0.1055613458 * lab[1] - 0.0638541728 * lab[2]);
        double s = cube(lab[0] - 0.0894841775 * lab[1] - 1.2914855480 * lab[2]);
        return toCode(4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s) << 16
                | toCode(-1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s) << 8
                | toCode(-0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s);
    }

    private static double cube(double x) {
        return x * x * x;
    }

    private static double toLinear(int code) {
        double value = code / 255.0;
        return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
    }

    private static int toCode(double linear) {
        double value = Math.clamp(linear, 0, 1); // blends of strong colors can leave what a screen can show
        double code = value <= 0.0031308 ? 12.92 * value : 1.055 * Math.pow(value, 1 / 2.4) - 0.055;
        return (int) Math.round(255 * code);
    }
}

package lu.unreal.newtonfractals.engine;

/** Averages the colored samples of each pixel in linear light, so that fine detail keeps its brightness. */
public final class Downsampler {

    /** Most samples per pixel in each direction. */
    public static final int MAX_SAMPLES_PER_SIDE = 4;

    /** Linear light is stored as 0 to 65535, fine enough to tell even the darkest sRGB values apart. */
    private static final int LINEAR_MAX = 0xFFFF;
    private static final int[] TO_LINEAR = new int[256];
    private static final byte[] TO_SRGB = new byte[LINEAR_MAX + 1];

    static {
        for (int i = 0; i < TO_LINEAR.length; i++) {
            double value = i / 255.0;
            double linear = value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
            TO_LINEAR[i] = (int) Math.round(linear * LINEAR_MAX);
        }
        for (int i = 0; i < TO_SRGB.length; i++) {
            double linear = i / (double) LINEAR_MAX;
            double value = linear <= 0.0031308 ? linear * 12.92 : 1.055 * Math.pow(linear, 1 / 2.4) - 0.055;
            TO_SRGB[i] = (byte) Math.round(value * 255);
        }
    }

    private Downsampler() {
    }

    /**
     * Averages a block of an image, such as a tile or a horizontal band. The alpha of the samples is ignored; the result
     * is opaque.
     *
     * @param samples        {@code width * samplesPerSide} colors per row, in {@code height * samplesPerSide} rows
     * @param width          width of the block in output pixels
     * @param height         height of the block in output pixels
     * @param samplesPerSide 1 to 4
     * @param out            receives the pixels
     * @param offset         index of the first pixel in {@code out}
     * @param stride         distance between the starts of two rows in {@code out}
     */
    public static void average(int[] samples, int width, int height, int samplesPerSide,
                               int[] out, int offset, int stride) {
        if (samplesPerSide < 1 || samplesPerSide > MAX_SAMPLES_PER_SIDE) {
            throw new IllegalArgumentException("Samples per side must be 1 to 4: " + samplesPerSide);
        }
        final int[] toLinear = TO_LINEAR;
        final byte[] toSrgb = TO_SRGB;
        final int sampleStride = width * samplesPerSide;
        final int count = samplesPerSide * samplesPerSide;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int red = count / 2; // rounds the division below
                int green = red;
                int blue = red;
                int first = y * samplesPerSide * sampleStride + x * samplesPerSide;
                for (int row = 0; row < samplesPerSide; row++) {
                    for (int i = first; i < first + samplesPerSide; i++) {
                        int color = samples[i];
                        red += toLinear[color >> 16 & 0xFF];
                        green += toLinear[color >> 8 & 0xFF];
                        blue += toLinear[color & 0xFF];
                    }
                    first += sampleStride;
                }
                out[offset + y * stride + x] = 0xFF000000
                        | (toSrgb[red / count] & 0xFF) << 16
                        | (toSrgb[green / count] & 0xFF) << 8
                        | toSrgb[blue / count] & 0xFF;
            }
        }
    }
}

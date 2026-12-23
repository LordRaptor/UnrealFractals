package lu.unreal.newtonfractals.engine;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DownsamplerTest {

    private static final int BLACK = 0xFF000000;
    private static final int WHITE = 0xFFFFFFFF;

    @Test
    void averagesBlackAndWhiteInLinearLight() {
        int[] out = new int[1];
        Downsampler.average(new int[] {BLACK, WHITE, WHITE, BLACK}, 1, 1, 2, out, 0, 1);
        assertEquals(0xFFBCBCBC, out[0]); // 188, not 128
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4})
    void keepsEveryUniformColor(int samplesPerSide) {
        for (int value = 0; value < 256; value++) {
            int color = 0xFF000000 | value << 16 | (255 - value) << 8 | value / 2;
            int[] samples = new int[samplesPerSide * samplesPerSide];
            Arrays.fill(samples, color);
            int[] out = new int[1];
            Downsampler.average(samples, 1, 1, samplesPerSide, out, 0, 1);
            assertEquals(color, out[0]);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {2, 3, 4})
    void matchesTheExactFormula(int samplesPerSide) {
        int width = 5;
        int height = 4;
        int stride = width * samplesPerSide;
        int[] samples = new Random(1).ints(stride * height * samplesPerSide).map(c -> c | 0xFF000000).toArray();
        int[] out = new int[width * height];
        Downsampler.average(samples, width, height, samplesPerSide, out, 0, width);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                for (int shift = 0; shift <= 16; shift += 8) {
                    double sum = 0;
                    for (int i = 0; i < samplesPerSide * samplesPerSide; i++) {
                        int row = y * samplesPerSide + i / samplesPerSide;
                        int column = x * samplesPerSide + i % samplesPerSide;
                        sum += toLinear((samples[row * stride + column] >> shift & 0xFF) / 255.0);
                    }
                    double expected = 255 * toSrgb(sum / (samplesPerSide * samplesPerSide));
                    assertEquals(expected, out[y * width + x] >> shift & 0xFF, 0.51);
                }
            }
        }
    }

    @Test
    void writesABandIntoALargerImage() {
        int[] image = new int[4 * 3];
        Downsampler.average(new int[] {WHITE, BLACK, BLACK, WHITE}, 2, 2, 1, image, 4 + 1, 4);
        assertArrayEquals(new int[] {0, 0, 0, 0, 0, WHITE, BLACK, 0, 0, BLACK, WHITE, 0}, image);
    }

    @Test
    void rejectsUnsupportedSampleCounts() {
        assertThrows(IllegalArgumentException.class, () -> Downsampler.average(new int[0], 1, 1, 0, new int[1], 0, 1));
        assertThrows(IllegalArgumentException.class, () -> Downsampler.average(new int[25], 1, 1, 5, new int[1], 0, 1));
    }

    private static double toLinear(double value) {
        return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
    }

    private static double toSrgb(double value) {
        return value <= 0.0031308 ? value * 12.92 : 1.055 * Math.pow(value, 1 / 2.4) - 0.055;
    }
}

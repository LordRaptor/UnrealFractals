package lu.unreal.newtonfractals.engine;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SampleGridTest {

    private final SampleGrid grid = new SampleGrid(1, 2, 0.5, 4, 2);

    @Test
    void samplesAreAtPixelCenters() {
        assertEquals(0.25, grid.re(0));
        assertEquals(1.75, grid.re(3));
    }

    @Test
    void imaginaryValuesIncreaseUpwards() {
        assertEquals(2.25, grid.im(0));
        assertEquals(1.75, grid.im(1));
    }

    @ParameterizedTest
    @CsvSource({
            "0, 0, 1, 0, 1",
            "0, 0, 1, 1, 0",
            "0, 0, 1, -1, 1",
            "0, 0, 0, 1, 1",
            "0, 0, -1, 1, 1",
            "0, 0, NaN, 1, 1",
            "0, 0, Infinity, 1, 1",
            "NaN, 0, 1, 1, 1",
            "0, Infinity, 1, 1, 1"})
    void rejectsInvalidGrids(double re, double im, double units, int width, int height) {
        assertThrows(IllegalArgumentException.class, () -> new SampleGrid(re, im, units, width, height));
    }

    @ParameterizedTest
    @CsvSource({
            "-1, 0, 1, 1",
            "0, -1, 1, 1",
            "0, 0, 0, 1",
            "0, 0, 1, 0",
            "1, 0, 4, 1",
            "0, 1, 1, 2",
            "2147483647, 0, 2, 1"})
    void rejectsRegionsOutsideTheGrid(int x, int y, int width, int height) {
        assertThrows(IllegalArgumentException.class, () -> new TileRegion(grid, x, y, width, height));
    }
}

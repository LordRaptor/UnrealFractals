package lu.unreal.newtonfractals.engine;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @ParameterizedTest
    @CsvSource({"10, 7, 3", "10, 7, 1", "10, 7, 100", "8, 8, 4"})
    void tilesCoverEverySampleOnce(int width, int height, int tileSize) {
        SampleGrid grid = new SampleGrid(0, 0, 1, width, height);
        int[] covered = new int[width * height];
        for (TileRegion tile : grid.tiles(tileSize)) {
            assertEquals(Math.min(tileSize, width - tile.x()), tile.width());
            assertEquals(Math.min(tileSize, height - tile.y()), tile.height());
            for (int y = tile.y(); y < tile.y() + tile.height(); y++) {
                for (int x = tile.x(); x < tile.x() + tile.width(); x++) {
                    covered[y * width + x]++;
                }
            }
        }
        assertTrue(Arrays.stream(covered).allMatch(count -> count == 1));
    }

    @Test
    void tilesAreOrderedFromTheCenterOutwards() {
        SampleGrid grid = new SampleGrid(0, 0, 1, 50, 30);
        List<TileRegion> tiles = grid.tiles(10);
        assertEquals(new TileRegion(grid, 20, 10, 10, 10), tiles.getFirst());
        double previous = 0;
        for (TileRegion tile : tiles) {
            double distance = Math.hypot(tile.x() + 5 - 25, tile.y() + 5 - 15);
            assertTrue(distance >= previous);
            previous = distance;
        }
    }

    @Test
    void rejectsInvalidTileSize() {
        assertThrows(IllegalArgumentException.class, () -> grid.tiles(0));
    }
}

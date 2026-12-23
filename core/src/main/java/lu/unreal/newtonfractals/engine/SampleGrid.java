package lu.unreal.newtonfractals.engine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Positions of all samples of an image in the complex plane. Samples are at pixel centers, and imaginary values increase
 * upwards, so row 0 has the largest one. Positions come from the index in the whole image, so that tiles join exactly.
 */
public record SampleGrid(double centerRe, double centerIm, double unitsPerSample, int width, int height) {

    public SampleGrid {
        if (!Double.isFinite(centerRe) || !Double.isFinite(centerIm)) {
            throw new IllegalArgumentException("Center must be finite: " + centerRe + ", " + centerIm);
        }
        if (!(unitsPerSample > 0) || !Double.isFinite(unitsPerSample)) {
            throw new IllegalArgumentException("Units per sample must be positive and finite: " + unitsPerSample);
        }
        if (width < 1 || height < 1) {
            throw new IllegalArgumentException("Size must be at least 1x1: " + width + "x" + height);
        }
    }

    public double re(int column) {
        return centerRe + (column + 0.5 - width / 2.0) * unitsPerSample;
    }

    public double im(int row) {
        return centerIm - (row + 0.5 - height / 2.0) * unitsPerSample;
    }

    /** Splits the grid into square tiles, smaller at the right and bottom edges, ordered from the center outwards. */
    public List<TileRegion> tiles(int tileSize) {
        if (tileSize < 1) {
            throw new IllegalArgumentException("Tile size must be at least 1: " + tileSize);
        }
        List<TileRegion> tiles = new ArrayList<>();
        for (int y = 0; y < height; y += Math.min(tileSize, height - y)) {
            for (int x = 0; x < width; x += Math.min(tileSize, width - x)) {
                tiles.add(new TileRegion(this, x, y, Math.min(tileSize, width - x), Math.min(tileSize, height - y)));
            }
        }
        tiles.sort(Comparator.comparingDouble(this::squaredDistanceFromCenter));
        return List.copyOf(tiles);
    }

    private double squaredDistanceFromCenter(TileRegion tile) {
        double dx = tile.x() + tile.width() / 2.0 - width / 2.0;
        double dy = tile.y() + tile.height() / 2.0 - height / 2.0;
        return dx * dx + dy * dy;
    }
}

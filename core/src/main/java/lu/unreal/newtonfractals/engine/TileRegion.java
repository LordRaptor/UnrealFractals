package lu.unreal.newtonfractals.engine;

/** A rectangle of samples within a grid. */
public record TileRegion(SampleGrid grid, int x, int y, int width, int height) {

    public TileRegion {
        if (x < 0 || y < 0 || width < 1 || height < 1
                || width > grid.width() - x || height > grid.height() - y) {
            throw new IllegalArgumentException("Region " + width + "x" + height + " at " + x + ", " + y
                    + " is not inside the " + grid.width() + "x" + grid.height() + " grid");
        }
    }
}

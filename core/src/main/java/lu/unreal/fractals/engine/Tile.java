package lu.unreal.fractals.engine;

/** A calculated tile: the values of all samples in a region. */
public record Tile(TileRegion region, TileData data) {
}

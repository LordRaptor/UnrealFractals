package lu.unreal.newtonfractals.engine;

/** A calculated tile: the values of all samples in a region. */
public record Tile(TileRegion region, TileData data) {
}

package lu.unreal.newtonfractals.engine;

/** Turns the channel values of a tile into colors, one tile per call. Implementations are immutable. */
@FunctionalInterface
public interface TileColoring {

    /** Fills {@code argb} with opaque sRGB colors, packed as 0xAARRGGBB and ordered like the values in the tile. */
    void color(TileData data, int[] argb);
}

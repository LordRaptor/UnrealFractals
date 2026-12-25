package lu.unreal.fractals.app;

import lu.unreal.fractals.engine.TileData;

/**
 * What was calculated for one place of a picture.
 *
 * @param source what the picture was calculated with. The scene may have changed since then
 * @param index  of the sample in the values
 */
record CalculatedSample(PictureSource source, TileData values, int index) {
}

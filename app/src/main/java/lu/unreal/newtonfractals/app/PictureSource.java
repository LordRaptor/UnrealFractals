package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.fractal.FractalDefinition;

/**
 * What a picture was calculated with. The scene may have changed since then.
 *
 * @param roots in the order that the values of the picture refer to
 */
record PictureSource(RootList roots, FractalDefinition<?> definition) {
}

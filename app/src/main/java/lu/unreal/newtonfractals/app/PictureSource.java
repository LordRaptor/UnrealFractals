package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.fractal.FractalDefinition;

import java.util.List;

/**
 * What a picture was calculated with. The scene may have changed since then.
 *
 * @param parts with their colors at that time, in the order that the values of the picture refer to
 */
record PictureSource(FractalDefinition<?> definition, List<? extends ColoredPart> parts) {
}

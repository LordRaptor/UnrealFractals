package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.engine.TileColoring;

/** Colors any picture, whatever it was calculated with. Immutable, because it is used on other threads. */
@FunctionalInterface
interface PictureColoring {

    TileColoring forPicture(PictureSource source);

    /** False for a picture of a fractal with other color models, which is never shown in these colors. */
    default boolean fits(PictureSource source) {
        return true;
    }
}

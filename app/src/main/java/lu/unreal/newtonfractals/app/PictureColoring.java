package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.engine.TileColoring;

/** Colors any picture, whatever it was calculated with. Immutable, because it is used on other threads. */
@FunctionalInterface
interface PictureColoring {

    TileColoring forPicture(PictureSource source);
}

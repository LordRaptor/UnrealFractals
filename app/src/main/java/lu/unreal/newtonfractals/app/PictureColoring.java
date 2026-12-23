package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.engine.TileColoring;

/** Colors any picture, whatever roots it was calculated with. Immutable, because it is used on other threads. */
@FunctionalInterface
interface PictureColoring {

    /** @param calculated the roots of the picture, in the order that its values refer to */
    TileColoring forRoots(RootList calculated);
}

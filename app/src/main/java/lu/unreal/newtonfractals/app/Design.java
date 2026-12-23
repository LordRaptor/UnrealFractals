package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.engine.Viewport;

/** The part of the scene that undo and redo cover. */
record Design(RootList roots, Factor factor, Viewport viewport) {

    Design withRoots(RootList newRoots) {
        return new Design(newRoots, factor, viewport);
    }

    Design withFactor(Factor newFactor) {
        return new Design(roots, newFactor, viewport);
    }

    Design withViewport(Viewport newViewport) {
        return new Design(roots, factor, newViewport);
    }
}

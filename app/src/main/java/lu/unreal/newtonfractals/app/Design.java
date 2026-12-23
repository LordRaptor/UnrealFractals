package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.coloring.Coloring;
import lu.unreal.newtonfractals.engine.Viewport;

/**
 * The part of the scene that undo and redo cover.
 *
 * @param coloring the color model and its settings. Contains no colors of roots, because those are in the list of roots
 */
record Design(RootList roots, Factor factor, Viewport viewport, Coloring coloring) {

    Design withRoots(RootList newRoots) {
        return new Design(newRoots, factor, viewport, coloring);
    }

    Design withFactor(Factor newFactor) {
        return new Design(roots, newFactor, viewport, coloring);
    }

    Design withViewport(Viewport newViewport) {
        return new Design(roots, factor, newViewport, coloring);
    }

    Design withColoring(Coloring newColoring) {
        return new Design(roots, factor, viewport, newColoring);
    }
}

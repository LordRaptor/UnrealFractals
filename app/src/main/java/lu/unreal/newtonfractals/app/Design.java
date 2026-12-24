package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.coloring.Coloring;
import lu.unreal.newtonfractals.engine.Viewport;

/**
 * The part of the scene that undo and redo cover.
 *
 * @param coloring the color model and its settings. Contains no colors of parts, because those belong to the content
 */
record Design(FractalContent content, Viewport viewport, Coloring coloring) {

    Design withContent(FractalContent newContent) {
        return new Design(newContent, viewport, coloring);
    }

    Design withViewport(Viewport newViewport) {
        return new Design(content, newViewport, coloring);
    }

    Design withColoring(Coloring newColoring) {
        return new Design(content, viewport, newColoring);
    }
}

package lu.unreal.newtonfractals.fractal;

import com.google.gson.JsonObject;
import lu.unreal.newtonfractals.coloring.ColorModel;
import lu.unreal.newtonfractals.engine.TileKernel;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.json.FileFormatException;
import lu.unreal.newtonfractals.json.JsonFields;

import java.util.List;

/**
 * One kind of fractal, as seen by everything that works with any fractal, such as scene files and stored renders.
 *
 * @param <P> its parameters: an immutable type with a useful {@code equals}. The iteration limit is not part of them,
 *            because the preview and the final render use different ones
 */
public interface Fractal<P> {

    /** Identifies the fractal in files. Never changes. */
    String id();

    /** Raised whenever a change to the kernel alters calculated results, so that old results are not mixed with new ones. */
    int kernelVersion();

    /** Everything needed to read the same parameters again, exactly. */
    JsonObject writeParameters(P parameters);

    P readParameters(JsonFields json) throws FileFormatException;

    /** @param iterationLimit from 1 to {@link #MAX_ITERATION_LIMIT} */
    TileKernel createKernel(P parameters, int iterationLimit);

    /** All ways to color this fractal, at least one. The first is the default. Always the same objects. */
    List<ColorModel> colorModels();

    /** What a new scene shows, and to where the view is reset. */
    default Viewport startViewport() {
        return Viewport.DEFAULT;
    }

    /** The iteration limit of the preview in a new scene: enough for the start viewport, and low enough to stay fluid. */
    default int previewIterationLimit() {
        return 100;
    }

    /** The iteration limit of the final render in a new scene. */
    default int finalIterationLimit() {
        return 500;
    }

    /** How many parts of the fractal, such as roots, can have a color of their own. */
    default int coloredParts(P parameters) {
        return 0;
    }

    /** Iterations are stored in 16 bits. */
    int MAX_ITERATION_LIMIT = 65_535;
}

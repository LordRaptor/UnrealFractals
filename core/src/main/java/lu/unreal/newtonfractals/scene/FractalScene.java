package lu.unreal.newtonfractals.scene;

import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.ColoringSettings;
import lu.unreal.newtonfractals.fractal.FractalDefinition;

import java.util.Objects;

/**
 * Everything that is saved to get the same picture again.
 *
 * @param previewAtFinalQuality whether the preview uses the final quality instead of its own
 * @param outputSize            size of the final image
 */
public record FractalScene(FractalDefinition<?> definition, Viewport viewport, FrameShape frameShape,
                           Quality previewQuality, boolean previewAtFinalQuality, Quality finalQuality,
                           ImageSize outputSize, ColoringSettings coloring) {

    /** Limits for a viewport. Far beyond anything worth seeing, but they keep every calculation in range. */
    public static final double MIN_VIEWPORT_HEIGHT = 1e-100;
    public static final double MAX_VIEWPORT_VALUE = 1e9;

    public FractalScene {
        Objects.requireNonNull(definition);
        Objects.requireNonNull(frameShape);
        Objects.requireNonNull(previewQuality);
        Objects.requireNonNull(finalQuality);
        Objects.requireNonNull(outputSize);
        Objects.requireNonNull(coloring);
        if (!isInRange(viewport)) {
            throw new IllegalArgumentException("Viewport is out of range: " + viewport);
        }
    }

    public static boolean isInRange(Viewport viewport) {
        return viewport.height() >= MIN_VIEWPORT_HEIGHT && viewport.height() <= MAX_VIEWPORT_VALUE
                && Math.abs(viewport.centerRe()) <= MAX_VIEWPORT_VALUE
                && Math.abs(viewport.centerIm()) <= MAX_VIEWPORT_VALUE;
    }
}

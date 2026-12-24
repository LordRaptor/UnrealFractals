package lu.unreal.fractals.scene;

import lu.unreal.fractals.coloring.Coloring;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.FractalDefinition;

import java.util.Objects;

/**
 * Everything that is saved to get the same picture again.
 *
 * @param previewAtFinalQuality whether the preview uses the final quality instead of its own
 * @param outputSize            size of the final image
 * @param otherSide             null if the fractal has only one side, or if there is nothing special about the other one
 */
public record FractalScene(FractalDefinition<?> definition, Viewport viewport, FrameShape frameShape,
                           Quality previewQuality, boolean previewAtFinalQuality, Quality finalQuality,
                           ImageSize outputSize, Coloring coloring, OtherSide otherSide) {

    /**
     * What is behind the picture: the picture for the marked point of a map, or the map from which the picture comes. It has
     * the same colors, but nothing of it changes how this scene looks.
     */
    public record OtherSide(FractalDefinition<?> definition, Viewport viewport, Quality previewQuality,
                            Quality finalQuality) {

        public OtherSide {
            Objects.requireNonNull(definition);
            Objects.requireNonNull(previewQuality);
            Objects.requireNonNull(finalQuality);
            requireInRange(viewport);
        }
    }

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
        requireInRange(viewport);
    }

    /** With only one side. */
    public FractalScene(FractalDefinition<?> definition, Viewport viewport, FrameShape frameShape, Quality previewQuality,
                        boolean previewAtFinalQuality, Quality finalQuality, ImageSize outputSize, Coloring coloring) {
        this(definition, viewport, frameShape, previewQuality, previewAtFinalQuality, finalQuality, outputSize, coloring, null);
    }

    private static void requireInRange(Viewport viewport) {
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

package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.coloring.Coloring;
import lu.unreal.newtonfractals.fractal.Fractal;
import lu.unreal.newtonfractals.fractal.FractalDefinition;
import lu.unreal.newtonfractals.json.FileFormatException;
import lu.unreal.newtonfractals.scene.FractalScene;
import lu.unreal.newtonfractals.scene.FrameShape;
import lu.unreal.newtonfractals.scene.ImageSize;
import lu.unreal.newtonfractals.scene.Quality;
import lu.unreal.newtonfractals.storage.RenderSettings;

import java.util.List;
import java.util.OptionalInt;

/** Everything about a scene that the user can change and save, as one immutable value. */
record SceneState(Design design, FrameShape frameShape, Quality previewQuality, boolean previewAtFinalQuality,
                  Quality finalQuality, ImageSize outputSize) {

    static final ImageSize DEFAULT_OUTPUT_SIZE = new ImageSize(1920, 1080);
    private static final int DEFAULT_FINAL_SUPERSAMPLING = 2;

    /** Shows the content from the start, with the default settings for everything else. */
    static SceneState startingWith(FractalContent content) {
        Fractal<?> fractal = content.definition().fractal();
        return new SceneState(new Design(content, fractal.startViewport(), Coloring.defaults(fractal.colorModels())),
                FrameShape.MATCH_WINDOW, new Quality(fractal.previewIterationLimit(), 1), false, defaultFinalQuality(fractal),
                DEFAULT_OUTPUT_SIZE);
    }

    static Quality defaultFinalQuality(Fractal<?> fractal) {
        return new Quality(fractal.finalIterationLimit(), DEFAULT_FINAL_SUPERSAMPLING);
    }

    /** The scene that a stored render shows, with the frame of its image. */
    static SceneState of(FractalModules modules, RenderSettings render, Coloring coloring, Quality previewQuality)
            throws FileFormatException {
        return of(modules, new FractalScene(render.definition(), render.viewport(), FrameShape.OUTPUT_SIZE, previewQuality,
                false, render.quality(), render.size(), coloring));
    }

    /** Fails if none of the modules can show this scene. */
    static SceneState of(FractalModules modules, FractalScene scene) throws FileFormatException {
        FractalContent content = modules.read(scene.definition(), scene.coloring().partColors());
        return new SceneState(new Design(content, scene.viewport(), scene.coloring().withPartColors(List.of())),
                scene.frameShape(), scene.previewQuality(), scene.previewAtFinalQuality(), scene.finalQuality(),
                scene.outputSize());
    }

    FractalScene toScene() {
        return new FractalScene(definition(), design.viewport(), frameShape, previewQuality, previewAtFinalQuality,
                finalQuality, outputSize, coloringWithParts());
    }

    /**
     * What the final render calculates.
     *
     * @throws IllegalArgumentException with a message for the user if that is not possible
     */
    RenderSettings renderSettings(OptionalInt dpi) {
        return new RenderSettings(definition(), design.viewport(), finalQuality, outputSize, dpi);
    }

    FractalDefinition<?> definition() {
        return design.content().definition();
    }

    /** The coloring together with the colors of the parts. */
    Coloring coloringWithParts() {
        List<Integer> colors = design.content().parts().stream().<Integer>map(ColoredPart::rgb).toList();
        return design.coloring().withPartColors(colors);
    }

    /** The quality that the preview uses now. */
    Quality shownQuality() {
        return previewAtFinalQuality ? finalQuality : previewQuality;
    }

    AspectRatio aspectRatio() {
        return switch (frameShape) {
            case MATCH_WINDOW -> AspectRatio.MATCH_WINDOW;
            case OUTPUT_SIZE -> AspectRatio.of(outputSize.width(), outputSize.height());
            case SQUARE -> AspectRatio.of(1, 1);
            case THREE_TO_TWO -> AspectRatio.of(3, 2);
            case SIXTEEN_TO_NINE -> AspectRatio.of(16, 9);
        };
    }

    /** What a picture of this scene is calculated with. */
    PictureSource pictureSource() {
        return new PictureSource(definition(), design.content().parts());
    }

    SceneColoring sceneColoring() {
        return new SceneColoring(design.coloring(), design.content().parts());
    }

    /**
     * Whether the scenes show the same fractal in the same colors, but maybe another part of it, or in another quality or size.
     */
    boolean differsOnlyInViewOrExport(SceneState other) {
        return withDesign(design.withViewport(other.design.viewport())).withPreviewQuality(other.previewQuality)
                .withPreviewAtFinalQuality(other.previewAtFinalQuality).withFinalQuality(other.finalQuality)
                .withOutputSize(other.outputSize).equals(other);
    }

    SceneState withDesign(Design newDesign) {
        return new SceneState(newDesign, frameShape, previewQuality, previewAtFinalQuality, finalQuality, outputSize);
    }

    SceneState withFrameShape(FrameShape newShape) {
        return new SceneState(design, newShape, previewQuality, previewAtFinalQuality, finalQuality, outputSize);
    }

    SceneState withPreviewQuality(Quality newQuality) {
        return new SceneState(design, frameShape, newQuality, previewAtFinalQuality, finalQuality, outputSize);
    }

    SceneState withPreviewAtFinalQuality(boolean newValue) {
        return new SceneState(design, frameShape, previewQuality, newValue, finalQuality, outputSize);
    }

    SceneState withFinalQuality(Quality newQuality) {
        return new SceneState(design, frameShape, previewQuality, previewAtFinalQuality, newQuality, outputSize);
    }

    SceneState withOutputSize(ImageSize newSize) {
        return new SceneState(design, frameShape, previewQuality, previewAtFinalQuality, finalQuality, newSize);
    }
}

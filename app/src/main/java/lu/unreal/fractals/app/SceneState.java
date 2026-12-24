package lu.unreal.fractals.app;

import lu.unreal.fractals.app.FractalContent.OtherSide;
import lu.unreal.fractals.coloring.Coloring;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.Fractal;
import lu.unreal.fractals.fractal.FractalDefinition;
import lu.unreal.fractals.json.FileFormatException;
import lu.unreal.fractals.scene.FractalScene;
import lu.unreal.fractals.scene.FrameShape;
import lu.unreal.fractals.scene.ImageSize;
import lu.unreal.fractals.scene.Quality;
import lu.unreal.fractals.storage.RenderSettings;

import java.util.List;
import java.util.OptionalInt;

/**
 * Everything about a scene that the user can change and save, as one immutable value.
 *
 * @param otherSide null if the fractal has only one side
 */
record SceneState(Design design, FrameShape frameShape, Quality previewQuality, boolean previewAtFinalQuality,
                  Quality finalQuality, ImageSize outputSize, Qualities otherSide) {

    /** What the side that is not shown will use again. Its viewport is in the content, because undo covers that. */
    record Qualities(Quality preview, Quality finalRender) {

        /** Must never change for a fractal with two sides, because files leave out the other side if it has these. */
        static Qualities defaults(Fractal<?> fractal) {
            return new Qualities(new Quality(fractal.previewIterationLimit(), 1), defaultFinalQuality(fractal));
        }
    }

    /** What one side looks like when it is shown. */
    record Side(Viewport viewport, Quality previewQuality, Quality finalQuality) {
    }

    static final ImageSize DEFAULT_OUTPUT_SIZE = new ImageSize(1920, 1080);
    private static final int DEFAULT_FINAL_SUPERSAMPLING = 2;

    /** Shows the content from the start, with the default settings for everything else. */
    static SceneState startingWith(FractalContent content) {
        Fractal<?> fractal = content.definition().fractal();
        return new SceneState(new Design(content, fractal.startViewport(), Coloring.defaults(fractal.colorModels())),
                FrameShape.MATCH_WINDOW, new Quality(fractal.previewIterationLimit(), 1), false, defaultFinalQuality(fractal),
                DEFAULT_OUTPUT_SIZE, defaultsOf(content.otherSide()));
    }

    private static Qualities defaultsOf(OtherSide side) {
        return side == null ? null : Qualities.defaults(side.definition().fractal());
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
        Qualities qualities = defaultsOf(content.otherSide());
        FractalScene.OtherSide saved = scene.otherSide();
        if (saved != null) {
            if (content.otherSide() == null
                    || !content.otherSide().definition().fractal().equals(saved.definition().fractal())) {
                throw new FileFormatException("\"otherSide\" does not belong to this fractal");
            }
            content = content.withOtherSide(new OtherSide(saved.definition(), saved.viewport()));
            qualities = new Qualities(saved.previewQuality(), saved.finalQuality());
        }
        return new SceneState(new Design(content, scene.viewport(), scene.coloring().withPartColors(List.of())),
                scene.frameShape(), scene.previewQuality(), scene.previewAtFinalQuality(), scene.finalQuality(),
                scene.outputSize(), qualities);
    }

    FractalScene toScene() {
        return new FractalScene(definition(), design.viewport(), frameShape, previewQuality, previewAtFinalQuality,
                finalQuality, outputSize, coloringWithParts(), savedOtherSide());
    }

    /** Null if it is as in a file that does not mention it, so that older files stay as they are when they are saved again. */
    private FractalScene.OtherSide savedOtherSide() {
        OtherSide other = design.content().otherSide();
        if (other == null || other.equals(design.content().usualOtherSide()) && otherSide.equals(defaultsOf(other))) {
            return null;
        }
        return new FractalScene.OtherSide(other.definition(), other.viewport(), otherSide.preview(), otherSide.finalRender());
    }

    /** @param fractal that of the side being shown, or of the other one */
    Side side(Fractal<?> fractal) {
        return fractal.equals(definition().fractal()) ? new Side(design.viewport(), previewQuality, finalQuality)
                : new Side(design.content().otherSide().viewport(), otherSide.preview(), otherSide.finalRender());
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
        return design.content().differsOnlyInView(other.design.content()) && design.coloring().equals(other.design.coloring())
                && frameShape == other.frameShape;
    }

    /** This view, colors and settings, but with the parameters that the fractal has in the other scene. */
    SceneState withParametersOf(SceneState other) {
        return withDesign(design.withContent(other.design.content().withViewOf(design.content())));
    }

    /** @param newDesign can show the other side, which has settings of its own */
    SceneState withDesign(Design newDesign) {
        boolean sameSide = newDesign.content().definition().fractal().equals(definition().fractal());
        return sameSide
                ? new SceneState(newDesign, frameShape, previewQuality, previewAtFinalQuality, finalQuality, outputSize,
                        otherSide)
                : new SceneState(newDesign, frameShape, otherSide.preview(), previewAtFinalQuality, otherSide.finalRender(),
                        outputSize, new Qualities(previewQuality, finalQuality));
    }

    SceneState withOtherSide(Qualities qualities) {
        return new SceneState(design, frameShape, previewQuality, previewAtFinalQuality, finalQuality, outputSize, qualities);
    }

    SceneState withFrameShape(FrameShape newShape) {
        return new SceneState(design, newShape, previewQuality, previewAtFinalQuality, finalQuality, outputSize, otherSide);
    }

    SceneState withPreviewQuality(Quality newQuality) {
        return new SceneState(design, frameShape, newQuality, previewAtFinalQuality, finalQuality, outputSize, otherSide);
    }

    SceneState withPreviewAtFinalQuality(boolean newValue) {
        return new SceneState(design, frameShape, previewQuality, newValue, finalQuality, outputSize, otherSide);
    }

    SceneState withFinalQuality(Quality newQuality) {
        return new SceneState(design, frameShape, previewQuality, previewAtFinalQuality, newQuality, outputSize, otherSide);
    }

    SceneState withOutputSize(ImageSize newSize) {
        return new SceneState(design, frameShape, previewQuality, previewAtFinalQuality, finalQuality, newSize, otherSide);
    }
}

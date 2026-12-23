package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.coloring.Coloring;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.FractalDefinition;
import lu.unreal.newtonfractals.fractal.newton.NewtonFormula;
import lu.unreal.newtonfractals.fractal.newton.NewtonFractal;
import lu.unreal.newtonfractals.fractal.newton.NewtonParameters;
import lu.unreal.newtonfractals.fractal.newton.Root;
import lu.unreal.newtonfractals.json.FileFormatException;
import lu.unreal.newtonfractals.scene.FractalScene;
import lu.unreal.newtonfractals.scene.FrameShape;
import lu.unreal.newtonfractals.scene.ImageSize;
import lu.unreal.newtonfractals.scene.Quality;

import java.util.List;

/** Everything about a Newton scene that the user can change and save, as one immutable value. */
record SceneState(Design design, double epsilon, FrameShape frameShape, Quality previewQuality,
                  boolean previewAtFinalQuality, Quality finalQuality, ImageSize outputSize) {

    /** The roots of z^3 - 1. */
    static final List<Root> START_ROOTS =
            List.of(new Root(1, 0), new Root(-0.5, Math.sqrt(0.75)), new Root(-0.5, -Math.sqrt(0.75)));

    static SceneState startingWith(List<Root> roots) {
        return new SceneState(new Design(RootList.of(roots), Factor.ONE, Viewport.DEFAULT,
                Coloring.defaults(NewtonFractal.INSTANCE.colorModels())),
                NewtonParameters.DEFAULT_EPSILON, FrameShape.MATCH_WINDOW, new Quality(100, 1), false,
                new Quality(500, 2), new ImageSize(1920, 1080));
    }

    /** Fails if the app cannot show this scene. */
    static SceneState of(FractalScene scene) throws FileFormatException {
        if (!(scene.definition().parameters() instanceof NewtonFormula formula)) {
            throw new FileFormatException("This version of the app only shows Newton fractals");
        }
        List<Integer> colors = scene.coloring().partColors();
        RootList roots = colors.isEmpty() ? RootList.of(formula.roots()) : RootList.of(formula.roots(), colors);
        return new SceneState(new Design(roots, new Factor(formula.aRe(), formula.aIm()), scene.viewport(),
                scene.coloring().withPartColors(List.of())), formula.epsilon(), scene.frameShape(), scene.previewQuality(),
                scene.previewAtFinalQuality(), scene.finalQuality(), scene.outputSize());
    }

    FractalScene toScene() {
        return new FractalScene(new FractalDefinition<>(NewtonFractal.INSTANCE, formula()), design.viewport(), frameShape,
                previewQuality, previewAtFinalQuality, finalQuality, outputSize,
                design.coloring().withPartColors(design.roots().colors()));
    }

    NewtonFormula formula() {
        return new NewtonFormula(design.roots().positions(), design.factor().re(), design.factor().im(), epsilon);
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

    SceneColoring sceneColoring() {
        return new SceneColoring(design.coloring(), design.roots());
    }

    /** Whether the scenes show the same fractal in the same colors, but maybe another part of it or in another quality. */
    boolean differsOnlyInViewOrQuality(SceneState other) {
        return withDesign(design.withViewport(other.design.viewport())).withPreviewQuality(other.previewQuality)
                .withPreviewAtFinalQuality(other.previewAtFinalQuality).withFinalQuality(other.finalQuality).equals(other);
    }

    SceneState withDesign(Design newDesign) {
        return new SceneState(newDesign, epsilon, frameShape, previewQuality, previewAtFinalQuality, finalQuality,
                outputSize);
    }

    SceneState withEpsilon(double newEpsilon) {
        return new SceneState(design, newEpsilon, frameShape, previewQuality, previewAtFinalQuality, finalQuality,
                outputSize);
    }

    SceneState withFrameShape(FrameShape newShape) {
        return new SceneState(design, epsilon, newShape, previewQuality, previewAtFinalQuality, finalQuality, outputSize);
    }

    SceneState withPreviewQuality(Quality newQuality) {
        return new SceneState(design, epsilon, frameShape, newQuality, previewAtFinalQuality, finalQuality, outputSize);
    }

    SceneState withPreviewAtFinalQuality(boolean newValue) {
        return new SceneState(design, epsilon, frameShape, previewQuality, newValue, finalQuality, outputSize);
    }

    SceneState withFinalQuality(Quality newQuality) {
        return new SceneState(design, epsilon, frameShape, previewQuality, previewAtFinalQuality, newQuality, outputSize);
    }

    SceneState withOutputSize(ImageSize newSize) {
        return new SceneState(design, epsilon, frameShape, previewQuality, previewAtFinalQuality, finalQuality, newSize);
    }
}

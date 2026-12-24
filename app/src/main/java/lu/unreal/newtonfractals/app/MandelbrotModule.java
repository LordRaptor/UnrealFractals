package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.Fractal;
import lu.unreal.newtonfractals.fractal.FractalDefinition;
import lu.unreal.newtonfractals.fractal.mandelbrot.MandelbrotFractal;

import java.util.List;

/** The Mandelbrot set in the app. */
final class MandelbrotModule implements FractalModule {

    static final MandelbrotModule INSTANCE = new MandelbrotModule();

    private static final double WORTH_KEEPING_ZOOM = 10;

    private MandelbrotModule() {
    }

    /** Nothing can be changed: there is only one Mandelbrot set, to be explored by zooming. */
    record Content() implements FractalContent {

        @Override
        public FractalDefinition<?> definition() {
            return MandelbrotFractal.DEFINITION;
        }

        @Override
        public String summary() {
            return "Mandelbrot set";
        }
    }

    @Override
    public String displayName() {
        return "Mandelbrot";
    }

    @Override
    public List<Fractal<?>> fractals() {
        return List.of(MandelbrotFractal.INSTANCE);
    }

    @Override
    public FractalContent start() {
        return new Content();
    }

    @Override
    public FractalContent read(FractalDefinition<?> definition, List<Integer> partColors) {
        return new Content();
    }

    /** Finding a place is all the work there is, but a first look around is not worth a question. */
    @Override
    public boolean isViewWorthKeeping(SceneState before, SceneState now) {
        Viewport view = now.design().viewport();
        boolean foundAPlace = !view.equals(before.design().viewport())
                && view.height() * WORTH_KEEPING_ZOOM <= MandelbrotFractal.INSTANCE.startViewport().height();
        return foundAPlace || now.previewQuality().iterationLimit() != before.previewQuality().iterationLimit()
                || now.finalQuality().iterationLimit() != before.finalQuality().iterationLimit();
    }

    @Override
    public FractalControls createControls(ExplorerModel model, UserSettings settings) {
        return new MandelbrotControls();
    }
}

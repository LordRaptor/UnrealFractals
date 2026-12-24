package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.fractal.Fractal;
import lu.unreal.newtonfractals.fractal.FractalDefinition;
import lu.unreal.newtonfractals.fractal.mandelbrot.MandelbrotFractal;

import java.util.List;

/** The Mandelbrot set in the app. */
final class MandelbrotModule implements FractalModule {

    static final MandelbrotModule INSTANCE = new MandelbrotModule();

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

    @Override
    public FractalControls createControls(ExplorerModel model, UserSettings settings) {
        return new MandelbrotControls();
    }
}

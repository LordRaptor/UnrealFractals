package lu.unreal.fractals.app;

import lu.unreal.fractals.fractal.Fractal;
import lu.unreal.fractals.fractal.FractalDefinition;
import lu.unreal.fractals.fractal.mandelbrot.JuliaFractal;
import lu.unreal.fractals.fractal.mandelbrot.MandelbrotFractal;

import java.util.List;

/** The Mandelbrot set and the Julia sets in the app: every point of the one stands for one of the others. */
final class MandelbrotModule implements FractalModule {

    static final MandelbrotModule INSTANCE = new MandelbrotModule();

    private MandelbrotModule() {
    }

    @Override
    public String displayName() {
        return "Mandelbrot / Julia";
    }

    @Override
    public List<Fractal<?>> fractals() {
        return List.of(MandelbrotFractal.INSTANCE, JuliaFractal.INSTANCE);
    }

    @Override
    public List<String> sideNames() {
        return List.of("Mandelbrot", "Julia");
    }

    @Override
    public FractalContent start() {
        return MandelbrotContent.START;
    }

    @Override
    public FractalContent read(FractalDefinition<?> definition, List<Integer> partColors) {
        return MandelbrotContent.of(definition);
    }

    @Override
    public boolean isViewWorthKeeping(SceneState before, SceneState now) {
        return wasAPlaceFound(before, now);
    }

    @Override
    public FractalControls createControls(ExplorerModel model, UserSettings settings) {
        return new MandelbrotControls(new MandelbrotModel(model), settings);
    }
}

package lu.unreal.fractals.fractal.mandelbrot;

import com.google.gson.JsonObject;
import lu.unreal.fractals.coloring.ColorModel;
import lu.unreal.fractals.engine.TileKernel;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.Fractal;
import lu.unreal.fractals.fractal.FractalDefinition;
import lu.unreal.fractals.fractal.escape.EscapeGrayscaleModel;
import lu.unreal.fractals.fractal.escape.PaletteModel;
import lu.unreal.fractals.json.JsonFields;

import java.util.List;

/** For which c does {@code z * z + c} stay close to 0 when it begins there? */
public final class MandelbrotFractal implements Fractal<MandelbrotFractal.NoParameters> {

    /** There is only one Mandelbrot set. */
    public record NoParameters() {
    }

    public static final MandelbrotFractal INSTANCE = new MandelbrotFractal();
    public static final FractalDefinition<NoParameters> DEFINITION = new FractalDefinition<>(INSTANCE, new NoParameters());

    private static final List<ColorModel> COLOR_MODELS = List.of(PaletteModel.INSTANCE, EscapeGrayscaleModel.INSTANCE);
    /** Must never change, and neither must the iteration limits: scene files leave out the other side if it is like this. */
    private static final Viewport START = new Viewport(-0.6, 0, 2.7);

    private MandelbrotFractal() {
    }

    @Override
    public String id() {
        return "mandelbrot";
    }

    @Override
    public int kernelVersion() {
        return 1;
    }

    @Override
    public JsonObject writeParameters(NoParameters parameters) {
        return new JsonObject();
    }

    @Override
    public NoParameters readParameters(JsonFields json) {
        return DEFINITION.parameters();
    }

    @Override
    public TileKernel createKernel(NoParameters parameters, int iterationLimit) {
        return new MandelbrotKernel(iterationLimit);
    }

    @Override
    public List<ColorModel> colorModels() {
        return COLOR_MODELS;
    }

    @Override
    public Viewport startViewport() {
        return START;
    }

    /** Much more than Newton fractals need, because details at the edge appear only with many iterations. */
    @Override
    public int previewIterationLimit() {
        return 1000;
    }

    @Override
    public int finalIterationLimit() {
        return 5000;
    }
}

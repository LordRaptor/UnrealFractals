package lu.unreal.fractals.fractal.newton;

import com.google.gson.JsonObject;
import lu.unreal.fractals.coloring.ColorModel;
import lu.unreal.fractals.engine.TileKernel;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.Fractal;
import lu.unreal.fractals.json.FileFormatException;
import lu.unreal.fractals.json.JsonFields;

import java.util.List;

/** Newton's method with a constant c that is added in every step. With c = 0 it is the Newton fractal. */
public final class NovaFractal implements Fractal<NovaFormula> {

    public static final NovaFractal INSTANCE = new NovaFractal();

    /** By root has a variant of its own here. The others are those of the Newton fractals. */
    private static final List<ColorModel> COLOR_MODELS = List.of(
            ByRootModel.FOR_NOVA, PeriodicModel.INSTANCE, SmoothModel.INSTANCE, GrayscaleModel.INSTANCE);
    /** Must never change, and neither must the iteration limits: scene files leave out the other side if it is like this. */
    private static final Viewport START = new Viewport(1, 0, 5);

    private NovaFractal() {
    }

    @Override
    public String id() {
        return "nova";
    }

    @Override
    public int kernelVersion() {
        return 1;
    }

    /** Those of the Newton fractal, and c. */
    @Override
    public JsonObject writeParameters(NovaFormula formula) {
        JsonObject json = NewtonFractal.INSTANCE.writeParameters(formula.newton());
        json.add("c", NewtonFractal.complex(formula.cRe(), formula.cIm()));
        return json;
    }

    @Override
    public NovaFormula readParameters(JsonFields json) throws FileFormatException {
        JsonFields c = json.object("c");
        return new NovaFormula(NewtonFractal.INSTANCE.readParameters(json), NewtonFractal.coordinate(c, "re"),
                NewtonFractal.coordinate(c, "im"));
    }

    @Override
    public TileKernel createKernel(NovaFormula formula, int iterationLimit) {
        return new NovaKernel(formula, iterationLimit);
    }

    @Override
    public List<ColorModel> colorModels() {
        return COLOR_MODELS;
    }

    @Override
    public Viewport startViewport() {
        return START;
    }

    /** More than for Newton fractals, because z settles more slowly as soon as c is not 0. */
    @Override
    public int previewIterationLimit() {
        return 500;
    }

    @Override
    public int finalIterationLimit() {
        return 2000;
    }

    @Override
    public int coloredParts(NovaFormula formula) {
        return formula.newton().roots().size();
    }
}

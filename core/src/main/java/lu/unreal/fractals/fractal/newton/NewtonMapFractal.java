package lu.unreal.fractals.fractal.newton;

import com.google.gson.JsonObject;
import lu.unreal.fractals.coloring.ColorModel;
import lu.unreal.fractals.engine.TileKernel;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.Fractal;
import lu.unreal.fractals.json.FileFormatException;
import lu.unreal.fractals.json.JsonFields;

import java.util.List;

/** Where does Newton's method get from the average of all roots, for each position of one root? Every point stands for a {@link NewtonFractal}. */
public final class NewtonMapFractal implements Fractal<NewtonMapFormula> {

    public static final NewtonMapFractal INSTANCE = new NewtonMapFractal();

    /** Must never change, and neither must the iteration limits: scene files leave out the other side if it is like this. */
    private static final Viewport START = new Viewport(-0.5, 0, 6);
    private static final String VARIED = "varied";

    private NewtonMapFractal() {
    }

    @Override
    public String id() {
        return "newton-map";
    }

    @Override
    public int kernelVersion() {
        return 1;
    }

    /** Those of a Newton fractal with only the fixed roots, and the index of the other one among all of them, counted from 0. */
    @Override
    public JsonObject writeParameters(NewtonMapFormula formula) {
        JsonObject json = NewtonFractal.INSTANCE.writeParameters(formula.fixed());
        if (formula.root() != NewtonMapFormula.NONE) {
            json.addProperty(VARIED, formula.root());
        }
        return json;
    }

    @Override
    public NewtonMapFormula readParameters(JsonFields json) throws FileFormatException {
        NewtonFormula fixed = NewtonFractal.INSTANCE.readParameters(json);
        int others = fixed.roots().size();
        if (others == NewtonParameters.MAX_ROOTS) {
            throw new FileFormatException("There are too many roots: at most " + NewtonParameters.MAX_ROOTS + " are possible");
        }
        return new NewtonMapFormula(fixed, others == 0 && !json.has(VARIED) ? NewtonMapFormula.NONE
                : json.integer(VARIED, 0, others));
    }

    @Override
    public TileKernel createKernel(NewtonMapFormula formula, int iterationLimit) {
        return new NewtonMapKernel(formula, iterationLimit);
    }

    /** The same as for the pictures, because both sides are shown side by side in the same colors. */
    @Override
    public List<ColorModel> colorModels() {
        return NewtonFractal.INSTANCE.colorModels();
    }

    @Override
    public Viewport startViewport() {
        return START;
    }

    /** More than for the pictures: the black areas are what is looked for here, and their edges need more. */
    @Override
    public int previewIterationLimit() {
        return 300;
    }

    @Override
    public int finalIterationLimit() {
        return 1000;
    }

    @Override
    public int coloredParts(NewtonMapFormula formula) {
        return formula.count();
    }
}

package lu.unreal.fractals.fractal.newton;

import com.google.gson.JsonObject;
import lu.unreal.fractals.coloring.ColorModel;
import lu.unreal.fractals.engine.TileKernel;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.Fractal;
import lu.unreal.fractals.json.FileFormatException;
import lu.unreal.fractals.json.JsonFields;

import java.util.List;

/** Where does a Nova fractal settle for each c, if z always begins at the same place? Every point stands for a {@link NovaFractal}. */
public final class NovaMapFractal implements Fractal<NovaMapFormula> {

    public static final NovaMapFractal INSTANCE = new NovaMapFractal();

    /** Must never change, and neither must the iteration limits: scene files leave out the other side if it is like this. */
    private static final Viewport START = new Viewport(-0.35, 0, 2);

    private NovaMapFractal() {
    }

    @Override
    public String id() {
        return "nova-map";
    }

    @Override
    public int kernelVersion() {
        return 1;
    }

    /** Those of the Newton fractal, and where z begins: the number of a root, counted from 0, or a place. */
    @Override
    public JsonObject writeParameters(NovaMapFormula formula) {
        JsonObject start = new JsonObject();
        switch (formula.start()) {
            case NovaStart.AtRoot(int index) -> start.addProperty("root", index);
            case NovaStart.At(double re, double im) -> start = NewtonFractal.complex(re, im);
        }
        JsonObject json = NewtonFractal.INSTANCE.writeParameters(formula.newton());
        json.add("start", start);
        return json;
    }

    @Override
    public NovaMapFormula readParameters(JsonFields json) throws FileFormatException {
        NewtonFormula newton = NewtonFractal.INSTANCE.readParameters(json);
        JsonFields start = json.object("start");
        return new NovaMapFormula(newton, start.has("root")
                ? new NovaStart.AtRoot(start.integer("root", 0, Math.max(1, newton.roots().size()) - 1))
                : new NovaStart.At(NewtonFractal.coordinate(start, "re"), NewtonFractal.coordinate(start, "im")));
    }

    @Override
    public TileKernel createKernel(NovaMapFormula formula, int iterationLimit) {
        return new NovaMapKernel(formula, iterationLimit);
    }

    /** The same as for the pictures, so that both can be shown side by side in the same colors. */
    @Override
    public List<ColorModel> colorModels() {
        return NovaFractal.INSTANCE.colorModels();
    }

    @Override
    public Viewport startViewport() {
        return START;
    }

    @Override
    public int previewIterationLimit() {
        return NovaFractal.INSTANCE.previewIterationLimit();
    }

    @Override
    public int finalIterationLimit() {
        return NovaFractal.INSTANCE.finalIterationLimit();
    }

    @Override
    public int coloredParts(NovaMapFormula formula) {
        return formula.newton().roots().size();
    }
}

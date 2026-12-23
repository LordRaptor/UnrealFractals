package lu.unreal.newtonfractals.fractal.newton;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import lu.unreal.newtonfractals.coloring.ColorModel;
import lu.unreal.newtonfractals.engine.TileKernel;
import lu.unreal.newtonfractals.fractal.Fractal;
import lu.unreal.newtonfractals.json.FileFormatException;
import lu.unreal.newtonfractals.json.JsonFields;

import java.util.ArrayList;
import java.util.List;

public final class NewtonFractal implements Fractal<NewtonFormula> {

    public static final NewtonFractal INSTANCE = new NewtonFractal();

    private static final List<ColorModel> COLOR_MODELS = List.of(
            ByRootModel.INSTANCE, PeriodicModel.INSTANCE, SmoothModel.INSTANCE, GrayscaleModel.INSTANCE);

    private NewtonFractal() {
    }

    @Override
    public String id() {
        return "newton";
    }

    @Override
    public int kernelVersion() {
        return 1;
    }

    @Override
    public JsonObject writeParameters(NewtonFormula formula) {
        JsonArray roots = new JsonArray();
        formula.roots().forEach(root -> roots.add(complex(root.re(), root.im())));
        JsonObject json = new JsonObject();
        json.add("roots", roots);
        json.add("a", complex(formula.aRe(), formula.aIm()));
        json.addProperty("epsilon", formula.epsilon());
        return json;
    }

    @Override
    public NewtonFormula readParameters(JsonFields json) throws FileFormatException {
        List<Root> roots = new ArrayList<>();
        for (JsonFields root : json.objects("roots")) {
            roots.add(new Root(coordinate(root, "re"), coordinate(root, "im")));
        }
        if (roots.size() > NewtonParameters.MAX_ROOTS) {
            throw new FileFormatException(
                    "There are " + roots.size() + " roots, but at most " + NewtonParameters.MAX_ROOTS + " are possible");
        }
        JsonFields a = json.object("a");
        return new NewtonFormula(roots, coordinate(a, "re"), coordinate(a, "im"),
                json.number("epsilon", NewtonParameters.MIN_EPSILON, NewtonParameters.MAX_EPSILON));
    }

    @Override
    public TileKernel createKernel(NewtonFormula formula, int iterationLimit) {
        return new NewtonKernel(formula.withIterationLimit(iterationLimit));
    }

    /** To add a color model, write a class and add it to the list above. */
    @Override
    public List<ColorModel> colorModels() {
        return COLOR_MODELS;
    }

    @Override
    public int coloredParts(NewtonFormula formula) {
        return formula.roots().size();
    }

    private static JsonObject complex(double re, double im) {
        JsonObject json = new JsonObject();
        json.addProperty("re", re);
        json.addProperty("im", im);
        return json;
    }

    private static double coordinate(JsonFields json, String name) throws FileFormatException {
        return json.number(name, -NewtonFormula.MAX_COORDINATE, NewtonFormula.MAX_COORDINATE);
    }
}

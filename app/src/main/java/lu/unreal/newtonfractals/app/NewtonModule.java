package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.fractal.Fractal;
import lu.unreal.newtonfractals.fractal.FractalDefinition;
import lu.unreal.newtonfractals.fractal.newton.NewtonFormula;
import lu.unreal.newtonfractals.fractal.newton.NewtonFractal;

import java.util.List;

/** Newton fractals in the app. Their classes begin with Newton, Root, Factor or Polynomial. */
final class NewtonModule implements FractalModule {

    static final NewtonModule INSTANCE = new NewtonModule();

    private NewtonModule() {
    }

    @Override
    public String displayName() {
        return "Newton";
    }

    @Override
    public List<Fractal<?>> fractals() {
        return List.of(NewtonFractal.INSTANCE);
    }

    @Override
    public FractalContent start() {
        return NewtonContent.START;
    }

    @Override
    public FractalContent read(FractalDefinition<?> definition, List<Integer> partColors) {
        NewtonFormula formula = (NewtonFormula) definition.parameters();
        RootList roots = partColors.isEmpty() ? RootList.of(formula.roots()) : RootList.of(formula.roots(), partColors);
        return new NewtonContent(roots, new Factor(formula.aRe(), formula.aIm()), formula.epsilon());
    }

    @Override
    public FractalControls createControls(ExplorerModel model, UserSettings settings) {
        return new NewtonControls(new NewtonModel(model), settings);
    }
}

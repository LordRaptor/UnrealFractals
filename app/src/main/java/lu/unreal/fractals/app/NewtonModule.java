package lu.unreal.fractals.app;

import lu.unreal.fractals.fractal.Fractal;
import lu.unreal.fractals.fractal.FractalDefinition;
import lu.unreal.fractals.fractal.newton.NewtonFractal;
import lu.unreal.fractals.fractal.newton.NewtonMapFractal;

import java.util.List;

/** Newton fractals and the map of a root in the app. Their classes begin with Newton, Root, Factor or Polynomial. */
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
        return List.of(NewtonMapFractal.INSTANCE, NewtonFractal.INSTANCE);
    }

    @Override
    public List<String> sideNames() {
        return List.of("Map of a root", "Newton fractal");
    }

    @Override
    public FractalContent start() {
        return NewtonContent.START;
    }

    @Override
    public FractalContent read(FractalDefinition<?> definition, List<Integer> partColors) {
        return NewtonContent.of(definition, partColors);
    }

    /** Only finding a place on the map is work. */
    @Override
    public boolean isViewWorthKeeping(SceneState before, SceneState now) {
        return FractalModule.wasAPlaceFoundOn(NewtonMapFractal.INSTANCE, before, now);
    }

    @Override
    public FractalControls createControls(ExplorerModel model, UserSettings settings) {
        return new NewtonControls(new NewtonModel(model), settings);
    }
}

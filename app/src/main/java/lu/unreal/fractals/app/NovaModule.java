package lu.unreal.fractals.app;

import lu.unreal.fractals.fractal.Fractal;
import lu.unreal.fractals.fractal.FractalDefinition;
import lu.unreal.fractals.fractal.newton.NovaFractal;
import lu.unreal.fractals.fractal.newton.NovaMapFractal;

import java.util.List;

/** Nova fractals in the app: Newton fractals with a constant c, and the map of every c. */
final class NovaModule implements FractalModule {

    static final NovaModule INSTANCE = new NovaModule();

    private NovaModule() {
    }

    @Override
    public String displayName() {
        return "Nova";
    }

    @Override
    public List<Fractal<?>> fractals() {
        return List.of(NovaMapFractal.INSTANCE, NovaFractal.INSTANCE);
    }

    @Override
    public List<String> sideNames() {
        return List.of("Map of c", "Picture of one c");
    }

    @Override
    public FractalContent start() {
        return NovaContent.START;
    }

    @Override
    public FractalContent read(FractalDefinition<?> definition, List<Integer> partColors) {
        return NovaContent.of(definition, partColors);
    }

    @Override
    public boolean isViewWorthKeeping(SceneState before, SceneState now) {
        return wasAPlaceFound(before, now);
    }

    @Override
    public FractalControls createControls(ExplorerModel model, UserSettings settings) {
        return new NovaControls(new NovaModel(model), settings);
    }
}

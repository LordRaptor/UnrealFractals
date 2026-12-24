package lu.unreal.fractals.app;

import lu.unreal.fractals.fractal.Fractal;
import lu.unreal.fractals.fractal.FractalDefinition;
import lu.unreal.fractals.json.FileFormatException;

import java.util.List;
import java.util.Optional;

/** The fractals that can be explored. The first is the one that the app starts with. */
record FractalModules(List<FractalModule> all) {

    /** To add a fractal, write a module and add it here. */
    static final FractalModules OF_THE_APP =
            new FractalModules(List.of(NewtonModule.INSTANCE, NovaModule.INSTANCE, MandelbrotModule.INSTANCE));

    FractalModules {
        all = List.copyOf(all);
    }

    /** What the app starts with. */
    FractalContent start() {
        return all.getFirst().start();
    }

    /** Those that may appear in files. */
    List<Fractal<?>> fractals() {
        return all.stream().<Fractal<?>>flatMap(module -> module.fractals().stream()).toList();
    }

    /** The module for one of the {@link #fractals}. */
    FractalModule of(FractalDefinition<?> definition) {
        return find(definition).orElseThrow();
    }

    /** See {@link FractalModule#read}. Fails if no module knows the fractal. */
    FractalContent read(FractalDefinition<?> definition, List<Integer> partColors) throws FileFormatException {
        return find(definition).orElseThrow(
                () -> new FileFormatException("This version of the app cannot show this fractal")).read(definition, partColors);
    }

    private Optional<FractalModule> find(FractalDefinition<?> definition) {
        return all.stream().filter(module -> module.fractals().contains(definition.fractal())).findFirst();
    }
}

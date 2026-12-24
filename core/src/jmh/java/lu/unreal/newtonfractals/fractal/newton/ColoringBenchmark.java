package lu.unreal.newtonfractals.fractal.newton;

import lu.unreal.newtonfractals.coloring.Coloring;
import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.engine.TileColoring;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileRegion;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.FractalDefinition;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

import java.util.concurrent.TimeUnit;

/** Time to color one export tile of 512x512 samples on one thread. The values are those of the default view of degree 8. */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
public class ColoringBenchmark {

    private static final int SIZE = 512;

    /** By root with both kinds of shading reads the most channels, so it has a case of its own. */
    @Param({"by-root", "by-root both", "classic-periodic", "classic-periodic roots", "classic-smooth",
            "classic-smooth roots", "grayscale"})
    String model;

    private FractalDefinition<?> definition;
    private Coloring settings;
    private TileColoring coloring;
    private TileData data;
    private final int[] argb = new int[SIZE * SIZE];

    @Setup
    public void setUp() {
        NewtonParameters parameters = EvaluationBenchmark.parameters(8, 1, 0);
        definition = new FractalDefinition<>(NewtonFractal.INSTANCE, new NewtonFormula(parameters.roots(), parameters.aRe(),
                parameters.aIm(), parameters.epsilon()));
        NewtonKernel kernel = new NewtonKernel(parameters);
        data = new TileData(kernel.channels(), SIZE, SIZE);
        kernel.compute(new TileRegion(Viewport.DEFAULT.grid(SIZE, SIZE), 0, 0, SIZE, SIZE), data, Cancellation.NEVER);
        settings = Coloring.defaults(NewtonFractal.INSTANCE.colorModels());
        String id = model.split(" ")[0];
        settings = settings.withModel(settings.models().stream().filter(m -> m.id().equals(id)).findFirst().orElseThrow());
        if (model.endsWith("both")) {
            settings = settings.with(ByRootModel.INSTANCE, ByRootModel.SHADE_BY, ByRootModel.BY_BOTH);
        }
        if (model.endsWith("roots")) {
            settings = settings.with(settings.model(), ClassicColoring.COLORS_FROM, ClassicColoring.FROM_ROOTS);
        }
        coloring = settings.createColoring(definition);
    }

    @Benchmark
    public int[] tile() {
        coloring.color(data, argb);
        return argb;
    }

    /** What every change of a setting costs in addition: the lookup tables. */
    @Benchmark
    public TileColoring create() {
        return settings.createColoring(definition);
    }
}

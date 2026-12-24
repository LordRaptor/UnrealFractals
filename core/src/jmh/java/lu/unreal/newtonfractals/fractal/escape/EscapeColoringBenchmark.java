package lu.unreal.newtonfractals.fractal.escape;

import lu.unreal.newtonfractals.coloring.ColorModel;
import lu.unreal.newtonfractals.coloring.SettingValues;
import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.engine.TileColoring;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileRegion;
import lu.unreal.newtonfractals.fractal.mandelbrot.MandelbrotFractal;
import lu.unreal.newtonfractals.fractal.mandelbrot.MandelbrotKernel;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

import java.util.concurrent.TimeUnit;

/** Time to color one export tile of 512x512 samples from the start view of the Mandelbrot set, on one thread. */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
public class EscapeColoringBenchmark {

    private static final int SIZE = 512;

    @Param({"linear", "square-root", "logarithmic"})
    String growth;

    private final ColorModel model = PaletteModel.INSTANCE;
    private final TileData data = new TileData(EscapeTime.CHANNELS, SIZE, SIZE);
    private final int[] argb = new int[SIZE * SIZE];
    private SettingValues values;
    private TileColoring coloring;

    @Setup
    public void setUp() {
        new MandelbrotKernel(1000).compute(new TileRegion(MandelbrotFractal.INSTANCE.startViewport().grid(SIZE, SIZE), 0, 0, SIZE,
                SIZE), data, Cancellation.NEVER);
        values = SettingValues.defaults(model).with(EscapeColoring.GROWTH, EscapeColoring.GROWTH.options().stream()
                .filter(option -> option.id().equals(growth)).findFirst().orElseThrow());
        coloring = prepare();
    }

    @Benchmark
    public int[] color() {
        coloring.color(data, argb);
        return argb;
    }

    /** Once per change of a setting. */
    @Benchmark
    public TileColoring prepare() {
        return model.createColoring(values, MandelbrotFractal.DEFINITION);
    }
}

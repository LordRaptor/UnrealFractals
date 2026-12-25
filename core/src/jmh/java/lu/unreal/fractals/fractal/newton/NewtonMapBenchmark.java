package lu.unreal.fractals.fractal.newton;

import lu.unreal.fractals.engine.Cancellation;
import lu.unreal.fractals.engine.TileData;
import lu.unreal.fractals.engine.TileKernel;
import lu.unreal.fractals.engine.TileRegion;
import lu.unreal.fractals.engine.Viewport;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

/** One thread and 300x200 samples of the map of a root, and of the black area that it is known for. */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
public class NewtonMapBenchmark {

    private static final int WIDTH = 300;
    private static final int HEIGHT = 200;

    @Param({"3", "8"})
    int degree;

    @Param({"300", "1000"})
    int limit;

    private TileKernel map;
    private TileKernel black;
    private TileData data;

    @Setup
    public void setUp() {
        List<Root> roots = IntStream.range(0, degree)
                .mapToObj(k -> new Root(Math.cos(2 * Math.PI * k / degree), Math.sin(2 * Math.PI * k / degree))).toList();
        map = new NewtonMapKernel(NewtonMapFormula.of(new NewtonFormula(roots, 1, 0, 1e-6), 0), limit);
        black = new NewtonMapKernel(new NewtonMapFormula(
                new NewtonFormula(List.of(new Root(-1, 0), new Root(1, 0)), 1, 0, 1e-6), 2), limit);
        data = new TileData(map.channels(), WIDTH, HEIGHT);
    }

    @Benchmark
    public TileData map() {
        return calculate(map, NewtonMapFractal.INSTANCE.startViewport());
    }

    /** Always with three roots. */
    @Benchmark
    public TileData blackArea() {
        return calculate(black, new Viewport(0, 2.95, 0.05));
    }

    private TileData calculate(TileKernel kernel, Viewport viewport) {
        kernel.compute(new TileRegion(viewport.grid(WIDTH, HEIGHT), 0, 0, WIDTH, HEIGHT), data, Cancellation.NEVER);
        return data;
    }
}

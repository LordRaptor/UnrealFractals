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

/** One thread and 300x200 samples. With c = 0, the Newton kernel does the same work, so the two can be compared. */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
public class NovaBenchmark {

    private static final int WIDTH = 300;
    private static final int HEIGHT = 200;

    @Param({"3", "8"})
    int degree;

    @Param({"500", "2000"})
    int limit;

    private NewtonFormula newton;
    private TileKernel newtonKernel;
    private TileKernel withoutC;
    private TileKernel picture;
    private TileKernel plainPicture;
    private TileKernel map;
    private TileData data;

    @Setup
    public void setUp() {
        List<Root> roots = IntStream.range(0, degree)
                .mapToObj(k -> new Root(Math.cos(2 * Math.PI * k / degree), Math.sin(2 * Math.PI * k / degree))).toList();
        newton = new NewtonFormula(roots, 1, 0, NewtonParameters.DEFAULT_EPSILON);
        newtonKernel = new NewtonKernel(newton.withIterationLimit(limit));
        withoutC = new NovaKernel(new NovaFormula(newton, 0, 0), limit);
        picture = new NovaKernel(new NovaFormula(newton, -0.46, 0.03), limit);
        plainPicture = new PlainNovaKernel(new NovaFormula(newton, -0.46, 0.03), limit);
        map = new NovaMapKernel(new NovaMapFormula(newton, new NovaStart.AtRoot(0)), limit);
        data = new TileData(newtonKernel.channels(), WIDTH, HEIGHT);
    }

    @Benchmark
    public TileData newton() {
        return calculate(newtonKernel, Viewport.DEFAULT);
    }

    @Benchmark
    public TileData novaWithoutC() {
        return calculate(withoutC, Viewport.DEFAULT);
    }

    @Benchmark
    public TileData novaPicture() {
        return calculate(picture, NovaFractal.INSTANCE.startViewport());
    }

    @Benchmark
    public TileData novaMap() {
        return calculate(map, NovaMapFractal.INSTANCE.startViewport());
    }

    /** Without looking for cycles, which is what the black areas are. */
    @Benchmark
    public TileData novaPictureWithoutShortcut() {
        return calculate(plainPicture, NovaFractal.INSTANCE.startViewport());
    }

    /** What changing A costs before a map can be calculated. */
    @Benchmark
    public CriticalPoint findingTheStart() {
        NewtonFormula changed = new NewtonFormula(newton.roots(), 0.8, 0.45, newton.epsilon());
        return new NovaMapFormula(changed, new NovaStart.AtRoot(0)).startPoint();
    }

    private TileData calculate(TileKernel kernel, Viewport viewport) {
        kernel.compute(new TileRegion(viewport.grid(WIDTH, HEIGHT), 0, 0, WIDTH, HEIGHT), data, Cancellation.NEVER);
        return data;
    }
}

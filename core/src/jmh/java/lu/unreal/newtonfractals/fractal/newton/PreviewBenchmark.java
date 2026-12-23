package lu.unreal.newtonfractals.fractal.newton;

import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.engine.SampleGrid;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileRegion;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** Time to calculate a whole 1200x800 image of the default view on all processors, without coloring. */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
public class PreviewBenchmark {

    private static final int WIDTH = 1200;
    private static final int HEIGHT = 800;
    private static final int TILE = 64;

    @Param({"3", "8"})
    int degree;

    private ExecutorService workers;

    @Setup
    public void setUp() {
        workers = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors());
    }

    @TearDown
    public void tearDown() {
        workers.shutdownNow();
    }

    @State(Scope.Benchmark)
    public static class Resolution {

        /** Width and height are divided by this, as while dragging. */
        @Param({"1", "2", "4", "8"})
        int factor;
    }

    @Benchmark
    public int preview(Resolution resolution) throws Exception {
        return calculate(WIDTH / resolution.factor, HEIGHT / resolution.factor, 100);
    }

    /** The default final quality: 500 iterations and 2x2 samples per pixel. */
    @Benchmark
    public int finalQuality() throws Exception {
        return calculate(WIDTH * 2, HEIGHT * 2, 500);
    }

    private int calculate(int width, int height, int limit) throws Exception {
        NewtonParameters base = EvaluationBenchmark.parameters(degree, 1, 0);
        NewtonKernel kernel = new NewtonKernel(new NewtonParameters(base.roots(), 1, 0, limit, base.epsilon()));
        SampleGrid grid = new SampleGrid(0, 0, 4.0 / height, width, height);
        List<Callable<TileData>> tasks = new ArrayList<>();
        for (int y = 0; y < height; y += TILE) {
            for (int x = 0; x < width; x += TILE) {
                TileRegion region = new TileRegion(grid, x, y, Math.min(TILE, width - x), Math.min(TILE, height - y));
                tasks.add(() -> {
                    TileData data = new TileData(kernel.channels(), region.width(), region.height());
                    kernel.compute(region, data, Cancellation.NEVER);
                    return data;
                });
            }
        }
        int check = 0;
        for (Future<TileData> tile : workers.invokeAll(tasks)) {
            check += tile.get().bytes(NewtonKernel.ROOT)[0];
        }
        return check;
    }
}

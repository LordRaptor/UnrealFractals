package lu.unreal.newtonfractals.fractal.mandelbrot;

import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.engine.SampleGrid;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileKernel;
import lu.unreal.newtonfractals.engine.TileRegion;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.escape.EscapeTime;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** Time to calculate a whole 1200x800 image on all processors, without coloring, and what the shortcuts of the kernel save. */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
public class MandelbrotBenchmark {

    private static final int WIDTH = 1200;
    private static final int HEIGHT = 800;
    private static final int TILE = 64;

    /** Places that need different things, see docs/benchmarks/mandelbrot.md. */
    public enum Place {
        /** Mostly outside or in the parts with a formula. */
        START(-0.6, 0, 2.7),
        /** The edge of a tiny copy: many steps everywhere, and hardly any cycle is found in time. */
        SPIRALS(-0.7436438870371587, 0.13182590420531198, 1e-6),
        /** Half of it is a small copy of the set, which has no formula. */
        SMALL_COPY(-1.7548776662466927, 0, 0.05),
        /** Hardly anything else, and with slow cycles. */
        INSIDE_A_BULB(-0.1225611668766536, 0.7448617666197442, 0.12);

        final Viewport viewport;

        Place(double re, double im, double height) {
            viewport = new Viewport(re, im, height);
        }
    }

    @Param
    Place place;

    @Param({"1000", "5000"})
    int limit;

    private ExecutorService workers;

    @Setup
    public void setUp() {
        workers = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors());
    }

    @TearDown
    public void tearDown() {
        workers.shutdownNow();
    }

    @Benchmark
    public int withShortcuts() throws Exception {
        return calculate(new MandelbrotKernel(limit));
    }

    @Benchmark
    public int withoutShortcuts() throws Exception {
        return calculate(new PlainKernel(limit));
    }

    private int calculate(TileKernel kernel) throws Exception {
        SampleGrid grid = place.viewport.grid(WIDTH, HEIGHT);
        List<Callable<TileData>> tasks = grid.tiles(TILE).stream().<Callable<TileData>>map(region -> () -> {
            TileData data = new TileData(kernel.channels(), region.width(), region.height());
            kernel.compute(region, data, Cancellation.NEVER);
            return data;
        }).toList();
        int check = 0;
        for (Future<TileData> tile : workers.invokeAll(tasks)) {
            check += tile.get().shorts(EscapeTime.ITERATIONS)[0];
        }
        return check;
    }
}

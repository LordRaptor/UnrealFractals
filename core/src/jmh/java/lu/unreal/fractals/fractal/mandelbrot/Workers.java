package lu.unreal.fractals.fractal.mandelbrot;

import lu.unreal.fractals.engine.Cancellation;
import lu.unreal.fractals.engine.SampleGrid;
import lu.unreal.fractals.engine.TileData;
import lu.unreal.fractals.engine.TileKernel;
import lu.unreal.fractals.engine.TileRegion;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.escape.EscapeTime;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Calculates a whole 1200x800 image on all processors. */
final class Workers implements AutoCloseable {

    private static final int WIDTH = 1200;
    private static final int HEIGHT = 800;
    private static final int TILE = 64;

    private final ExecutorService threads = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors());

    /** @return something that depends on the result, so that nothing can be left out */
    int calculate(TileKernel kernel, Viewport viewport) throws Exception {
        SampleGrid grid = viewport.grid(WIDTH, HEIGHT);
        List<Callable<TileData>> tasks = grid.tiles(TILE).stream().<Callable<TileData>>map(region -> () -> {
            TileData data = new TileData(kernel.channels(), region.width(), region.height());
            kernel.compute(region, data, Cancellation.NEVER);
            return data;
        }).toList();
        int check = 0;
        for (Future<TileData> tile : threads.invokeAll(tasks)) {
            check += tile.get().shorts(EscapeTime.ITERATIONS)[0];
        }
        return check;
    }

    @Override
    public void close() {
        threads.shutdownNow();
    }
}

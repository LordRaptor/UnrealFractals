package lu.unreal.fractals.engine;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Calculates grids tile by tile on its own daemon threads. Knows nothing about the fractal beyond its {@link TileKernel}.
 * Jobs are worked on in the order they were submitted.
 */
public final class RenderEngine implements AutoCloseable {

    private final int threadCount;
    private final ExecutorService executor;
    private final List<Thread> threads = new ArrayList<>();
    private final Set<RenderJob> jobs = new HashSet<>();
    private boolean closed;

    /**
     * @param name     start of the thread names
     * @param priority thread priority, such as {@link Thread#NORM_PRIORITY}
     */
    public RenderEngine(String name, int threadCount, int priority) {
        this.threadCount = threadCount;
        // Threads are only created while submitting, so the list is guarded by this object's lock.
        executor = Executors.newFixedThreadPool(threadCount, task -> {
            Thread thread = new Thread(task, name + "-" + (threads.size() + 1));
            thread.setDaemon(true);
            thread.setPriority(priority);
            threads.add(thread);
            return thread;
        });
    }

    /** An engine that uses every processor at normal priority. */
    public static RenderEngine forPreview() {
        return new RenderEngine("preview", Runtime.getRuntime().availableProcessors(), Thread.NORM_PRIORITY);
    }

    /** An engine for a small picture next to the preview. With few threads at low priority, it never delays that. */
    public static RenderEngine forSmallPreview() {
        return new RenderEngine("small-preview", Math.max(1, Runtime.getRuntime().availableProcessors() / 4),
                Thread.MIN_PRIORITY);
    }

    /** An engine for long work, at low priority and with one processor left over, so that the app stays usable. */
    public static RenderEngine forExport() {
        return new RenderEngine("export", exportThreads(), Thread.MIN_PRIORITY);
    }

    /** One fewer than the number of processors, but at least 1. */
    public static int exportThreads() {
        return Math.max(1, Runtime.getRuntime().availableProcessors() - 1);
    }

    /** Starts calculating the grid, from the center outwards, and passes every finished tile to the sink. */
    public RenderJob submit(TileKernel kernel, SampleGrid grid, int tileSize, TileSink sink) {
        return submit(kernel, grid.tiles(tileSize), sink);
    }

    /** Starts calculating only these tiles, in this order. */
    public RenderJob submit(TileKernel kernel, List<TileRegion> regions, TileSink sink) {
        return submit(kernel, regions, sink, outcome -> { });
    }

    /** Also reports the end of the job, on a worker thread or on the one that cancels it, but never during this call. */
    RenderJob submit(TileKernel kernel, SampleGrid grid, int tileSize, TileSink sink, Consumer<RenderOutcome> onEnd) {
        return submit(kernel, grid.tiles(tileSize), sink, onEnd);
    }

    private synchronized RenderJob submit(TileKernel kernel, List<TileRegion> regions, TileSink sink,
                                          Consumer<RenderOutcome> onEnd) {
        if (closed) {
            throw new IllegalStateException("The render engine is closed");
        }
        if (regions.isEmpty()) {
            throw new IllegalArgumentException("There is nothing to calculate");
        }
        RenderJob job = new RenderJob(kernel, regions, sink);
        jobs.add(job);
        job.completion().thenAccept(outcome -> {
            remove(job);
            onEnd.accept(outcome);
        });
        for (int i = 0; i < Math.min(threadCount, regions.size()); i++) {
            executor.execute(job::work);
        }
        return job;
    }

    /**
     * Cancels all jobs and waits until the threads have ended. When called on one of those threads, such as by a
     * {@link TileSink}, they end soon after instead.
     */
    @Override
    public void close() {
        List<RenderJob> remaining;
        List<Thread> started;
        synchronized (this) {
            closed = true;
            remaining = List.copyOf(jobs);
            started = List.copyOf(threads);
            executor.shutdown();
        }
        remaining.forEach(RenderJob::cancel);
        if (started.contains(Thread.currentThread())) {
            return;
        }
        try {
            for (Thread thread : started) {
                thread.join();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private synchronized void remove(RenderJob job) {
        jobs.remove(job);
    }
}

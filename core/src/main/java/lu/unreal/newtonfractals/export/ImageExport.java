package lu.unreal.newtonfractals.export;

import lu.unreal.newtonfractals.coloring.Coloring;
import lu.unreal.newtonfractals.engine.Channel;
import lu.unreal.newtonfractals.engine.ChannelType;
import lu.unreal.newtonfractals.engine.Downsampler;
import lu.unreal.newtonfractals.engine.RenderEngine;
import lu.unreal.newtonfractals.engine.TileColoring;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileRegion;
import lu.unreal.newtonfractals.files.AtomicFiles;
import lu.unreal.newtonfractals.files.FileNames;
import lu.unreal.newtonfractals.job.Job;
import lu.unreal.newtonfractals.job.Progress;
import lu.unreal.newtonfractals.job.Progress.Step;
import lu.unreal.newtonfractals.job.ProgressReporter;
import lu.unreal.newtonfractals.scene.ImageSize;
import lu.unreal.newtonfractals.storage.StorageException;
import lu.unreal.newtonfractals.storage.StorageException.Problem;
import lu.unreal.newtonfractals.storage.StoredRender;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Colors a complete stored render and writes it as a PNG into its image directory. Nothing is calculated again, so one render
 * can be exported with any number of colorings, one after the other.
 *
 * <p>The image is made of square blocks of whole tiles that are also whole pixels: one tile, or 3x3 tiles for 3x3 samples per
 * pixel, because 512 is not a multiple of 3. A band is a full row of blocks. Its blocks are read, colored and averaged in
 * parallel; then its rows are compressed in parallel and written in order.
 *
 * <p><b>Memory</b> does not depend on the height of the image. One band takes at most 8 bytes per pixel, including its
 * compressed form, and is 512 pixels high at most (256 with 2x2 samples, 128 with 4x4). Narrow images use several rows of
 * blocks at once, about two blocks per thread. Every thread needs up to about 15 MB for a Newton fractal, or 25 MB with 3x3
 * samples; there are fewer threads if they would need more than half of the heap. For example, 7087x4724 pixels at 2x2 need
 * 15 MB plus those of the threads, and the widest possible image of 100,000 pixels 410 MB at 1x1.
 */
public final class ImageExport {

    private static final String ENDING = ".png";
    private static final Pattern FILE_NAME = Pattern.compile(".+\\.png");
    /** About how much is compressed at once. Larger strips would hardly become smaller. */
    private static final int STRIP_BYTES = 1 << 20;

    private final StoredRender render;
    private final TileColoring coloring;
    private final List<Channel> channels;
    private final OptionalInt dpi;
    private final int samplesPerSide;
    private final int width;
    private final int height;
    private final int tilesPerBlock;
    /** Side length of a block. */
    private final int blockPixels;
    private final int threads;
    private volatile boolean stopped;

    private ImageExport(StoredRender render, Coloring coloring, OptionalInt dpi) {
        this.render = render;
        this.dpi = dpi;
        this.coloring = coloring.createColoring();
        channels = coloring.model().channels();
        samplesPerSide = render.settings().quality().supersampling();
        width = render.settings().size().width();
        height = render.settings().size().height();
        int tileSize = StoredRender.tileSize();
        tilesPerBlock = tileSize % samplesPerSide == 0 ? 1 : samplesPerSide;
        blockPixels = tileSize * tilesPerBlock / samplesPerSide;
        threads = affordableThreads();
    }

    private int affordableThreads() {
        long samplesPerTile = (long) StoredRender.tileSize() * StoredRender.tileSize();
        long bytesPerSample = channels.stream().map(Channel::type).mapToLong(ChannelType::bytes).sum();
        // The file, the values and one channel being unpacked, the colors of a tile and of a block, and a strip.
        long perThread = samplesPerTile * (3 * bytesPerSample + 2 * Integer.BYTES)
                + samplesPerTile * tilesPerBlock * tilesPerBlock * Integer.BYTES + 3 * STRIP_BYTES;
        long affordable = (Runtime.getRuntime().maxMemory() / 2 - 8L * width * blockPixels) / perThread;
        return (int) Math.clamp(affordable, 1, RenderEngine.exportThreads());
    }

    /**
     * Starts an export at low priority. The job fails with a {@link StorageException} if the render is not complete, or if a
     * tile turns out to be damaged; then {@link StoredRender#calculate} repairs it. It also fails if nothing can be written into
     * the directory of the render, even if that is complete. The image appears only when it is
     * finished: after a failure or cancellation, there is no new file, and an existing one is unchanged.
     *
     * @param coloring what to use. It is not saved, see {@link StoredRender#saveColoring}
     * @param dpi      the resolution for printing to note in the image, which can be another one than that of the render
     * @param fileName a name for which {@link #isFileName} is true, such as {@link #freeFileName}
     * @param replace  whether to replace an existing image; otherwise, the job fails with {@link Problem#IMAGE_EXISTS}
     * @param listener receives the progress in rows of pixels, on the thread of the job. An exception fails the job
     */
    public static Job start(StoredRender render, Coloring coloring, OptionalInt dpi, String fileName, boolean replace,
                            Consumer<Progress> listener) {
        if (!isFileName(fileName)) {
            throw new IllegalArgumentException("Not a name for a PNG file: " + fileName);
        }
        if (!coloring.models().equals(render.settings().definition().fractal().colorModels())) {
            throw new IllegalArgumentException("The coloring belongs to another fractal");
        }
        Path target = render.imageDirectory().resolve(fileName);
        return render.startJob("image export", job -> {
            render.recount(job::isCancelled);
            if (!render.isComplete()) {
                throw new StorageException(Problem.INCOMPLETE, "Only " + render.tilesDone() + " of " + render.tilesTotal()
                        + " tiles of the render are finished");
            }
            Files.createDirectories(render.imageDirectory());
            AtomicFiles.deleteLeftovers(render.imageDirectory(), FILE_NAME, Duration.ZERO);
            checkReplace(target, replace);
            ProgressReporter reporter = new ProgressReporter(listener, Step.WORKING, 0, render.settings().size().height());
            ImageExport export = new ImageExport(render, coloring, dpi);
            try {
                AtomicFiles.write(target, true, out -> {
                    export.write(out, job, reporter);
                    checkReplace(target, replace); // again, because this took a while
                    job.throwIfCancelled();
                });
            } catch (FileSystemException e) {
                boolean renaming = e.getOtherFile() != null;
                if (renaming && Files.exists(target)) {
                    throw new StorageException(Problem.IMAGE_IN_USE, "The image " + target + " could not be replaced. Close it if "
                            + "it is open in another program, or choose another name", e);
                }
                throw e;
            }
        });
    }

    /** Notes the resolution for printing that the render was started with. */
    public static Job start(StoredRender render, Coloring coloring, String fileName, boolean replace,
                            Consumer<Progress> listener) {
        return start(render, coloring, render.settings().dpi(), fileName, replace, listener);
    }

    private static void checkReplace(Path target, boolean replace) throws StorageException {
        if (!replace && Files.exists(target)) {
            throw new StorageException(Problem.IMAGE_EXISTS, "There already is an image " + target);
        }
    }

    /** Whether this is a possible name of an image: a file name without a directory that ends with {@code .png}. */
    public static boolean isFileName(String name) {
        return FileNames.isPortable(name) && FILE_NAME.matcher(name).matches() && !name.startsWith(".");
    }

    /** Named after the color model, such as {@code by-root.png}, with a number if there already is such an image. */
    public static String freeFileName(StoredRender render, Coloring coloring) {
        String name = coloring.model().id();
        String candidate = name + ENDING;
        for (int i = 2; Files.exists(render.imageDirectory().resolve(candidate)); i++) {
            candidate = name + "-" + i + ENDING;
        }
        return candidate;
    }

    /** More space than any image of this size can need. */
    public static long maxImageBytes(ImageSize size) {
        return PngWriter.maxFileBytes(size.width(), size.height());
    }

    private void write(OutputStream out, Job job, ProgressReporter reporter) throws IOException {
        ExecutorService workers = Executors.newFixedThreadPool(threads, task -> {
            Thread thread = new Thread(task, "image export worker");
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY);
            return thread;
        });
        try {
            OutputStream buffered = new BufferedOutputStream(out);
            PngWriter png = new PngWriter(buffered, width, height, dpi);
            int blocksPerRow = Math.ceilDiv(width, blockPixels);
            int blockRowsPerBand = Math.ceilDiv(2 * threads, blocksPerRow);
            int bandRows = Math.min(height, blockPixels * blockRowsPerBand);
            // The first row is the last one of the previous band, which is needed to filter the next.
            int[] pixels = new int[Math.multiplyExact(width, bandRows + 1)];
            for (int top = 0; top < height; top += bandRows) {
                int rows = Math.min(bandRows, height - top);
                colorBand(pixels, top, rows, job, workers);
                compressBand(pixels, top, rows, job, workers, png);
                System.arraycopy(pixels, rows * width, pixels, 0, width);
                reporter.finished(rows);
            }
            png.finish();
            buffered.flush();
        } finally {
            // Not by interrupting, because a tile whose reading is interrupted would look unreadable.
            stopped = true;
            workers.shutdown();
            awaitEnd(workers);
        }
    }

    private void colorBand(int[] pixels, int top, int rows, Job job, ExecutorService workers) throws IOException {
        List<Future<?>> tasks = new ArrayList<>();
        for (int y = top; y < top + rows; y += blockPixels) {
            for (int x = 0; x < width; x += blockPixels) {
                int blockX = x;
                int blockY = y;
                tasks.add(workers.submit(() -> {
                    if (!stopped) {
                        job.throwIfCancelled();
                        colorBlock(blockX, blockY, pixels, (blockY - top + 1) * width + blockX);
                    }
                    return null;
                }));
            }
        }
        for (Future<?> task : tasks) {
            await(task);
        }
    }

    private void compressBand(int[] pixels, int top, int rows, Job job, ExecutorService workers, PngWriter png)
            throws IOException {
        List<Future<PngWriter.Strip>> strips = new ArrayList<>();
        int maxStripRows = Math.max(1, STRIP_BYTES / PngWriter.rowBytes(width));
        // Every row of blocks is divided anew, so that the file does not depend on the number of threads.
        for (int blockTop = top; blockTop < top + rows; blockTop += blockPixels) {
            int blockEnd = Math.min(blockTop + blockPixels, height);
            for (int y = blockTop; y < blockEnd; y += maxStripRows) {
                int first = y;
                int stripRows = Math.min(maxStripRows, blockEnd - y);
                strips.add(workers.submit(() -> {
                    if (stopped) {
                        throw new CancellationException(); // nobody waits for it any more
                    }
                    job.throwIfCancelled();
                    return PngWriter.compress(pixels, (first - top + 1) * width, width, stripRows, first == 0,
                            first + stripRows == height);
                }));
            }
        }
        for (Future<PngWriter.Strip> strip : strips) {
            png.append(await(strip));
        }
    }

    /** Reads all tiles of a block and puts its pixels into the image. */
    private void colorBlock(int x, int y, int[] pixels, int offset) throws IOException {
        int blockWidth = Math.min(blockPixels, width - x);
        int blockHeight = Math.min(blockPixels, height - y);
        int stride = blockWidth * samplesPerSide;
        int[] samples = new int[stride * blockHeight * samplesPerSide];
        int tileSize = StoredRender.tileSize();
        for (int sampleY = 0; sampleY < blockHeight * samplesPerSide; sampleY += tileSize) {
            for (int sampleX = 0; sampleX < stride; sampleX += tileSize) {
                TileRegion region = render.region((x * samplesPerSide + sampleX) / tileSize,
                        (y * samplesPerSide + sampleY) / tileSize);
                TileData data = render.readTile(region, channels);
                if (tilesPerBlock == 1) {
                    coloring.color(data, samples);
                } else {
                    int[] colors = new int[region.width() * region.height()];
                    coloring.color(data, colors);
                    for (int row = 0; row < region.height(); row++) {
                        System.arraycopy(colors, row * region.width(), samples, (sampleY + row) * stride + sampleX,
                                region.width());
                    }
                }
            }
        }
        Downsampler.average(samples, blockWidth, blockHeight, samplesPerSide, pixels, offset, width);
    }

    private static <T> T await(Future<T> task) throws IOException {
        try {
            return task.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("The export was interrupted", e);
        } catch (ExecutionException e) {
            switch (e.getCause()) {
                case IOException cause -> throw cause;
                case RuntimeException cause -> throw cause;
                case Error cause -> throw cause;
                default -> throw new IllegalStateException(e.getCause());
            }
        }
    }

    private static void awaitEnd(ExecutorService workers) {
        try {
            workers.awaitTermination(1, TimeUnit.MINUTES);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

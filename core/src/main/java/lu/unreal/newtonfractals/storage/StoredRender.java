package lu.unreal.newtonfractals.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import lu.unreal.newtonfractals.coloring.Coloring;
import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.engine.Channel;
import lu.unreal.newtonfractals.engine.RenderEngine;
import lu.unreal.newtonfractals.engine.RenderJob;
import lu.unreal.newtonfractals.engine.RenderOutcome;
import lu.unreal.newtonfractals.engine.SampleGrid;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileKernel;
import lu.unreal.newtonfractals.engine.TileRegion;
import lu.unreal.newtonfractals.files.AtomicFiles;
import lu.unreal.newtonfractals.files.TextFiles;
import lu.unreal.newtonfractals.fractal.Fractal;
import lu.unreal.newtonfractals.job.Job;
import lu.unreal.newtonfractals.job.Progress;
import lu.unreal.newtonfractals.job.ProgressReporter;
import lu.unreal.newtonfractals.json.FileFormatException;
import lu.unreal.newtonfractals.json.JsonFields;
import lu.unreal.newtonfractals.scene.DescriptionJson;
import lu.unreal.newtonfractals.storage.StorageException.Problem;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * A render in a directory, which can be calculated in several sessions and then be exported with any color model. What is
 * finished stays finished, whatever happens to the process.
 *
 * <p>The directory contains {@code render.json}, {@code coloring.json}, the directories {@code tiles} and {@code images},
 * and a lock file. Other files are never touched.
 *
 * <p>Can be used by any thread. Methods that access the disk can take a while and should not be called on the thread of
 * a GUI, except for those that start a {@link Job}.
 */
public final class StoredRender {

    private static final String SETTINGS_FILE = "render.json";
    private static final String COLORING_FILE = "coloring.json";
    private static final String TILE_DIRECTORY = "tiles";
    private static final String IMAGE_DIRECTORY = "images";

    private static final Pattern JSON_FILES = Pattern.compile("(render|coloring)\\.json");
    /** Colorings are saved without locking the directory, but never take this long. */
    private static final Duration LONGEST_JSON_WRITE = Duration.ofHours(1);

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final Path directory;
    private final RenderSettings settings;
    private final TileKernel kernel;
    private final TileStore tiles;
    /** All tiles of the render, from the center outwards. */
    private final List<TileRegion> regions;
    /** Tiles that look finished, but turned out to be damaged. */
    private final Set<TileRegion> damaged = ConcurrentHashMap.newKeySet();
    private volatile int tilesDone;

    private StoredRender(Path directory, RenderSettings settings) {
        this.directory = directory;
        this.settings = settings;
        kernel = settings.definition().createKernel(settings.quality().iterationLimit());
        tiles = new TileStore(directory.resolve(TILE_DIRECTORY), RenderCodec.hash(settings), kernel.channels());
        regions = settings.grid().tiles(TileCodec.TILE_SIZE);
    }

    /**
     * Prepares a new render without calculating anything yet.
     *
     * @param directory is created if necessary. It may contain other files, as long as their names are not needed
     * @param coloring  see {@link #saveColoring}
     * @throws StorageException in particular if there already is a render, which is never changed or continued by this method
     */
    public static StoredRender create(Path directory, RenderSettings settings, Coloring coloring) throws StorageException {
        Path absolute = directory.toAbsolutePath().normalize();
        requireMatch(settings, coloring);
        if (Files.exists(absolute) && !Files.isDirectory(absolute)) {
            throw new StorageException(Problem.NAME_TAKEN, absolute + " is not a folder");
        }
        requireFreeNames(absolute, settings); // before a lock file appears in a directory that turns out to be unsuitable
        try {
            Files.createDirectories(absolute);
        } catch (IOException e) {
            throw new StorageException(Problem.ACCESS_FAILED, "Could not create the folder " + absolute, e);
        }
        StoredRender render = new StoredRender(absolute, settings);
        try (DirectoryLock _ = DirectoryLock.acquire(absolute)) {
            requireFreeNames(absolute, settings);
            AtomicFiles.write(absolute.resolve(SETTINGS_FILE), true,
                    RenderCodec.write(settings).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw StorageException.writing(absolute, e);
        }
        render.saveColoring(coloring);
        return render;
    }

    private static void requireFreeNames(Path directory, RenderSettings settings) throws StorageException {
        if (Files.exists(directory.resolve(SETTINGS_FILE))) {
            boolean same;
            try {
                RenderSettings existing = readSettings(directory, List.of(settings.definition().fractal()));
                same = Arrays.equals(RenderCodec.hash(existing), RenderCodec.hash(settings));
            } catch (StorageException e) {
                same = false;
            }
            throw same ? new StorageException(Problem.SAME_RENDER_EXISTS, "The folder " + directory
                    + " already contains this render. Open it to continue")
                    : new StorageException(Problem.OTHER_RENDER_EXISTS, "The folder " + directory
                    + " already contains another render. Choose another folder");
        }
        for (String name : List.of(COLORING_FILE, TILE_DIRECTORY, IMAGE_DIRECTORY)) {
            if (Files.exists(directory.resolve(name))) {
                throw new StorageException(Problem.NAME_TAKEN, "The folder " + directory + " already contains \"" + name
                        + "\", which does not belong to a render. Choose another folder");
            }
        }
    }

    /**
     * Opens an existing render, finished or not. Tiles are counted, but their data is only checked when it is used.
     *
     * @param known the fractals that may appear
     */
    public static StoredRender open(Path directory, List<? extends Fractal<?>> known) throws StorageException {
        Path absolute = directory.toAbsolutePath().normalize();
        StoredRender render = new StoredRender(absolute, readSettings(absolute, known));
        render.findFinishedTiles();
        return render;
    }

    /** Only reads what a render shows, without looking at its tiles. */
    public static RenderSettings readSettings(Path directory, List<? extends Fractal<?>> known) throws StorageException {
        Path file = directory.resolve(SETTINGS_FILE);
        try {
            return RenderCodec.read(TextFiles.read(file, "a render"), known);
        } catch (NoSuchFileException e) {
            throw new StorageException(Problem.NOT_A_RENDER, "There is no render in the folder " + directory, e);
        } catch (FileFormatException e) {
            throw new StorageException(Problem.UNREADABLE, "The render cannot be read: " + e.getMessage(), e);
        } catch (StorageException e) {
            throw e;
        } catch (IOException e) {
            throw StorageException.reading(file, e);
        }
    }

    public Path directory() {
        return directory;
    }

    /** Where images of this render belong. May not exist yet. */
    public Path imageDirectory() {
        return directory.resolve(IMAGE_DIRECTORY);
    }

    public RenderSettings settings() {
        return settings;
    }

    public int tilesTotal() {
        return regions.size();
    }

    /** Finished tiles, up to date also while calculating. Goes down if tiles turn out to be damaged. */
    public int tilesDone() {
        return tilesDone;
    }

    public boolean isComplete() {
        return tilesDone == tilesTotal();
    }

    /** What {@code coloring.json} contains, or the default colors if there is no such file. */
    public Coloring coloring() throws StorageException {
        Path file = directory.resolve(COLORING_FILE);
        try {
            return DescriptionJson.readColoring(JsonFields.parse(TextFiles.read(file, "a coloring")), settings.definition());
        } catch (NoSuchFileException e) {
            return Coloring.defaults(settings.definition().fractal().colorModels());
        } catch (FileFormatException e) {
            throw new StorageException(Problem.UNREADABLE, "The colors of the render cannot be read: " + e.getMessage(), e);
        } catch (IOException e) {
            throw StorageException.reading(file, e);
        }
    }

    /** Replaces {@code coloring.json}, which is what {@link #coloring} returns. Possible at any time, also during a job. */
    public void saveColoring(Coloring coloring) throws StorageException {
        requireMatch(settings, coloring);
        try {
            String text = GSON.toJson(DescriptionJson.write(coloring)) + "\n";
            AtomicFiles.write(directory.resolve(COLORING_FILE), true, text.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw StorageException.writing(directory, e);
        }
    }

    private static void requireMatch(RenderSettings settings, Coloring coloring) {
        if (!coloring.models().equals(settings.definition().fractal().colorModels())) {
            throw new IllegalArgumentException("The coloring belongs to another fractal");
        }
    }

    /**
     * Calculates the missing tiles and replaces damaged ones, at low priority. To pause, cancel the job; to continue, call this
     * again, also after opening the directory anew. Only unfinished tiles are lost. The same happens after a failure, whose
     * cause is a {@link StorageException} unless the calculation itself went wrong.
     *
     * <p>Every worker writes the tile that it calculated before it starts the next one, so there are never more tiles in memory
     * than {@link RenderEngine#exportThreads}.
     *
     * @param listener receives the progress in tiles, first at the start and then after every tile, on threads of the job but
     *                 never on two at once. Calculating waits for it, so it should return quickly. An exception fails the job
     */
    public Job calculate(Consumer<Progress> listener) {
        return startJob("render", job -> {
            tiles.createDirectory();
            tiles.deleteLeftovers();
            Set<TileRegion> stored = findFinishedTiles();
            ProgressReporter reporter = new ProgressReporter(progress -> {
                tilesDone = (int) progress.done();
                listener.accept(progress);
            }, stored.size(), regions.size());
            RenderOutcome outcome;
            try (RenderEngine engine = RenderEngine.forExport()) {
                ResumingKernel resuming = new ResumingKernel(stored, reporter);
                RenderJob calculation = engine.submit(resuming, settings.grid(), TileCodec.TILE_SIZE, tile -> {
                    if (resuming.reused.remove(tile.region())) {
                        return;
                    }
                    tiles.write(tile);
                    damaged.remove(tile.region());
                    reporter.finished(1);
                });
                job.onCancel(calculation::cancel);
                outcome = calculation.completion().join();
            }
            switch (outcome.status()) {
                case COMPLETED -> { }
                case CANCELLED -> throw new CancellationException();
                case FAILED -> throw outcome.cause();
            }
        });
    }

    /** Takes the values of finished tiles from their files, after checking them, and calculates all others. */
    private final class ResumingKernel implements TileKernel {

        private final Set<TileRegion> stored;
        private final ProgressReporter reporter;
        /** Tiles that are not to be written again. */
        final Set<TileRegion> reused = ConcurrentHashMap.newKeySet();

        ResumingKernel(Set<TileRegion> stored, ProgressReporter reporter) {
            this.stored = stored;
            this.reporter = reporter;
        }

        @Override
        public List<Channel> channels() {
            return kernel.channels();
        }

        @Override
        public boolean compute(TileRegion region, TileData out, Cancellation cancel) {
            if (stored.contains(region)) {
                if (canReuse(region, out)) {
                    reused.add(region);
                    return true;
                }
                reporter.lost(1);
            }
            return kernel.compute(region, out, cancel);
        }

        private boolean canReuse(TileRegion region, TileData out) {
            try {
                return tiles.read(region, out);
            } catch (IOException e) {
                return false; // if the disk does not work, writing the tile will fail as well
            }
        }
    }

    /**
     * Reads a tile and checks all of its data.
     *
     * @param region   one of the tiles of {@code settings().grid()}, see {@link #region}
     * @param channels the channels to read, which can be only some of those of the fractal
     * @throws StorageException {@link Problem#INCOMPLETE} if the tile is missing or damaged. From then on, it does not
     *                          count as done
     */
    public TileData readTile(TileRegion region, List<Channel> channels) throws StorageException {
        TileData data = new TileData(channels, region.width(), region.height());
        try {
            if (tiles.read(region, data)) {
                return data;
            }
        } catch (IOException e) {
            throw StorageException.reading(tiles.file(region), e);
        }
        synchronized (damaged) {
            if (damaged.add(region)) {
                tilesDone--;
            }
        }
        throw new StorageException(Problem.INCOMPLETE, "Tile " + tiles.file(region).getFileName()
                + " of the render is missing or damaged. Continue the render to calculate it again");
    }

    /** Runs work while no other job, in any process, can use this directory. Fails if the render is no longer the same. */
    public Job startJob(String name, Job.Body body) {
        return Job.start(name, job -> {
            RenderSettings current = readSettings(directory, List.of(settings.definition().fractal()));
            if (!Arrays.equals(RenderCodec.hash(current), RenderCodec.hash(settings))) {
                throw new StorageException(Problem.SETTINGS_CHANGED, "The folder " + directory
                        + " now contains another render");
            }
            try (DirectoryLock _ = DirectoryLock.acquire(directory)) {
                AtomicFiles.deleteLeftovers(directory, JSON_FILES, LONGEST_JSON_WRITE);
                body.run(job);
            } catch (IOException e) {
                throw StorageException.writing(directory, e);
            }
        });
    }

    /** Side length of the tiles in samples, except at the right and bottom edges. */
    public static int tileSize() {
        return TileCodec.TILE_SIZE;
    }

    /** The tile at this column and row, counted in tiles. */
    public TileRegion region(int column, int row) {
        SampleGrid grid = settings.grid();
        int size = TileCodec.TILE_SIZE;
        int x = Math.multiplyExact(column, size);
        int y = Math.multiplyExact(row, size);
        return new TileRegion(grid, x, y, Math.min(size, grid.width() - x), Math.min(size, grid.height() - y));
    }

    /** Looks at the disk again, in case another process has worked on the render or files were deleted. */
    public void recount() {
        findFinishedTiles();
    }

    /** Also updates the number of finished tiles. */
    private Set<TileRegion> findFinishedTiles() {
        Set<TileRegion> finished = new HashSet<>();
        for (TileRegion region : regions) {
            if (!damaged.contains(region) && tiles.looksFinished(region)) {
                finished.add(region);
            }
        }
        tilesDone = finished.size();
        return finished;
    }
}

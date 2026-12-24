package lu.unreal.newtonfractals.export;

import lu.unreal.newtonfractals.coloring.ColorModel;
import lu.unreal.newtonfractals.coloring.Coloring;
import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.engine.Downsampler;
import lu.unreal.newtonfractals.engine.RenderOutcome;
import lu.unreal.newtonfractals.engine.RenderOutcome.Status;
import lu.unreal.newtonfractals.engine.SampleGrid;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileKernel;
import lu.unreal.newtonfractals.engine.TileRegion;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.FractalDefinition;
import lu.unreal.newtonfractals.fractal.newton.NewtonFormula;
import lu.unreal.newtonfractals.fractal.newton.NewtonFractal;
import lu.unreal.newtonfractals.fractal.newton.Root;
import lu.unreal.newtonfractals.job.Job;
import lu.unreal.newtonfractals.job.Progress;
import lu.unreal.newtonfractals.scene.ImageSize;
import lu.unreal.newtonfractals.scene.Quality;
import lu.unreal.newtonfractals.storage.ChildProcess;
import lu.unreal.newtonfractals.storage.RenderSettings;
import lu.unreal.newtonfractals.storage.StorageException;
import lu.unreal.newtonfractals.storage.StorageException.Problem;
import lu.unreal.newtonfractals.storage.StoredRender;
import lu.unreal.newtonfractals.storage.TestFractal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class ImageExportTest {

    private static final Consumer<Progress> IGNORE = progress -> { };
    private static final TestFractal FRACTAL = new TestFractal();

    @TempDir
    Path directory;

    /** Samples have unrelated colors, so a single one in a wrong place changes a pixel. Tiles have 512x512 samples. */
    @ParameterizedTest
    @CsvSource({
            "1, 1, 1", "1, 1, 3", "1, 1, 4",
            "1, 1500, 1", "1500, 1, 2", "3, 700, 3",
            "512, 512, 1", "513, 511, 1", "1025, 513, 2",
            "170, 171, 3", "171, 170, 3", "341, 342, 3", "513, 512, 3", "600, 520, 3", // tile borders inside pixels
            "129, 257, 4"})
    void isTheSameAsWithoutTiles(int width, int height, int supersampling) throws IOException {
        RenderSettings settings = FRACTAL.settings(width, height, supersampling);
        StoredRender render = calculated(settings, FRACTAL.coloring());
        for (ColorModel model : FRACTAL.colorModels()) {
            Coloring coloring = FRACTAL.coloring().withModel(model);
            assertArrayEquals(expected(settings, coloring), export(render, coloring));
        }
        assertEquals(Set.of("noise.png", "stripes.png"), images());
    }

    @Test
    void exportsANewtonFractalWithEveryColorModel() throws IOException {
        NewtonFormula formula = new NewtonFormula(List.of(new Root(1, 0), new Root(-0.5, 0.8), new Root(-0.5, -0.8)), 0.7,
                0, 1e-6);
        RenderSettings settings = new RenderSettings(new FractalDefinition<>(NewtonFractal.INSTANCE, formula),
                Viewport.DEFAULT, new Quality(100, 3), new ImageSize(200, 180), OptionalInt.of(300));
        Coloring coloring = Coloring.defaults(NewtonFractal.INSTANCE.colorModels());
        StoredRender render = calculated(settings, coloring);
        for (ColorModel model : coloring.models()) {
            assertArrayEquals(expected(settings, coloring.withModel(model)), export(render, coloring.withModel(model)));
        }
        assertEquals(4, images().size());
        FractalDefinition<?> other = new FractalDefinition<>(NewtonFractal.INSTANCE, new NewtonFormula(formula.roots(), 1, 0, 1e-6));
        TileRegion whole = new TileRegion(settings.grid(), 0, 0, settings.grid().width(), settings.grid().height());
        assertFalse(Arrays.equals(expected(settings, coloring), expected(settings, coloring, other, whole)),
                "the colors depend on A, so the export used that of the render");
    }

    @Test
    void refusesAnIncompleteRender() throws IOException {
        RenderSettings settings = FRACTAL.settings(600, 300, 1);
        StoredRender render = StoredRender.create(directory, settings, FRACTAL.coloring());
        assertEquals(Problem.INCOMPLETE, failure(start(render)).problem());
        assertEquals(RenderOutcome.COMPLETED, render.calculate(IGNORE).completion().join());
        Files.delete(directory.resolve("tiles/1-0.tile"));
        assertEquals(Problem.INCOMPLETE, failure(start(render)).problem());
        assertEquals(1, render.tilesDone());
        assertFalse(Files.exists(render.imageDirectory()));
    }

    /** The last tile is damaged, so that most of the image has been written when that is noticed. */
    @Test
    void aDamagedTileGivesNoImage() throws IOException {
        StoredRender render = calculated(FRACTAL.settings(700, 9000, 1), FRACTAL.coloring());
        Path tile = directory.resolve("tiles/1-17.tile");
        byte[] content = Files.readAllBytes(tile);
        content[content.length - 5]++;
        Files.write(tile, content);
        assertEquals(Problem.INCOMPLETE, failure(start(render)).problem());
        assertEquals(Set.of(), images());
        assertFalse(render.isComplete());
        assertEquals(RenderOutcome.COMPLETED, render.calculate(IGNORE).completion().join());
        assertArrayEquals(expected(render.settings(), FRACTAL.coloring()), export(render, FRACTAL.coloring()));
    }

    @Test
    void replacesAnImageOnlyWhenAsked() throws IOException {
        StoredRender render = calculated(FRACTAL.settings(20, 10, 1), FRACTAL.coloring());
        assertEquals("noise.png", ImageExport.freeFileName(render, FRACTAL.coloring()));
        export(render, FRACTAL.coloring());
        assertEquals("noise-2.png", ImageExport.freeFileName(render, FRACTAL.coloring()));
        Path image = render.imageDirectory().resolve("noise.png");
        Files.writeString(image, "old");
        assertEquals(Problem.IMAGE_EXISTS, failure(start(render)).problem());
        assertEquals("old", Files.readString(image));
        assertEquals(RenderOutcome.COMPLETED,
                ImageExport.start(render, FRACTAL.coloring(), "noise.png", true, IGNORE).completion().join());
        assertArrayEquals(expected(render.settings(), FRACTAL.coloring()), read(image));
        assertEquals(Set.of("noise.png"), images());
    }

    @Test
    void canNoteAnotherResolutionForPrinting() throws IOException {
        StoredRender render = calculated(FRACTAL.settings(20, 10, 1), FRACTAL.coloring());
        export(render, FRACTAL.coloring());
        assertEquals(RenderOutcome.COMPLETED, ImageExport.start(render, FRACTAL.coloring(), OptionalInt.of(300), "b.png",
                false, IGNORE).completion().join());
        byte[] chunk = {'p', 'H', 'Y', 's', 0, 0, 0x2E, 0x23, 0, 0, 0x2E, 0x23, 1}; // 11811 pixels per meter
        String wanted = new String(chunk, StandardCharsets.ISO_8859_1);
        assertFalse(Files.readString(render.imageDirectory().resolve("noise.png"), StandardCharsets.ISO_8859_1)
                .contains("pHYs"));
        assertTrue(Files.readString(render.imageDirectory().resolve("b.png"), StandardCharsets.ISO_8859_1).contains(wanted));
    }

    @Test
    void cancellingLeavesNothing() throws IOException {
        StoredRender render = calculated(FRACTAL.settings(30, 9000, 1), FRACTAL.coloring());
        Files.createDirectory(render.imageDirectory());
        Files.write(render.imageDirectory().resolve("noise.png.0123456789abcdef.tmp"), new byte[9]);
        Files.writeString(render.imageDirectory().resolve("stripes.png"), "old");
        // The first report comes before the first row, on the thread of the job, which waits until it is cancelled.
        CompletableFuture<Job> job = new CompletableFuture<>();
        List<Progress> reports = new ArrayList<>();
        job.complete(ImageExport.start(render, FRACTAL.coloring().withModel(TestFractal.STRIPES), "stripes.png", true,
                progress -> {
                    reports.add(progress);
                    job.join().cancel();
                }));
        assertEquals(RenderOutcome.CANCELLED, job.join().completion().join());
        assertTrue(reports.getLast().done() < 9000);
        assertEquals(Set.of("stripes.png"), images());
        assertEquals("old", Files.readString(render.imageDirectory().resolve("stripes.png")));
    }

    /** On Windows, a file that another program has open looks the same as this. */
    @Test
    void saysWhichImageCannotBeReplaced() throws IOException {
        StoredRender render = calculated(FRACTAL.settings(20, 10, 1), FRACTAL.coloring());
        Files.createDirectories(render.imageDirectory().resolve("noise.png/content"));
        StorageException failure = failure(ImageExport.start(render, FRACTAL.coloring(), "noise.png", true, IGNORE));
        assertEquals(Problem.IMAGE_IN_USE, failure.problem());
        assertTrue(failure.getMessage().contains("noise.png could not be replaced"), failure.getMessage());
        assertFalse(failure.getMessage().contains(".tmp"), failure.getMessage());
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void anImageThatIsOpenElsewhereIsNotReplaced() throws IOException {
        StoredRender render = calculated(FRACTAL.settings(20, 10, 1), FRACTAL.coloring());
        export(render, FRACTAL.coloring());
        try (RandomAccessFile _ = new RandomAccessFile(render.imageDirectory().resolve("noise.png").toFile(), "r")) {
            assertEquals(Problem.IMAGE_IN_USE,
                    failure(ImageExport.start(render, FRACTAL.coloring(), "noise.png", true, IGNORE)).problem());
        }
    }

    /** The first report comes after the first look at the directory, and before the image is written. */
    @Test
    void neverReplacesAnImageThatAppearsMeanwhile() throws IOException {
        StoredRender render = calculated(FRACTAL.settings(20, 10, 1), FRACTAL.coloring());
        Path image = render.imageDirectory().resolve("noise.png");
        Job job = ImageExport.start(render, FRACTAL.coloring(), "noise.png", false, progress -> {
            if (progress.done() == 0) {
                try {
                    Files.writeString(image, "other");
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
        });
        assertEquals(Problem.IMAGE_EXISTS, failure(job).problem());
        assertEquals("other", Files.readString(image));
        assertEquals(Set.of("noise.png"), images());
    }

    @Test
    void canBeCancelledUntilTheImageAppears() throws IOException {
        StoredRender render = calculated(FRACTAL.settings(20, 10, 1), FRACTAL.coloring());
        CompletableFuture<Job> job = new CompletableFuture<>();
        job.complete(ImageExport.start(render, FRACTAL.coloring(), "noise.png", false, progress -> {
            if (progress.done() == progress.total()) {
                job.join().cancel();
            }
        }));
        assertEquals(RenderOutcome.CANCELLED, job.join().completion().join());
        assertEquals(Set.of(), images());
    }

    /** Otherwise the directory could be deleted, or the app closed, under a thread that still reads. */
    @Test
    void endsOnlyAfterItsThreads() throws IOException {
        CompletableFuture<Job> job = new CompletableFuture<>();
        CountDownLatch otherStarted = new CountDownLatch(1);
        AtomicBoolean otherEnded = new AtomicBoolean();
        ColorModel model = new TestFractal.Model("breaks", List.of(TestFractal.BYTE), (data, argb) -> {
            try {
                if (data.bytes(TestFractal.BYTE)[0] == 0) { // the first tile, whose failure ends the export
                    otherStarted.await(1, TimeUnit.SECONDS); // with a single thread, the other one never starts
                    throw new IllegalStateException();
                }
                otherStarted.countDown();
                job.join().completion().completeOnTimeout(null, 300, TimeUnit.MILLISECONDS).join();
                otherEnded.set(true);
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
        });
        TestFractal fractal = new TestFractal(1, region -> { }, List.of(model));
        StoredRender render = calculated(fractal.settings(1024, 10, 1), fractal.coloring());
        job.complete(ImageExport.start(render, fractal.coloring(), "a.png", false, IGNORE));
        assertInstanceOf(IllegalStateException.class, job.join().completion().join().cause());
        assertTrue(otherEnded.get() || otherStarted.getCount() == 1);
    }

    @Test
    void reportsProgressInRows() throws IOException {
        StoredRender render = calculated(FRACTAL.settings(30, 9000, 1), FRACTAL.coloring());
        List<Progress> reports = new ArrayList<>();
        ImageExport.start(render, FRACTAL.coloring(), "a.png", false, reports::add).completion().join();
        assertEquals(0, reports.getFirst().done());
        assertEquals(1, reports.getLast().fraction());
        assertEquals(9000, reports.getLast().total());
    }

    @Test
    void acceptsOnlyPlainFileNames() throws IOException {
        StoredRender render = StoredRender.create(directory, FRACTAL.settings(1, 1, 1), FRACTAL.coloring());
        for (String name : List.of("", ".png", "a.jpg", "../a.png", "a/b.png", "a\\b.png", "c:a.png", "a\n.png", "a?.png",
                "nul.png", "CON.png", "com1.png")) {
            assertFalse(ImageExport.isFileName(name), name);
            assertThrows(IllegalArgumentException.class,
                    () -> ImageExport.start(render, FRACTAL.coloring(), name, false, IGNORE));
        }
        assertTrue(ImageExport.isFileName("Mein schönes Bild 2.png"));
    }

    /** The image has 127 MB before compression. */
    @Test
    void needsLittleMemory() throws Exception {
        calculated(LargeExport.settings(), FRACTAL.coloring());
        Process child = ChildProcess.start(LargeExport.class, List.of("-Xmx64m"), directory);
        assertEquals(0, child.waitFor());
        assertTrue(LargeExport.SIDE * LargeExport.SIDE * 3L > 1.8 * (64 << 20));

        Path file = directory.resolve("images/noise.png");
        try (ImageInputStream in = ImageIO.createImageInputStream(file.toFile())) {
            ImageReader reader = ImageIO.getImageReaders(in).next();
            reader.setInput(in);
            assertEquals(LargeExport.SIDE, reader.getWidth(0));
            assertEquals(LargeExport.SIDE, reader.getHeight(0));
            ImageReadParam lastRows = reader.getDefaultReadParam();
            lastRows.setSourceRegion(new Rectangle(0, LargeExport.SIDE - 2, LargeExport.SIDE, 2));
            BufferedImage image = reader.read(0, lastRows);
            SampleGrid grid = LargeExport.settings().grid();
            TileRegion region = new TileRegion(grid, 0, LargeExport.SIDE - 2, LargeExport.SIDE, 2);
            assertArrayEquals(expected(LargeExport.settings(), FRACTAL.coloring(), region),
                    image.getRGB(0, 0, LargeExport.SIDE, 2, null, 0, LargeExport.SIDE));
            reader.dispose();
        }
    }

    static final class LargeExport {

        static final int SIDE = 6500;

        static RenderSettings settings() {
            RenderSettings noisy = FRACTAL.settings(SIDE, SIDE, 1);
            return new RenderSettings(new FractalDefinition<>(FRACTAL, TestFractal.PLAIN), noisy.viewport(), noisy.quality(),
                    noisy.size(), noisy.dpi());
        }

        public static void main(String[] args) throws IOException {
            StoredRender render = StoredRender.open(Path.of(args[0]), List.of(FRACTAL));
            RenderOutcome outcome = start(render).completion().join();
            if (outcome.status() != Status.COMPLETED) {
                throw new IllegalStateException(outcome.cause());
            }
        }
    }

    private StoredRender calculated(RenderSettings settings, Coloring coloring) throws IOException {
        StoredRender render = StoredRender.create(directory, settings, coloring);
        assertEquals(RenderOutcome.COMPLETED, render.calculate(IGNORE).completion().join());
        return render;
    }

    private static Job start(StoredRender render) {
        return ImageExport.start(render, FRACTAL.coloring(), "noise.png", false, IGNORE);
    }

    private static int[] export(StoredRender render, Coloring coloring) throws IOException {
        String name = ImageExport.freeFileName(render, coloring);
        RenderOutcome outcome = ImageExport.start(render, coloring, name, false, IGNORE).completion().join();
        assertEquals(RenderOutcome.COMPLETED, outcome);
        return read(render.imageDirectory().resolve(name));
    }

    private static int[] read(Path file) throws IOException {
        BufferedImage image = ImageIO.read(file.toFile());
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }

    /** Calculates, colors and averages the whole image at once. */
    private static int[] expected(RenderSettings settings, Coloring coloring) {
        SampleGrid grid = settings.grid();
        return expected(settings, coloring, new TileRegion(grid, 0, 0, grid.width(), grid.height()));
    }

    private static int[] expected(RenderSettings settings, Coloring coloring, TileRegion region) {
        return expected(settings, coloring, settings.definition(), region);
    }

    /** @param colored with the parameters that the coloring believes were calculated */
    private static int[] expected(RenderSettings settings, Coloring coloring, FractalDefinition<?> colored, TileRegion region) {
        TileKernel kernel = settings.definition().createKernel(settings.quality().iterationLimit());
        TileData data = new TileData(kernel.channels(), region.width(), region.height());
        assertTrue(kernel.compute(region, data, Cancellation.NEVER));
        int[] samples = new int[region.width() * region.height()];
        coloring.createColoring(colored).color(data, samples);
        int perSide = settings.quality().supersampling();
        int width = region.width() / perSide;
        int height = region.height() / perSide;
        int[] pixels = new int[width * height];
        Downsampler.average(samples, width, height, perSide, pixels, 0, width);
        return pixels;
    }

    private static StorageException failure(Job job) {
        return assertInstanceOf(StorageException.class, job.completion().join().cause());
    }

    private Set<String> images() throws IOException {
        try (Stream<Path> files = Files.list(directory.resolve("images"))) {
            return files.map(file -> file.getFileName().toString()).collect(Collectors.toSet());
        }
    }
}

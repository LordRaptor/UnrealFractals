package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.app.JobStatus.Phase;
import lu.unreal.newtonfractals.app.RenderFolders.Choice;
import lu.unreal.newtonfractals.coloring.Coloring;
import lu.unreal.newtonfractals.storage.StorageException;
import lu.unreal.newtonfractals.storage.StorageException.Problem;
import lu.unreal.newtonfractals.storage.StoredRender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class ExportModelTest {

    @TempDir
    Path base;
    private final GatedFractal fractal = new GatedFractal();
    private final ManualUi ui = new ManualUi();
    private final ExecutorService worker = Executors.newCachedThreadPool(Thread.ofPlatform().daemon().factory());
    private final ExportModel exports = new ExportModel(new Background(worker, ui), List.of(fractal));
    private final List<JobStatus> history = new ArrayList<>();

    ExportModelTest() {
        exports.statusProperty().subscribe(status -> { history.add(status); });
    }

    /** Otherwise the folder could not be deleted. */
    @AfterEach
    void endEverything() throws Exception {
        CompletableFuture<Void> end = exports.shutDown();
        ui.runUntil("everything has ended", end::isDone);
        worker.shutdownNow();
    }

    private ExportModel.Request request(String name, Coloring coloring) {
        return new ExportModel.Request(new Choice(base, name, "auto", null), fractal.settings(), coloring);
    }

    private boolean start(String name) {
        return exports.start(request(name, fractal.coloring()));
    }

    private void await(Phase phase) throws Exception {
        ui.runUntil("the phase is " + phase, () -> exports.status().phase() == phase);
    }

    private void awaitTiles(int done) throws Exception {
        ui.runUntil(done + " tiles are finished", () -> exports.status().phase() == Phase.CALCULATING
                && exports.status().done() == done);
    }

    private static int tileFiles(Path render) throws Exception {
        try (Stream<Path> files = Files.list(render.resolve("tiles"))) {
            List<String> names = files.map(file -> file.getFileName().toString()).toList();
            assertTrue(names.stream().allMatch(name -> name.endsWith(".tile")), names.toString());
            return names.size();
        }
    }

    @Test
    void calculatesAndThenWritesTheImage() throws Exception {
        fractal.openForever();
        assertTrue(start("a"));
        await(Phase.FINISHED);
        Path image = base.resolve("a").resolve("images").resolve("first.png");
        assertEquals(image, exports.status().image());
        BufferedImage picture = ImageIO.read(image.toFile());
        assertEquals(1536, picture.getWidth());
        assertEquals(1024, picture.getHeight());
        assertEquals(0xFF336699, picture.getRGB(1535, 1023));
        List<Phase> phases = history.stream().map(JobStatus::phase).distinct().toList();
        assertEquals(List.of(Phase.NONE, Phase.PREPARING, Phase.CALCULATING, Phase.WRITING_IMAGE, Phase.FINISHED), phases);
        exports.dismiss();
        assertEquals(JobStatus.NONE, exports.status());
    }

    @Test
    void aPausedRenderContinuesWhereItWas() throws Exception {
        start("a");
        fractal.permits.release(2);
        awaitTiles(2);
        exports.pause();
        assertEquals(Phase.STOPPING, exports.status().phase());
        await(Phase.PAUSED);
        assertEquals(2, exports.status().done());
        assertEquals(6, exports.status().total());
        assertEquals(2, tileFiles(base.resolve("a")));
        exports.dismiss();

        exports.start(StoredRender.open(base.resolve("a"), List.of(fractal)), fractal.coloring());
        awaitTiles(2);
        assertTrue(history.stream().anyMatch(status -> status.phase() == Phase.CHECKING));
        assertEquals(Optional.empty(), exports.status().remaining(), "checking says nothing about the speed");
        fractal.permits.release(4); // exactly the missing ones
        await(Phase.FINISHED);
    }

    /** The progress of a tile is on its way to the JavaFX thread when the user pauses. */
    @Test
    void lateProgressDoesNotHideThatItIsStopping() throws Exception {
        start("a");
        fractal.permits.release(1);
        awaitTiles(1);
        fractal.permits.release(1);
        ui.waitForAction();
        exports.pause();
        await(Phase.PAUSED);
        List<Phase> phases = history.stream().map(JobStatus::phase).toList();
        assertEquals(List.of(Phase.STOPPING, Phase.PAUSED), phases.subList(phases.indexOf(Phase.STOPPING), phases.size()));
    }

    /** The name of the image was free when it was chosen, but is not any more when the image is written. */
    @Test
    void neverReplacesAnImageThatAppearsMeanwhile() throws Exception {
        fractal.openForever();
        ExportModel direct = new ExportModel(new Background(Runnable::run, ui), List.of(fractal));
        direct.start(request("a", fractal.coloring()));
        ui.runUntil("the name is chosen", () -> direct.status().phase() == Phase.WRITING_IMAGE);
        Path image = base.resolve("a").resolve("images").resolve("first.png");
        Files.createDirectories(image.getParent());
        Files.writeString(image, "mine");
        ui.runUntil("it has ended", () -> !direct.isBusy());
        assertEquals(Problem.IMAGE_EXISTS, assertInstanceOf(StorageException.class, direct.status().failure()).problem());
        assertEquals("mine", Files.readString(image));
    }

    /** Counting the tiles of a large render takes long. */
    @Test
    void lookingForTilesCanBeCancelled() throws Exception {
        StoredRender.create(base.resolve("a"), fractal.settings(), fractal.coloring());
        List<Runnable> waiting = new ArrayList<>();
        ExportModel slow = new ExportModel(new Background(waiting::add, Runnable::run), List.of(fractal));
        slow.start(request("a", fractal.coloring().withModel(fractal.colorModels().get(1))));
        slow.cancel();
        assertEquals(Phase.STOPPING, slow.status().phase());
        waiting.removeFirst().run();
        assertEquals(Phase.CANCELLED, slow.status().phase());
        assertEquals(fractal.coloring(), StoredRender.open(base.resolve("a"), List.of(fractal)).coloring(), "it gave up at once");
    }

    @Test
    void cancellingKeepsTheTilesAndCanBeTakenBack() throws Exception {
        start("a");
        fractal.permits.release(3);
        awaitTiles(3);
        exports.cancel();
        await(Phase.CANCELLED);
        assertEquals(3, exports.status().done());
        assertEquals(3, tileFiles(base.resolve("a")));
        exports.resume();
        fractal.permits.release(3);
        await(Phase.FINISHED);
    }

    @Test
    void cancellingAPausedRenderEndsIt() throws Exception {
        start("a");
        await(Phase.CALCULATING);
        exports.pause();
        await(Phase.PAUSED);
        exports.cancel();
        assertEquals(Phase.CANCELLED, exports.status().phase());
    }

    /** The folder is still being prepared, so there is no job that could be cancelled yet. */
    @Test
    void cancellingAtOnceCalculatesNothing() throws Exception {
        start("a");
        assertEquals(Phase.PREPARING, exports.status().phase());
        exports.cancel();
        await(Phase.CANCELLED);
        assertEquals(0, exports.status().done());
        assertFalse(history.stream().anyMatch(status -> status.phase() == Phase.CALCULATING));
    }

    @Test
    void thereIsOnlyOneAtATime() throws Exception {
        start("a");
        await(Phase.CALCULATING);
        assertFalse(start("b"));
        exports.dismiss();
        assertEquals(Phase.CALCULATING, exports.status().phase());
        exports.pause();
        await(Phase.PAUSED);
        assertTrue(start("b"), "the tiles of the paused one are safe");
        await(Phase.CALCULATING);
        assertEquals(base.resolve("b"), exports.status().folder());
    }

    @Test
    void theSameRenderAgainOnlyWritesAnImageInTheNewColors() throws Exception {
        fractal.permits.release(GatedFractal.TILES);
        start(null);
        await(Phase.FINISHED);
        Coloring second = fractal.coloring().withModel(fractal.colorModels().get(1));
        exports.start(request(null, second));
        await(Phase.FINISHED);
        assertEquals(base.resolve("auto").resolve("images").resolve("second.png"), exports.status().image());
        assertEquals(second, StoredRender.open(base.resolve("auto"), List.of(fractal)).coloring());
        assertEquals(1, history.stream().filter(status -> status.phase() == Phase.PREPARING).skip(1).count());
    }

    @Test
    void refusesAFolderWithOtherFiles() throws Exception {
        Files.createDirectories(base.resolve("photos"));
        Files.writeString(base.resolve("photos").resolve("me.txt"), "me");
        start("photos");
        await(Phase.FAILED);
        assertTrue(ExportText.describe(exports.status().failure()).contains("already contains other files"));
        assertNull(exports.status().folder());
        try (Stream<Path> files = Files.list(base.resolve("photos"))) {
            assertEquals(1, files.count());
        }
        Files.delete(base.resolve("photos").resolve("me.txt"));
        fractal.openForever();
        exports.resume();
        await(Phase.FINISHED);
    }

    @Test
    void aDamagedTileIsReportedAndRepaired() throws Exception {
        fractal.permits.release(GatedFractal.TILES);
        start("a");
        await(Phase.FINISHED);
        Path tile = base.resolve("a").resolve("tiles").resolve("1-1.tile");
        byte[] content = Files.readAllBytes(tile);
        content[content.length - 3]++;
        Files.write(tile, content);

        exports.start(StoredRender.open(base.resolve("a"), List.of(fractal)), fractal.coloring());
        await(Phase.FAILED);
        assertEquals(Problem.INCOMPLETE, assertInstanceOf(StorageException.class, exports.status().failure()).problem());
        assertEquals(5, exports.status().done());
        exports.resume();
        fractal.permits.release(1);
        await(Phase.FINISHED);
        assertEquals("first-2.png", exports.status().image().getFileName().toString());
    }

    @Test
    void shuttingDownWaitsForTheTiles() throws Exception {
        assertTrue(exports.shutDown().isDone(), "nothing is running");
        start("a");
        fractal.permits.release(1);
        awaitTiles(1);
        CompletableFuture<Void> end = exports.shutDown();
        assertFalse(end.isDone());
        ui.runUntil("it has ended", end::isDone);
        assertEquals(Phase.CANCELLED, exports.status().phase());
        assertEquals(1, tileFiles(base.resolve("a")));
        // Nothing holds the folder any more.
        exports.start(StoredRender.open(base.resolve("a"), List.of(fractal)), fractal.coloring());
        fractal.openForever();
        await(Phase.FINISHED);
    }
}

package lu.unreal.newtonfractals.storage;

import lu.unreal.newtonfractals.coloring.Coloring;
import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.engine.RenderOutcome;
import lu.unreal.newtonfractals.engine.RenderOutcome.Status;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileRegion;
import lu.unreal.newtonfractals.fractal.Fractal;
import lu.unreal.newtonfractals.fractal.FractalDefinition;
import lu.unreal.newtonfractals.job.Job;
import lu.unreal.newtonfractals.job.Progress;
import lu.unreal.newtonfractals.job.Progress.Step;
import lu.unreal.newtonfractals.storage.StorageException.Problem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class StoredRenderTest {

    private static final Consumer<Progress> IGNORE = progress -> { };
    private static final TestFractal FRACTAL = new TestFractal();
    /** 5x3 tiles, some of them smaller. */
    private static final RenderSettings SETTINGS = FRACTAL.settings(1100, 700, 2);

    @TempDir
    Path temporary;

    @Test
    void calculatesAndReadsBack() throws IOException {
        Path directory = temporary.resolve("new/render");
        StoredRender render = create(directory);
        assertEquals(15, render.tilesTotal());
        assertEquals(0, render.tilesDone());
        assertFalse(render.isComplete());

        List<Progress> reports = Collections.synchronizedList(new ArrayList<>());
        assertEquals(RenderOutcome.COMPLETED, await(render.calculate(reports::add)));
        assertTrue(render.isComplete());
        assertEquals(16, reports.size());
        for (int i = 0; i < reports.size(); i++) {
            assertEquals(i, reports.get(i).done(), "progress is in order");
            assertEquals(15, reports.get(i).total());
        }

        StoredRender opened = open(directory);
        assertTrue(opened.isComplete());
        assertEquals(SETTINGS, opened.settings());
        for (TileRegion region : SETTINGS.grid().tiles(512)) {
            TileData expected = new TileData(TestFractal.CHANNELS, region.width(), region.height());
            SETTINGS.definition().createKernel(50).compute(region, expected, Cancellation.NEVER);
            TileData stored = opened.readTile(opened.region(region.x() / 512, region.y() / 512), TestFractal.CHANNELS);
            assertArrayEquals(expected.ints(TestFractal.INT), stored.ints(TestFractal.INT));
            assertArrayEquals(expected.doubles(TestFractal.DOUBLE), stored.doubles(TestFractal.DOUBLE));
        }
        assertEquals(Set.of("render.json", "coloring.json", "tiles", "render.lock"), names(directory));
    }

    @Test
    void continuesAfterAPause() throws IOException {
        Path directory = temporary.resolve("paused");
        CountDownLatch someDone = new CountDownLatch(4);
        Job job = create(directory).calculate(progress -> someDone.countDown()); // at the start and after 3 tiles
        await(someDone);
        job.cancel();
        // On a fast machine the rest may be done already; then this checks a complete render instead.
        RenderOutcome outcome = await(job);
        assertTrue(outcome.cause() == null, () -> outcome.toString());

        StoredRender render = open(directory);
        int before = render.tilesDone();
        assertTrue(before >= 3);
        List<Progress> reports = new ArrayList<>();
        assertEquals(RenderOutcome.COMPLETED, await(render.calculate(reports::add)));
        List<Progress> checking = reports.stream().filter(progress -> progress.step() == Step.CHECKING).toList();
        assertEquals(checking, reports.subList(0, before + 1), "first");
        assertEquals(0, checking.getFirst().done());
        assertEquals(before, checking.getLast().done());
        assertEquals(before, checking.getLast().total());
        List<Progress> working = working(reports);
        assertEquals(before, working.getFirst().done());
        assertEquals(before, working.getFirst().doneBefore());
        assertTrue(working.getFirst().elapsed().compareTo(checking.getLast().elapsed()) < 0, "the time of checking does not count");
        assertEquals(15 - before, working.size() - 1, "finished tiles are not calculated again");
        assertSameTilesAsUninterrupted(directory, SETTINGS);
    }

    @Test
    void pausingLosesOnlyUnfinishedTiles() throws IOException {
        Path directory = temporary.resolve("paused");
        CountDownLatch blocked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger started = new AtomicInteger();
        TestFractal slow = new TestFractal(1, region -> {
            if (started.incrementAndGet() == 6) {
                blocked.countDown();
                await(release);
            }
        });
        Job job = StoredRender.create(directory, slow.settings(1100, 700, 2), slow.coloring()).calculate(IGNORE);
        await(blocked);
        job.cancel();
        assertFalse(job.completion().isDone(), "a tile is still running");
        release.countDown();
        assertEquals(RenderOutcome.CANCELLED, await(job));
        assertTrue(open(directory).tilesDone() < 15);
        assertEquals(RenderOutcome.COMPLETED, await(open(directory).calculate(IGNORE)));
        assertSameTilesAsUninterrupted(directory, SETTINGS);
    }

    /** Kills a real process after it has written some tiles, and while it is busy with others. */
    @Test
    void continuesAfterAKilledProcess() throws Exception {
        Path directory = temporary.resolve("killed");
        create(directory);
        Process child = ChildProcess.start(StuckRender.class, List.of("-Xmx256m"), directory);
        try (BufferedReader output = child.inputReader()) {
            assertEquals("stuck", output.readLine());
            StorageException locked = failure(open(directory).calculate(IGNORE));
            assertEquals(Problem.LOCKED, locked.problem());
        } finally {
            child.destroyForcibly().waitFor();
        }
        // What a process leaves if it dies while writing.
        Path tiles = directory.resolve("tiles");
        Files.write(tiles.resolve("4-2.tile.0123456789abcdef.tmp"), new byte[100]);
        Files.write(tiles.resolve("notes.txt"), new byte[1]);

        StoredRender render = open(directory);
        int before = render.tilesDone();
        assertTrue(before >= 3 && before < 15, "tiles: " + before);
        List<Progress> reports = new ArrayList<>();
        assertEquals(RenderOutcome.COMPLETED, await(render.calculate(reports::add)));
        assertEquals(15 - before, working(reports).size() - 1, "finished tiles are not calculated again");
        assertFalse(Files.exists(tiles.resolve("4-2.tile.0123456789abcdef.tmp")));
        Files.delete(tiles.resolve("notes.txt")); // fails if it was touched
        assertSameTilesAsUninterrupted(directory, SETTINGS);
    }

    /** Finishes at least three tiles and then never ends. */
    static final class StuckRender {

        public static void main(String[] args) {
            CountDownLatch written = new CountDownLatch(4);
            AtomicInteger started = new AtomicInteger();
            CountDownLatch never = new CountDownLatch(1);
            TestFractal fractal = new TestFractal(1, region -> {
                if (started.incrementAndGet() > 3) {
                    StoredRenderTest.await(written);
                    System.out.println("stuck");
                    StoredRenderTest.await(never);
                }
            });
            try {
                StoredRender.open(Path.of(args[0]), List.of(fractal)).calculate(progress -> written.countDown())
                        .completion().join();
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    @Test
    void replacesDamagedTiles() throws IOException {
        Path directory = temporary.resolve("damaged");
        assertEquals(RenderOutcome.COMPLETED, await(create(directory).calculate(IGNORE)));
        Path tiles = directory.resolve("tiles");
        Files.delete(tiles.resolve("0-0.tile"));
        Files.write(tiles.resolve("1-0.tile"), new byte[0]);
        byte[] content = Files.readAllBytes(tiles.resolve("2-0.tile"));
        content[content.length / 2] ^= 4;
        Files.write(tiles.resolve("2-0.tile"), content);
        content = Files.readAllBytes(tiles.resolve("3-0.tile"));
        Files.write(tiles.resolve("3-0.tile"), Arrays.copyOf(content, content.length / 2));
        Files.copy(tiles.resolve("1-1.tile"), tiles.resolve("2-1.tile"),
                StandardCopyOption.REPLACE_EXISTING);

        StoredRender render = open(directory);
        assertEquals(11, render.tilesDone(), "the changed bit cannot be seen without reading everything");
        List<Progress> reports = new ArrayList<>();
        assertEquals(RenderOutcome.COMPLETED, await(render.calculate(reports::add)));
        assertEquals(10, reports.getLast().doneBefore(), "five tiles were calculated");
        assertEquals(15, reports.getLast().done());
        assertSameTilesAsUninterrupted(directory, SETTINGS);
    }

    @Test
    void aDamagedTileNoLongerCounts() throws IOException {
        Path directory = temporary.resolve("damaged");
        assertEquals(RenderOutcome.COMPLETED, await(create(directory).calculate(IGNORE)));
        Path file = directory.resolve("tiles/1-1.tile");
        byte[] content = Files.readAllBytes(file);
        content[content.length - 1]++;
        Files.write(file, content);
        StoredRender render = open(directory);
        assertTrue(render.isComplete());
        for (int i = 0; i < 2; i++) {
            StorageException e = assertThrows(StorageException.class,
                    () -> render.readTile(render.region(1, 1), List.of(TestFractal.BYTE)));
            assertEquals(Problem.INCOMPLETE, e.problem());
            assertEquals(14, render.tilesDone());
        }
        assertEquals(RenderOutcome.COMPLETED, await(render.calculate(IGNORE)));
        assertTrue(render.isComplete());
        render.readTile(render.region(1, 1), List.of(TestFractal.BYTE));
    }

    /** The tile belongs to a render that differs only in the iteration limit. */
    @Test
    void neverUsesTilesOfAnotherRender() throws IOException {
        StoredRender one = StoredRender.create(temporary.resolve("one"), FRACTAL.settings(10, 10, 1), FRACTAL.coloring());
        RenderSettings settings = one.settings();
        StoredRender two = StoredRender.create(temporary.resolve("two"), new RenderSettings(settings.definition(),
                settings.viewport(), settings.quality().withIterationLimit(51), settings.size(), settings.dpi()),
                FRACTAL.coloring());
        await(one.calculate(IGNORE));
        Files.createDirectory(two.directory().resolve("tiles"));
        Files.copy(one.directory().resolve("tiles/0-0.tile"), two.directory().resolve("tiles/0-0.tile"));
        assertEquals(0, open(two.directory()).tilesDone());
        assertEquals(RenderOutcome.COMPLETED, await(two.calculate(IGNORE)));
        assertSameTilesAsUninterrupted(two.directory(), two.settings());
    }

    @Test
    void lookingForTilesCanBeCancelled() throws IOException {
        StoredRender render = create(temporary);
        await(render.calculate(IGNORE));
        AtomicInteger questions = new AtomicInteger();
        assertThrows(CancellationException.class,
                () -> StoredRender.open(temporary, List.of(FRACTAL), () -> questions.incrementAndGet() == 3));
        assertEquals(3, questions.get());
        Files.delete(temporary.resolve("tiles/0-0.tile"));
        assertThrows(CancellationException.class, () -> render.recount(() -> true));
        assertEquals(15, render.tilesDone(), "unchanged");
        render.recount(Cancellation.NEVER);
        assertEquals(14, render.tilesDone());
    }

    /** The settings are read just before the tiles are looked for, so the job is cancelled exactly in between. */
    @Test
    void lookingForTilesBeforeCalculatingCanBeCancelled() throws IOException {
        AtomicReference<Runnable> whenReading = new AtomicReference<>(() -> { });
        @SuppressWarnings("unchecked")
        Fractal<Integer> observed = (Fractal<Integer>) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{Fractal.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("readParameters")) {
                        whenReading.get().run();
                    }
                    return method.invoke(FRACTAL, arguments);
                });
        StoredRender render = StoredRender.create(temporary, new RenderSettings(new FractalDefinition<>(observed, 7),
                SETTINGS.viewport(), SETTINGS.quality(), SETTINGS.size(), SETTINGS.dpi()), FRACTAL.coloring());
        await(render.calculate(IGNORE));
        CompletableFuture<Job> job = new CompletableFuture<>();
        whenReading.set(() -> job.join().cancel());
        List<Progress> reports = Collections.synchronizedList(new ArrayList<>());
        job.complete(render.calculate(reports::add));
        assertEquals(RenderOutcome.CANCELLED, await(job.join()));
        assertEquals(List.of(), reports, "it gave up before checking the tiles");
    }

    @Test
    void theCountStaysRightWhenOthersWorkOnTheRender() throws IOException {
        StoredRender render = create(temporary);
        for (int i = 0; i < 2; i++) {
            assertEquals(Problem.INCOMPLETE,
                    problem(() -> render.readTile(render.region(0, 0), List.of(TestFractal.BYTE))));
        }
        assertEquals(0, render.tilesDone(), "a tile that never counted");
        await(render.calculate(IGNORE));
        Path file = temporary.resolve("tiles/1-1.tile");
        byte[] content = Files.readAllBytes(file);
        content[content.length - 1]++;
        Files.write(file, content);
        assertEquals(Problem.INCOMPLETE, problem(() -> render.readTile(render.region(1, 1), List.of(TestFractal.BYTE))));
        assertEquals(14, render.tilesDone());
        await(open(temporary).calculate(IGNORE));
        render.recount(Cancellation.NEVER);
        assertTrue(render.isComplete(), "another instance has repaired it");
    }

    @Test
    void noticesThatTheSettingsWereReplaced() throws IOException {
        StoredRender render = create(temporary.resolve("one"));
        StoredRender other = StoredRender.create(temporary.resolve("other"), FRACTAL.settings(1100, 701, 2), FRACTAL.coloring());
        Files.copy(other.directory().resolve("render.json"), render.directory().resolve("render.json"),
                StandardCopyOption.REPLACE_EXISTING);
        assertEquals(Problem.SETTINGS_CHANGED, failure(render.calculate(IGNORE)).problem());
        assertFalse(Files.exists(render.directory().resolve("tiles")));
    }

    @Test
    void saysThatADirectoryIsWriteProtected() throws IOException {
        StoredRender render = create(temporary);
        assertTrue(render.isWritable());
        File lock = temporary.resolve("render.lock").toFile();
        assertTrue(lock.setWritable(false));
        try {
            assertFalse(render.isWritable());
            assertEquals(Problem.READ_ONLY, failure(render.calculate(IGNORE)).problem());
        } finally {
            assertTrue(lock.setWritable(true)); // or it could not be deleted
        }
        assertEquals(RenderOutcome.COMPLETED, await(render.calculate(IGNORE)));
    }

    @Test
    void neverReplacesAnExistingRender() throws IOException {
        Path directory = temporary.resolve("render");
        create(directory);
        Map<String, ByteBuffer> before = contents(directory);
        assertEquals(Problem.SAME_RENDER_EXISTS, problem(() -> create(directory)));
        assertEquals(Problem.OTHER_RENDER_EXISTS, problem(
                () -> StoredRender.create(directory, FRACTAL.settings(1100, 701, 2), FRACTAL.coloring())));
        assertEquals(before, contents(directory));
        Files.writeString(directory.resolve("render.json"), "damaged");
        assertEquals(Problem.OTHER_RENDER_EXISTS, problem(() -> create(directory)));
        assertEquals(Problem.UNREADABLE, problem(() -> open(directory)));
        assertEquals("damaged", Files.readString(directory.resolve("render.json")));
    }

    @Test
    void leavesOtherFilesAlone() throws IOException {
        Files.writeString(temporary.resolve("letter.txt"), "Dear");
        create(temporary);
        assertEquals("Dear", Files.readString(temporary.resolve("letter.txt")));

        Path holiday = Files.createDirectories(temporary.resolve("holiday"));
        Files.createDirectory(holiday.resolve("images"));
        assertEquals(Problem.NAME_TAKEN, problem(() -> create(holiday)));
        assertEquals(Set.of("images"), names(holiday));
        assertEquals(Problem.NAME_TAKEN, problem(() -> create(temporary.resolve("letter.txt"))));
    }

    @Test
    void saysWhyADirectoryCannotBeOpened() throws IOException {
        assertEquals(Problem.NOT_A_RENDER, problem(() -> open(temporary)));
        assertEquals(Problem.NOT_A_RENDER, problem(() -> open(temporary.resolve("missing"))));
        create(temporary);
        assertEquals(Problem.OTHER_KERNEL_VERSION, problem(
                () -> StoredRender.open(temporary, List.of(new TestFractal(2, region -> { })))));
        assertEquals(Problem.UNREADABLE, problem(() -> StoredRender.open(temporary, List.of())));
    }

    @Test
    void remembersTheColoring() throws IOException {
        StoredRender render = create(temporary);
        assertEquals(FRACTAL.coloring(), render.coloring());
        Coloring stripes = FRACTAL.coloring().withModel(TestFractal.STRIPES);
        render.saveColoring(stripes);
        assertEquals(stripes, open(temporary).coloring());
        Files.writeString(temporary.resolve("coloring.json"), "{");
        assertEquals(Problem.UNREADABLE, problem(() -> open(temporary).coloring()));
        Files.delete(temporary.resolve("coloring.json"));
        assertEquals(FRACTAL.coloring(), open(temporary).coloring());
    }

    @Test
    void onlyOneJobAtATime() throws IOException {
        StoredRender render = create(temporary);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Job first = render.startJob("first", job -> {
            started.countDown();
            release.await();
        });
        await(started);
        assertEquals(Problem.LOCKED, failure(open(temporary).calculate(IGNORE)).problem());
        release.countDown();
        assertEquals(RenderOutcome.COMPLETED, await(first));
        assertEquals(RenderOutcome.COMPLETED, await(render.calculate(IGNORE)));
    }

    @Test
    void aFailingKernelKeepsWhatIsFinished() throws IOException {
        IllegalStateException failure = new IllegalStateException();
        CountDownLatch written = new CountDownLatch(4);
        TestFractal broken = new TestFractal(1, region -> {
            if (region.x() == 0 && region.y() == 0) { // a corner is among the last ones
                await(written);
                throw failure;
            }
        });
        StoredRender render = StoredRender.create(temporary, broken.settings(1100, 700, 2), broken.coloring());
        RenderOutcome outcome = await(render.calculate(progress -> written.countDown()));
        assertSame(failure, outcome.cause());
        assertTrue(render.tilesDone() >= 3);
        assertEquals(render.tilesDone(), open(temporary).tilesDone());
    }

    @Test
    void aDeletedDirectoryIsAClearFailure() throws IOException {
        Path directory = temporary.resolve("deleted");
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch deleted = new CountDownLatch(1);
        TestFractal fractal = new TestFractal(1, region -> {
            started.countDown();
            await(deleted);
        });
        StoredRender render = StoredRender.create(directory, fractal.settings(1100, 700, 2), fractal.coloring());
        Job job = render.calculate(IGNORE);
        await(started);
        Files.delete(directory.resolve("tiles")); // the directory above contains the locked file
        deleted.countDown();
        assertEquals(Problem.ACCESS_FAILED, failure(job).problem());

        deleteAll(directory);
        assertEquals(Problem.NOT_A_RENDER, failure(render.calculate(IGNORE)).problem());
        assertFalse(Files.exists(directory));
    }

    @Test
    void estimatesTheSpaceItNeeds() throws IOException {
        StoredRender render = create(temporary);
        await(render.calculate(IGNORE));
        long size = 0;
        for (ByteBuffer content : contents(temporary.resolve("tiles")).values()) {
            size += content.remaining();
        }
        DiskEstimate estimate = DiskEstimate.of(SETTINGS, temporary.resolve("not/there/yet"));
        assertTrue(size < estimate.maxTileBytes());
        assertTrue(estimate.maxTileBytes() < 2200 * 1400 * 19 * 1.1);
        assertTrue(estimate.freeBytes() > 0);
        assertTrue(estimate.surelyFits());
    }

    private static List<Progress> working(List<Progress> reports) {
        return reports.stream().filter(progress -> progress.step() == Step.WORKING).toList();
    }

    private static StoredRender create(Path directory) throws StorageException {
        return StoredRender.create(directory, SETTINGS, FRACTAL.coloring());
    }

    private static StoredRender open(Path directory) throws StorageException {
        return StoredRender.open(directory, List.of(FRACTAL));
    }

    /** Compares every byte with a render that was calculated at once. */
    private void assertSameTilesAsUninterrupted(Path directory, RenderSettings settings) throws IOException {
        StoredRender uninterrupted = StoredRender.create(temporary.resolve("uninterrupted"), settings, FRACTAL.coloring());
        assertEquals(RenderOutcome.COMPLETED, await(uninterrupted.calculate(IGNORE)));
        assertEquals(contents(uninterrupted.directory().resolve("tiles")), contents(directory.resolve("tiles")));
    }

    private static Map<String, ByteBuffer> contents(Path directory) throws IOException {
        Map<String, ByteBuffer> contents = new TreeMap<>();
        try (Stream<Path> files = Files.list(directory)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                contents.put(file.getFileName().toString(), ByteBuffer.wrap(Files.readAllBytes(file)));
            }
        }
        return contents;
    }

    private static Set<String> names(Path directory) throws IOException {
        try (Stream<Path> files = Files.list(directory)) {
            return Set.copyOf(files.map(file -> file.getFileName().toString()).toList());
        }
    }

    private static void deleteAll(Path directory) throws IOException {
        Files.walkFileTree(directory, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path visited, IOException e) throws IOException {
                Files.delete(visited);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static Problem problem(Executable action) {
        return assertThrows(StorageException.class, action).problem();
    }

    private static StorageException failure(Job job) {
        RenderOutcome outcome = await(job);
        assertEquals(Status.FAILED, outcome.status());
        return assertInstanceOf(StorageException.class, outcome.cause());
    }

    private static RenderOutcome await(Job job) {
        return job.completion().join();
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
    }
}

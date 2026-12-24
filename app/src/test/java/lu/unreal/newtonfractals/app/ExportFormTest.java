package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.app.ExportForm.Action;
import lu.unreal.newtonfractals.app.JobStatus.Phase;
import lu.unreal.newtonfractals.app.PrintSize.Unit;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.export.ImageExport;
import lu.unreal.newtonfractals.fractal.newton.NewtonFractal;
import lu.unreal.newtonfractals.scene.ImageSize;
import lu.unreal.newtonfractals.scene.Quality;
import lu.unreal.newtonfractals.storage.DiskEstimate;
import lu.unreal.newtonfractals.storage.StoredRender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The disk is accessed at once here, so every answer is there when a method returns. */
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class ExportFormTest {

    private static final String TODAY = "2026-12-23";

    @TempDir
    Path base;
    private final ExplorerModel model = new ExplorerModel();
    private final NewtonModel newton = new NewtonModel(model);
    private final ManualUi ui = new ManualUi();
    private final ExportModel exports =
            new ExportModel(new Background(Runnable::run, ui), List.of(NewtonFractal.INSTANCE));
    private UserSettings settings;
    private String sceneName = "";
    private ExportForm form;

    @BeforeEach
    void open() {
        settings = UserSettings.temporary(base);
        model.setOutputSize(new ImageSize(30, 20));
        model.setCanvas(600, 400, 1);
        form = new ExportForm(model, exports, settings, new Background(Runnable::run, Runnable::run), () -> sceneName,
                () -> LocalDate.parse(TODAY));
        form.open();
    }

    @AfterEach
    void endEverything() throws Exception {
        CompletableFuture<Void> end = exports.shutDown();
        ui.runUntil("everything has ended", end::isDone);
    }

    private void render() throws Exception {
        assertTrue(form.start());
        ui.runUntil("the image is finished", () -> !exports.isBusy());
        assertEquals(Phase.FINISHED, exports.status().phase());
    }

    @Test
    void aPrintSizeSetsThePixelsAndKeepsWhatWasTyped() {
        form.setUnit(Unit.CENTIMETERS);
        assertTrue(form.setWidth(60));
        assertTrue(form.setHeight(40));
        assertEquals(new ImageSize(7087, 4724), model.state().outputSize());
        assertEquals(60, form.width());
        assertTrue(form.setDpi(150));
        assertEquals(new ImageSize(3543, 2362), model.state().outputSize());
        assertEquals(60, form.width());
        assertTrue(form.setDpi(300));
        assertEquals(new ImageSize(7087, 4724), model.state().outputSize(), "changing the DPI does not add up errors");
        assertTrue(form.summary().sizeNote().startsWith("7087 × 4724 pixels"));

        form.setUnit(Unit.INCHES);
        assertEquals(23.62, form.width());
        assertTrue(form.setWidth(10));
        assertEquals(new ImageSize(3000, 4724), model.state().outputSize());
        form.setUnit(Unit.PIXELS);
        assertEquals(3000, form.width());
        assertTrue(form.summary().sizeNote().startsWith("25.4 × 40.0 cm at 300 DPI"), form.summary().sizeNote());
    }

    @Test
    void theSizeInPixelsCanBeChangedElsewhere() {
        form.setUnit(Unit.CENTIMETERS);
        form.setWidth(60);
        model.setOutputSize(new ImageSize(300, 600));
        assertEquals(2.54, form.width());
        assertEquals(5.08, form.height());
    }

    @Test
    void impossibleSizesAreRefused() {
        ImageSize before = model.state().outputSize();
        for (double value : new double[]{0, -5, 1.5, 100_001, 1e300}) {
            assertFalse(form.setWidth(value));
            assertFalse(form.setHeight(value));
        }
        form.setUnit(Unit.CENTIMETERS);
        for (double value : new double[]{0, -5, 1e6, 1e300}) {
            assertFalse(form.setWidth(value));
            assertFalse(form.setHeight(value));
        }
        assertFalse(form.setDpi(0));
        assertFalse(form.setDpi(10_001));
        assertEquals(before, model.state().outputSize());
        assertEquals(300, form.dpi());
    }

    @Test
    void saysWhatTheImageContainsAndCanUseTheShapeOfTheView() {
        assertTrue(form.summary().content().contains("the same part"));
        assertFalse(form.differsFromView());
        model.setOutputSize(new ImageSize(900, 300));
        assertTrue(form.summary().content().startsWith("The image is 100% wider"));
        assertEquals(3, model.geometry().aspectRatio().value(), "the preview shows the frame");
        form.useShapeOfView();
        assertEquals(new ImageSize(900, 600), model.state().outputSize());
        assertTrue(form.summary().content().contains("the same part"));
        form.close();
        assertFalse(model.geometry().aspectRatio().isFixed());
    }

    @Test
    void suggestsAFreeFolder() throws Exception {
        assertEquals(base.resolve("newton-" + TODAY), form.summary().folder());
        assertEquals(Action.START, form.summary().action());
        assertFalse(Files.exists(form.summary().folder()), "nothing is created yet");
        Files.createDirectory(base.resolve("newton-" + TODAY));
        Files.writeString(base.resolve("newton-" + TODAY + "-2"), "");
        form.open();
        assertEquals("newton-" + TODAY + "-3", form.folderName());
        sceneName = "My find.json";
        form.open();
        assertEquals("My find-" + TODAY, form.folderName());
    }

    @Test
    void aTypedNameIsKeptUntilItIsDeleted() throws Exception {
        form.setFolderName("mine");
        model.setOutputSize(new ImageSize(40, 20));
        assertEquals(base.resolve("mine"), form.summary().folder());
        for (String wrong : new String[]{"a/b", "a:b", "..", "nul", " a", "a."}) {
            form.setFolderName(wrong);
            assertNull(form.summary().action(), wrong);
            assertFalse(form.start());
        }
        Files.createDirectory(base.resolve("full"));
        Files.writeString(base.resolve("full").resolve("notes.txt"), "");
        form.setFolderName("full");
        assertNull(form.summary().action());
        assertTrue(form.summary().refusal().contains("already contains other files"));
        form.setFolderName("");
        assertEquals("newton-" + TODAY, form.folderName());
        assertEquals("", form.summary().refusal());
    }

    @Test
    void findsTheSameRenderAgainButNeverChangesAnotherOne() throws Exception {
        render();
        Path first = base.resolve("newton-" + TODAY);
        form.open();
        assertEquals(first, form.summary().folder());
        assertEquals(Action.WRITE_IMAGE, form.summary().action());

        Files.delete(first.resolve("tiles").resolve("0-0.tile"));
        form.open();
        assertEquals(Action.CONTINUE, form.summary().action());
        assertTrue(form.summary().folderNote().contains("0 of 1 tile finished"), form.summary().folderNote());

        newton.moveRoot(1, 1.1, 0);
        assertEquals("newton-" + TODAY + "-2", form.folderName());
        assertEquals(Action.START, form.summary().action());
        form.setFolderName("newton-" + TODAY);
        assertNull(form.summary().action());
        assertTrue(form.summary().refusal().contains("another render"));
    }

    @Test
    void prefersTheFolderOfALoadedRender() throws Exception {
        settings.setRenderFolder(base.resolve("elsewhere"));
        render();
        settings.setRenderFolder(base);
        form.prefer(base.resolve("elsewhere").resolve("newton-" + TODAY));
        form.open();
        assertEquals(base.resolve("elsewhere"), form.baseFolder());
        assertEquals(Action.WRITE_IMAGE, form.summary().action());
        model.setFinalQuality(new Quality(77, 1));
        assertEquals(base, form.baseFolder());
        assertEquals(Action.START, form.summary().action());
    }

    @Test
    void refusesWhatCannotBeCalculated() {
        model.setViewport(new Viewport(0.5, 0, 1e-12));
        assertEquals(Action.START, form.summary().action());
        model.setOutputSize(new ImageSize(60_000, 60_000));
        assertNull(form.summary().action());
        assertTrue(form.summary().refusal().contains("zoomed in too far"), form.summary().refusal());
        model.load(SceneState.startingWith(NewtonContent.of(List.of())));
        assertTrue(form.summary().refusal().contains("no roots"));
        assertFalse(form.start());
    }

    @Test
    void warnsIfTheDiskIsTooSmall() {
        assertFalse(form.summary().spaceIsShort());
        assertTrue(form.summary().space().startsWith("Needs about"));
        model.setFinalQuality(new Quality(500, 4));
        model.setOutputSize(new ImageSize(100_000, 100_000)); // 2.4 TB
        assertTrue(form.summary().spaceIsShort(), form.summary().space());
    }

    @Test
    void continuingNeedsLessSpace() throws Exception {
        model.setFinalQuality(new Quality(50, 1));
        model.setOutputSize(new ImageSize(1536, 1024)); // 6 tiles
        String all = form.summary().space();
        render();
        Path folder = form.summary().folder();
        long image = ImageExport.maxImageBytes(model.state().outputSize());
        long tiles = DiskEstimate.of(model.state().renderSettings(OptionalInt.empty()), folder).maxTileBytes();
        assertTrue(all.contains("at most " + ExportText.bytes(tiles + image)), all);
        Files.delete(folder.resolve("tiles").resolve("0-0.tile"));
        Files.delete(folder.resolve("tiles").resolve("1-1.tile"));
        form.open();
        assertEquals(Action.CONTINUE, form.summary().action());
        String missing = form.summary().space();
        assertTrue(missing.contains("at most " + ExportText.bytes(tiles / 3 + image)), missing);
    }

    @Test
    void refusesToContinueInAWriteProtectedFolder() throws Exception {
        render();
        File lock = form.summary().folder().resolve("render.lock").toFile();
        assertTrue(lock.setWritable(false));
        try {
            form.open();
            assertNull(form.summary().action());
            assertTrue(form.summary().refusal().contains("write-protected"), form.summary().refusal());
        } finally {
            assertTrue(lock.setWritable(true)); // or it could not be deleted
        }
    }

    /** What is known about a small image says nothing about a huge one. */
    @Test
    void offersNothingUntilTheAnswerFits() {
        Deque<Runnable> waiting = new ArrayDeque<>();
        ExportForm slow = new ExportForm(model, exports, settings, new Background(waiting::add, Runnable::run), () -> "",
                () -> LocalDate.parse(TODAY));
        slow.open();
        assertTrue(slow.summary().checking());
        assertFalse(slow.start());
        waiting.remove().run();
        assertFalse(slow.summary().checking());
        assertEquals(Action.START, slow.summary().action());
        String before = slow.summary().space();

        model.setFinalQuality(new Quality(500, 4));
        model.setOutputSize(new ImageSize(100_000, 100_000));
        assertTrue(slow.summary().checking());
        assertNull(slow.summary().action());
        assertFalse(slow.start());
        assertFalse(exports.isBusy());
        assertEquals(before, slow.summary().space(), "stays for the moment, so that nothing flickers");
        while (!waiting.isEmpty()) {
            waiting.remove().run(); // the first answer is already outdated again
        }
        assertFalse(slow.summary().checking());
        assertEquals(Action.START, slow.summary().action());
        assertTrue(slow.summary().spaceIsShort());

        model.setOutputSize(new ImageSize(30, 20));
        model.load(SceneState.startingWith(NewtonContent.of(List.of())));
        assertFalse(slow.summary().checking(), "there is no question any more");
    }

    @Test
    void theRenderIsASnapshotAndTheChoicesAreRemembered() throws Exception {
        form.setUnit(Unit.CENTIMETERS);
        assertTrue(form.start());
        newton.moveRoot(1, 5, 5);
        model.setOutputSize(new ImageSize(99, 99));
        assertNull(form.summary().action(), "one at a time");
        assertTrue(form.summary().refusal().contains("Another render is running"));
        ui.runUntil("the image is finished", () -> !exports.isBusy());
        StoredRender render = StoredRender.open(base.resolve("newton-" + TODAY), List.of(NewtonFractal.INSTANCE));
        assertEquals(new ImageSize(30, 20), render.settings().size());
        assertEquals(300, render.settings().dpi().orElseThrow());
        assertEquals(new ImageSize(30, 20), settings.outputSize());
        assertEquals(Action.START, form.summary().action());
    }
}

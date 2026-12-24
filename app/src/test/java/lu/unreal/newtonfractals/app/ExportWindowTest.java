package lu.unreal.newtonfractals.app;

import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.paint.Color;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import lu.unreal.newtonfractals.app.JobStatus.Phase;
import lu.unreal.newtonfractals.app.StoredRenders.Entry;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.newton.NewtonFractal;
import lu.unreal.newtonfractals.scene.ImageSize;
import lu.unreal.newtonfractals.storage.StoredRender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** From the export dialog to the finished image and back, with the real dialogs of the app. */
class ExportWindowTest extends WindowTest {

    private static final String EXPORT = "export-dialog";
    private static final String OPEN_RENDER = "open-render-dialog";

    private final GatedFractal gated = new GatedFractal();

    @BeforeEach
    void chooseASmallSize() throws Exception {
        Fx.run(() -> model.setOutputSize(new ImageSize(90, 60)));
    }

    /** Files that are still in use could not be deleted. */
    @AfterEach
    void endTheRender() throws Exception {
        Fx.run(() -> view.exports().shutDown());
        Fx.waitFor("the render has stopped", () -> !view.exports().isBusy());
    }

    private static Optional<DialogPane> dialog(String id) {
        return Window.getWindows().stream().map(window -> window.getScene().getRoot())
                .filter(root -> id.equals(root.getId())).map(DialogPane.class::cast).findFirst();
    }

    private static <T extends Node> T find(String dialog, String id, Class<T> type) {
        return type.cast(dialog(dialog).orElseThrow().lookup("#" + id));
    }

    private static Button button(String dialog, String id) {
        return find(dialog, id, Button.class);
    }

    private void fire(String button) {
        find("#" + button, Button.class).fire();
    }

    private Phase phase() {
        return view.exports().status().phase();
    }

    private void waitFor(Phase phase) throws Exception {
        Fx.waitFor("the phase is " + phase, () -> phase() == phase);
    }

    private void openExportDialog() throws Exception {
        Fx.run(() -> press(pane, KeyCode.E, true, false));
        waitForAnswer();
    }

    private static void waitForAnswer() throws Exception {
        Fx.waitFor("the folder was checked", () -> !button(EXPORT, "export-start").isDisabled());
    }

    private void export() throws Exception {
        openExportDialog();
        Fx.run(() -> button(EXPORT, "export-start").fire());
        waitFor(Phase.FINISHED);
    }

    private void openRenders(int expected) throws Exception {
        Fx.run(() -> press(pane, KeyCode.O, true, true));
        Fx.waitFor("the renders are listed", () -> list().getItems().size() == expected
                && list().getSelectionModel().getSelectedItem() != null);
    }

    @SuppressWarnings("unchecked")
    private static ListView<Entry> list() {
        return find(OPEN_RENDER, "render-list", ListView.class);
    }

    private void startGated() throws Exception {
        Fx.run(() -> assertTrue(view.exports().start(new ExportModel.Request(
                new RenderFolders.Choice(renderFolder, "gated", "", null), gated.settings(), gated.coloring()))));
    }

    @Test
    void exportsWhatTheFrameShows() throws Exception {
        assertFalse(Fx.call(() -> find("#job-panel", Node.class).isVisible()));
        openExportDialog();
        Fx.run(() -> {
            assertTrue(model.geometry().aspectRatio().isFixed(), "the frame of the image");
            find(EXPORT, "export-width", TextField.class).setText("120");
            assertEquals("120", text("#output-width"), "the sidebar has the same size");
            assertEquals(2, model.geometry().aspectRatio().value());
        });
        waitForAnswer();
        Fx.run(() -> button(EXPORT, "export-start").fire());
        assertTrue(Fx.call(() -> dialog(EXPORT)).isEmpty());
        assertFalse(Fx.call(() -> model.geometry().aspectRatio().isFixed()));
        waitFor(Phase.FINISHED);
        Fx.run(() -> {
            assertTrue(find("#job-panel", Node.class).isVisible());
            assertEquals("Image finished", text("#job-title"));
            assertEquals("by-root.png", text("#job-text"));
            fire("job-open-image");
            fire("job-show-in-folder");
            fire("job-dismiss");
            assertFalse(find("#job-panel", Node.class).isVisible());
        });
        Path image = Path.of(files.calls.getFirst().substring("open ".length()));
        assertEquals(List.of("open " + image, "select " + image), files.calls);
        assertTrue(image.startsWith(renderFolder));
        assertEquals(120, ImageIO.read(image.toFile()).getWidth());
    }

    /** What somebody does who sees the app for the first time, only with the mouse and keyboard. */
    @Test
    void aFirstVisit() throws Exception {
        Fx.run(() -> {
            assertTrue(text("#roots-hint").contains("double-click"));
            doubleClick(200, 150);
            assertEquals(4, model.roots().entries().size());
            drag(pane, 200, 150, 230, 180, 260, 160);
            assertEquals(model.geometry().re(260), model.roots().positions().getLast().re(), 0.001);
            scroll(400, 300, 0, 40);
            assertTrue(model.viewport().height() < 4);
            ColorPicker color = find("#root-4-color", ColorPicker.class);
            color.setValue(Color.web("#123456"));
            color.fireEvent(new ActionEvent());
            assertEquals(0x123456, model.roots().colors().getLast());
        });
        waitForFinalPicture();
        SceneState made = model.state();
        export();
        Fx.run(() -> {
            press(pane, KeyCode.DELETE); // the new root is still selected
            assertEquals(3, model.roots().entries().size());
            press(pane, KeyCode.Z, true, false);
            assertEquals(made.formula(), model.state().formula());
        });
        dialogs.answer = Dialogs.UnsavedChanges.DISCARD;
        Fx.run(() -> press(pane, KeyCode.N, true, false));
        assertEquals(3, model.roots().entries().size());
        openRenders(1);
        Fx.run(() -> button(OPEN_RENDER, "render-load-scene").fire());
        assertEquals(made.formula(), model.state().formula());
        assertEquals(made.coloringWithRoots(), model.state().coloringWithRoots());
        assertEquals(made.design().viewport(), model.viewport());
    }

    @Test
    void theDialogConvertsPrintSizes() throws Exception {
        openExportDialog();
        Fx.run(() -> {
            assertFalse(find(EXPORT, "export-dpi", Node.class).isVisible());
            @SuppressWarnings("unchecked")
            ComboBox<PrintSize.Unit> unit = find(EXPORT, "export-unit", ComboBox.class);
            unit.setValue(PrintSize.Unit.CENTIMETERS);
            assertTrue(find(EXPORT, "export-dpi", Node.class).isVisible());
            find(EXPORT, "export-width", TextField.class).setText("2,54");
            find(EXPORT, "export-height", TextField.class).setText("1.27");
            assertEquals(new ImageSize(300, 150), model.state().outputSize());
            find(EXPORT, "export-dpi", TextField.class).setText("100");
            assertEquals(new ImageSize(100, 50), model.state().outputSize());
            assertTrue(find(EXPORT, "export-size-note", Labeled.class).getText().startsWith("100 × 50 pixels"));
            button(EXPORT, "export-use-shape").fire();
            assertEquals(Math.round(100 / model.viewRatio()), model.state().outputSize().height());
            find(EXPORT, "export-height", TextField.class).setText("-3");
            assertTrue(has(find(EXPORT, "export-height", Node.class), "invalid"));
        });
    }

    @Test
    void theDialogRefusesAFolderWithOtherFiles() throws Exception {
        Files.createDirectory(renderFolder.resolve("photos"));
        Files.writeString(renderFolder.resolve("photos").resolve("me.txt"), "");
        openExportDialog();
        Fx.run(() -> find(EXPORT, "export-folder-name", TextField.class).setText("photos"));
        Fx.waitFor("it is refused", () -> button(EXPORT, "export-start").isDisabled()
                && find(EXPORT, "export-refusal", Labeled.class).getText().contains("other files"));
        dialogs.file = renderFolder.resolve("elsewhere");
        Fx.run(() -> button(EXPORT, "export-choose-folder").fire());
        waitForAnswer();
        assertEquals(renderFolder.resolve("elsewhere"), settings.renderFolder());
    }

    @Test
    void theJobPanelPausesContinuesAndCancels() throws Exception {
        startGated();
        waitFor(Phase.CALCULATING);
        gated.permits.release(2);
        Fx.waitFor("two tiles are finished", () -> text("#job-text").startsWith("2 of 6 tiles"));
        Fx.run(() -> {
            assertEquals("gated", text("#job-folder"));
            assertFalse(find("#job-resume", Node.class).isVisible());
            fire("job-pause");
        });
        waitFor(Phase.PAUSED);
        Fx.run(() -> {
            assertEquals("2 of 6 tiles finished", text("#job-text"));
            fire("job-resume");
        });
        waitFor(Phase.CALCULATING);
        Fx.run(() -> fire("job-cancel"));
        waitFor(Phase.CANCELLED);
        assertTrue(Fx.call(() -> text("#job-text")).startsWith("2 of 6 tiles finished. They are kept"));
        Fx.run(() -> fire("job-show-in-folder"));
        assertEquals(List.of("open " + renderFolder.resolve("gated")), files.calls);
        gated.openForever();
        Fx.run(() -> fire("job-resume"));
        waitFor(Phase.FINISHED);
    }

    @Test
    void explainsThatThereIsOnlyOneRenderAtATime() throws Exception {
        startGated();
        Fx.run(() -> fire("export-image"));
        Fx.waitFor("it is explained", () -> find(EXPORT, "export-refusal", Labeled.class).getText()
                .startsWith("Another render is running"));
        assertTrue(Fx.call(() -> button(EXPORT, "export-start").isDisabled()));
        gated.openForever();
        waitForAnswer();
    }

    @Test
    void anExistingRenderIsExportedInOtherColors() throws Exception {
        export();
        openRenders(1);
        Fx.run(() -> {
            assertTrue(find(OPEN_RENDER, "render-details", Labeled.class).getText().contains("Images: by-root.png"));
            find(OPEN_RENDER, "render-colors", ComboBox.class).getSelectionModel().selectLast();
            assertEquals("Write image", button(OPEN_RENDER, "render-start").getText());
            button(OPEN_RENDER, "render-start").fire();
            assertTrue(dialog(OPEN_RENDER).isEmpty());
        });
        waitFor(Phase.FINISHED);
        assertEquals("grayscale.png", Fx.call(() -> text("#job-text")));
    }

    @Test
    void aLoadedSceneContinuesItsRenderUntilItIsChanged() throws Exception {
        Fx.run(() -> {
            model.moveRoot(1, 1.5, 0.25);
            model.setViewport(new Viewport(0.5, 0.25, 2));
        });
        StoredRender.create(renderFolder.resolve("mine"), model.state().renderSettings(OptionalInt.empty()),
                model.state().coloringWithRoots());
        SceneState rendered = model.state();
        Fx.run(() -> model.moveRoot(2, 3, 3));

        openRenders(1);
        Fx.run(() -> button(OPEN_RENDER, "render-load-scene").fire());
        assertEquals(List.of("unsaved Untitled"), dialogs.calls);
        assertEquals(3, model.roots().positions().get(1).re(), "the answer was to stay");
        dialogs.answer = Dialogs.UnsavedChanges.DISCARD;
        openRenders(1);
        Fx.run(() -> button(OPEN_RENDER, "render-load-scene").fire());
        assertEquals(rendered.formula(), model.state().formula());
        assertEquals(rendered.design().viewport(), model.viewport());
        assertEquals(new ImageSize(90, 60), model.state().outputSize());
        assertEquals(1.5, model.geometry().aspectRatio().value(), "the frame of its image");

        openExportDialog();
        Fx.run(() -> {
            assertEquals("mine", find(EXPORT, "export-folder-name", TextField.class).getText());
            assertEquals("Continue rendering", button(EXPORT, "export-start").getText());
            model.moveRoot(1, 1.6, 0.25);
        });
        Fx.waitFor("a new folder is suggested",
                () -> button(EXPORT, "export-start").getText().equals("Start rendering"));
        assertNotEquals("mine", Fx.call(() -> find(EXPORT, "export-folder-name", TextField.class).getText()));
    }

    @Test
    void closingTheWindowStopsTheRenderAndKeepsItsTiles() throws Exception {
        startGated();
        gated.permits.release(1);
        Fx.waitFor("a tile is finished", () -> phase() == Phase.CALCULATING && view.exports().status().done() == 1);
        Fx.run(this::requestClose);
        assertTrue(Fx.call(stage::isShowing), "the answer was to keep rendering");
        assertEquals(List.of("stop render"), dialogs.calls);
        assertEquals(Phase.CALCULATING, Fx.call(this::phase));
        dialogs.stopRender = true;
        Fx.run(this::requestClose);
        Fx.waitFor("the window has closed", () -> !stage.isShowing());
        assertEquals(Phase.CANCELLED, Fx.call(this::phase));
        assertEquals(1, StoredRender.open(renderFolder.resolve("gated"), List.of(gated)).tilesDone());
    }

    private void requestClose() {
        WindowEvent event = new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST);
        stage.getOnCloseRequest().handle(event);
        if (!event.isConsumed()) {
            stage.close();
        }
    }

    @Test
    void aPausedRenderDoesNotKeepTheWindowOpen() throws Exception {
        startGated();
        waitFor(Phase.CALCULATING);
        Fx.run(() -> fire("job-pause"));
        waitFor(Phase.PAUSED);
        dialogs.answer = Dialogs.UnsavedChanges.DISCARD;
        Fx.run(this::requestClose);
        assertFalse(Fx.call(stage::isShowing));
        assertFalse(dialogs.calls.contains("stop render"));
    }

    @Test
    void aNewSceneStartsWithTheLastExportSettings() throws Exception {
        export();
        dialogs.answer = Dialogs.UnsavedChanges.DISCARD;
        Fx.run(() -> {
            model.setOutputSize(new ImageSize(5, 5));
            press(pane, KeyCode.N, true, false);
        });
        assertEquals(new ImageSize(90, 60), model.state().outputSize());
        assertNull(settings.sceneFolder());
        StoredRender only = StoredRender.open(RenderFolders.rendersIn(renderFolder).getFirst(),
                List.of(NewtonFractal.INSTANCE));
        assertTrue(only.isComplete());
    }
}

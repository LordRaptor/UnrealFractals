package lu.unreal.fractals.app;

import javafx.geometry.Bounds;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import lu.unreal.fractals.app.JobStatus.Phase;
import lu.unreal.fractals.app.StoredRenders.Entry;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.newton.NewtonFractal;
import lu.unreal.fractals.scene.ImageSize;
import lu.unreal.fractals.storage.StoredRender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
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

    private void waitForAnswer() throws Exception {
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

    /** The dialog leaves the main window usable, so roots can still be arranged then. */
    @Test
    void startingARenderAppliesATrialFromAfterTheDialogWasOpened() throws Exception {
        openExportDialog();
        Fx.run(() -> {
            fire("arrange-roots");
            find("#arrange-radius", TextField.class).setText("1.5");
            assertTrue(model.trialProperty().get());
        });
        waitForAnswer();
        SceneState seen = model.state();
        Fx.run(() -> button(EXPORT, "export-start").fire());
        assertFalse(model.trialProperty().get());
        assertEquals(seen.definition(), model.state().definition());
        waitFor(Phase.FINISHED);
        Fx.run(() -> {
            model.undo();
            assertFalse(model.canUndoProperty().get());
        });
        openRenders(1);
        assertEquals(seen.definition(), Fx.call(() -> list().getItems().getFirst().render().settings().definition()));
    }

    @Test
    void openingAStoredRenderAppliesATrial() throws Exception {
        export();
        Fx.run(() -> fire("arrange-roots"));
        SceneState seen = model.state();
        openRenders(1);
        assertFalse(model.trialProperty().get());
        assertEquals(seen, model.state());
        Fx.run(() -> { // the dialog leaves the main window usable, too
            model.undo();
            fire("arrange-roots");
            dialogs.answer = Dialogs.UnsavedChanges.CANCEL;
            button(OPEN_RENDER, "render-load-scene").fire();
            assertFalse(model.trialProperty().get());
            assertEquals(seen, model.state());
        });
    }

    /** What somebody does who sees the app for the first time, only with the mouse and keyboard. */
    @Test
    void aFirstVisit() throws Exception {
        Fx.run(() -> {
            assertTrue(text("#roots-hint").contains("double-click"));
            doubleClick(200, 150);
            assertEquals(4, newton.roots().entries().size());
            drag(pane, 200, 150, 230, 180, 260, 160);
            assertEquals(model.geometry().re(260), newton.roots().positions().getLast().re(), 0.001);
            scroll(400, 300, 0, 40);
            assertTrue(model.viewport().height() < 4);
            chooseColor("#root-4-color", "#123456");
            assertEquals(0x123456, newton.roots().colors().getLast());
        });
        waitForFinalPicture();
        SceneState made = model.state();
        export();
        Fx.run(() -> {
            press(pane, KeyCode.DELETE); // the new root is still selected
            assertEquals(3, newton.roots().entries().size());
            press(pane, KeyCode.Z, true, false);
            assertEquals(made.definition(), model.state().definition());
        });
        dialogs.answer = Dialogs.UnsavedChanges.DISCARD;
        Fx.run(() -> press(pane, KeyCode.N, true, false));
        assertEquals(3, newton.roots().entries().size());
        openRenders(1);
        Fx.run(() -> button(OPEN_RENDER, "render-load-scene").fire());
        assertEquals(made.definition(), model.state().definition());
        assertEquals(made.coloringWithParts(), model.state().coloringWithParts());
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

    @SuppressWarnings("unchecked")
    private ComboBox<Resolution> resolution() {
        return find(EXPORT, "export-screen", ComboBox.class);
    }

    @SuppressWarnings("unchecked")
    private void choose(int width, int height) {
        ComboBox<Resolution> box = resolution();
        box.setValue(box.getItems().stream().filter(item -> new ImageSize(width, height).equals(item.size()))
                .findFirst().orElseThrow());
    }

    /** The text in the closed box. */
    private static String shown(ComboBox<?> box) {
        box.getScene().getRoot().applyCss();
        box.getScene().getRoot().layout();
        return box.getChildrenUnmodifiable().stream().filter(ListCell.class::isInstance).map(ListCell.class::cast)
                .findFirst().orElseThrow().getText();
    }

    @Test
    void offersCommonResolutions() throws Exception {
        openExportDialog();
        Fx.run(() -> {
            @SuppressWarnings("unchecked")
            ComboBox<Resolution> inSidebar = find("#output-screen", ComboBox.class);
            assertSame(Resolution.CUSTOM, resolution().getValue());
            assertEquals("Custom", shown(resolution()));
            Viewport before = model.viewport();
            boolean undoable = model.canUndoProperty().get();
            for (int[] size : new int[][]{{2560, 1440}, {3440, 1440}, {1080, 1920}}) {
                choose(size[0], size[1]);
                assertEquals(new ImageSize(size[0], size[1]), model.state().outputSize());
                assertEquals(String.valueOf(size[0]), find(EXPORT, "export-width", TextField.class).getText());
                assertEquals(String.valueOf(size[1]), text("#output-height"));
                assertEquals((double) size[0] / size[1], model.geometry().aspectRatio().value(), "the frame follows at once");
                assertEquals(resolution().getValue(), inSidebar.getValue());
                assertEquals(resolution().getValue().label(), shown(resolution()));
            }
            assertEquals(before, model.viewport());
            assertEquals(undoable, model.canUndoProperty().get(), "the size is not part of undo");

            find(EXPORT, "export-width", TextField.class).setText("1920");
            assertSame(Resolution.CUSTOM, resolution().getValue());
            find(EXPORT, "export-height", TextField.class).setText("1080");
            assertEquals(new ImageSize(1920, 1080), resolution().getValue().size());
            resolution().setValue(Resolution.CUSTOM);
            assertEquals(new ImageSize(1920, 1080), resolution().getValue().size(), "it is not custom");
            assertEquals(new ImageSize(1920, 1080), model.state().outputSize());
            button(EXPORT, "export-use-shape").fire();
            assertEquals(model.state().outputSize().height() == 1080, resolution().getValue() != Resolution.CUSTOM);
            choose(1920, 1200);
            model.load(SceneState.startingWith(NewtonContent.START).withOutputSize(new ImageSize(2560, 1600)));
            assertEquals(new ImageSize(2560, 1600), resolution().getValue().size());
        });
    }

    @Test
    void theResolutionOfTheScreenStaysChosen() throws Exception {
        openExportDialog();
        Fx.run(() -> {
            Resolution screen = resolution().getItems().getFirst();
            Screen real = Screens.of(stage);
            assertEquals(Screens.pixels(real), screen.size());
            assertTrue(screen.label().startsWith("This screen"));
            resolution().setValue(screen);
            assertEquals(screen.size(), model.state().outputSize());
            model.zoomAt(100, 100, 1.5);
            assertSame(screen, resolution().getValue());
        });
    }

    /** Otherwise the fields would show 32.51 x 18.29 cm. */
    @Test
    void choosingAResolutionSwitchesToPixels() throws Exception {
        openExportDialog();
        Fx.run(() -> {
            @SuppressWarnings("unchecked")
            ComboBox<PrintSize.Unit> unit = find(EXPORT, "export-unit", ComboBox.class);
            unit.setValue(PrintSize.Unit.CENTIMETERS);
            choose(3840, 2160);
            assertEquals(PrintSize.Unit.PIXELS, unit.getValue());
            assertEquals("3840", find(EXPORT, "export-width", TextField.class).getText());
            assertFalse(find(EXPORT, "export-dpi", Node.class).isVisible());
        });
    }

    /** With letters of this size, it does not fit on any usual screen. */
    @Test
    void theDialogStaysOnTheScreen() throws Exception {
        Rectangle2D screen = Screen.getPrimary().getVisualBounds();
        Fx.run(() -> stage.setY(screen.getMaxY() - 200));
        openExportDialog();
        Window window = dialog(EXPORT).orElseThrow().getScene().getWindow();
        Fx.waitFor("it is above the lower edge", () -> isInside(window, screen));
        double before = window.getHeight();
        ScrollPane scroller = find(EXPORT, "export-scroller", ScrollPane.class);
        if (before < screen.getHeight() - 1) {
            assertEquals(scroller.getContent().getLayoutBounds().getHeight(), scroller.getViewportBounds().getHeight(), 0.5,
                    "nothing to scroll if there is enough space");
        }
        Fx.run(() -> {
            dialog(EXPORT).orElseThrow().setStyle("-fx-font-size: 40px");
            model.setOutputSize(new ImageSize(120, 90));
        });
        Fx.waitFor("it has grown", () -> window.getHeight() > before || before >= screen.getHeight() - 1);
        Fx.waitFor("it is as high as the screen", () -> isInside(window, screen));
        Fx.run(() -> {
            assertTrue(scroller.getViewportBounds().getHeight() < scroller.getContent().getLayoutBounds().getHeight());
            Button start = button(EXPORT, "export-start");
            Bounds place = start.localToScene(start.getLayoutBounds());
            assertTrue(place.getMaxY() <= start.getScene().getHeight(), "Start is still visible");
            assertTrue(place.getHeight() >= start.prefHeight(-1) - 1);
        });
    }

    private static boolean isInside(Window window, Rectangle2D screen) {
        return window.getX() >= screen.getMinX() - 1 && window.getX() + window.getWidth() <= screen.getMaxX() + 1
                && window.getY() >= screen.getMinY() - 1 && window.getY() + window.getHeight() <= screen.getMaxY() + 1;
    }

    /** The disk answers so slowly that the user would wonder what is going on. */
    @Test
    void theDialogSaysThatItIsChecking() throws Exception {
        Deque<Runnable> waiting = new ArrayDeque<>();
        Fx.run(() -> {
            ExportForm slow = new ExportForm(model, view.exports(), settings, new Background(waiting::add, Runnable::run),
                    () -> "", LocalDate::now);
            new ExportDialog(model, slow, dialogs, () -> stage).open();
            assertTrue(button(EXPORT, "export-start").isDisabled());
        });
        Fx.waitFor("it says so", () -> space().equals("Checking the folder..."));
        Fx.run(() -> {
            waiting.remove().run();
            assertTrue(space().startsWith("Needs about"));
            assertFalse(button(EXPORT, "export-start").isDisabled());

            String before = space();
            find(EXPORT, "export-width", TextField.class).setText("120");
            assertEquals(before, space(), "nothing flickers while typing");
            assertTrue(button(EXPORT, "export-start").isDisabled());
            dialog(EXPORT).orElseThrow().applyCss();
            assertEquals(1, button(EXPORT, "export-start").getOpacity(), "it does not even look different yet");
        });
        Fx.waitFor("it says so again", () -> space().equals("Checking the folder..."));
        Fx.run(() -> {
            find(EXPORT, "export-width", TextField.class).setText("130");
            assertEquals("Checking the folder...", space(), "until there is an answer");
            dialog(EXPORT).orElseThrow().applyCss();
            assertTrue(button(EXPORT, "export-start").getOpacity() < 1);
            waiting.remove().run(); // which is for 120 pixels
            assertTrue(button(EXPORT, "export-start").isDisabled());
            waiting.remove().run();
            button(EXPORT, "export-start").fire();
            assertTrue(dialog(EXPORT).isEmpty());
        });
        waitFor(Phase.FINISHED);
    }

    private static String space() {
        return find(EXPORT, "export-space", Labeled.class).getText();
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
            newton.moveRoot(1, 1.5, 0.25);
            model.setViewport(new Viewport(0.5, 0.25, 2));
        });
        StoredRender.create(renderFolder.resolve("mine"), model.state().renderSettings(OptionalInt.empty()),
                model.state().coloringWithParts());
        SceneState rendered = model.state();
        Fx.run(() -> newton.moveRoot(2, 3, 3));

        openRenders(1);
        Fx.run(() -> button(OPEN_RENDER, "render-load-scene").fire());
        assertEquals(List.of("unsaved your Newton scene"), dialogs.calls);
        assertEquals(3, newton.roots().positions().get(1).re(), "the answer was to stay");
        dialogs.answer = Dialogs.UnsavedChanges.DISCARD;
        openRenders(1);
        Fx.run(() -> button(OPEN_RENDER, "render-load-scene").fire());
        assertEquals(rendered.definition(), model.state().definition());
        assertEquals(rendered.design().viewport(), model.viewport());
        assertEquals(new ImageSize(90, 60), model.state().outputSize());
        assertEquals(1.5, model.geometry().aspectRatio().value(), "the frame of its image");

        openExportDialog();
        Fx.run(() -> {
            assertEquals("mine", find(EXPORT, "export-folder-name", TextField.class).getText());
            assertEquals("Continue rendering", button(EXPORT, "export-start").getText());
            newton.moveRoot(1, 1.6, 0.25);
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

    /** The question about unsaved changes was already answered, so there must be no new ones. */
    @Test
    void nothingCanBeChangedWhileTheWindowWaitsForTheRender() throws Exception {
        startGated();
        gated.permits.release(1);
        Fx.waitFor("a tile is finished", () -> phase() == Phase.CALCULATING && view.exports().status().done() == 1);
        Fx.run(() -> {
            menuItem("File", "Export image...").fire();
            model.zoomAt(10, 10, 1.5);
            SceneState before = model.state();
            CompletableFuture<Void> stopped = new CompletableFuture<>();
            view.closeAfter(stopped, stage);
            assertTrue(pane.isDisabled() && find("#fractal", Node.class).isDisabled() && find(".menu-bar", Node.class).isDisabled());
            assertTrue(text("#closing-note").startsWith("Closing as soon as"));
            assertFalse(find("#closing-note", Node.class).isDisabled());
            assertEquals(1, Window.getWindows().stream().filter(Stage.class::isInstance).count(), "the dialog is closed, too");
            press(view.scene().getRoot(), KeyCode.Z, true, false);
            press(view.scene().getRoot(), KeyCode.HOME, false, false);
            press(view.scene().getRoot(), KeyCode.N, true, false);
            assertEquals(before, model.state());
            stopped.completeExceptionally(new IllegalStateException("for this test"));
        });
        Fx.waitFor("it can be used again", () -> !pane.isDisabled());
        Fx.run(() -> {
            assertTrue(stage.isShowing());
            assertFalse(find("#fractal", Node.class).isDisabled());
            assertFalse(text("#zoom-factor").isEmpty());
            press(view.scene().getRoot(), KeyCode.Z, true, false);
            assertFalse(model.canUndoProperty().get());
            dialogs.stopRender = true;
            requestClose();
            assertTrue(pane.isDisabled());
        });
        Fx.waitFor("the window has closed", () -> !stage.isShowing());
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

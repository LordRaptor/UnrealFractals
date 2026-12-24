package lu.unreal.newtonfractals.app;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.Dimension2D;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import lu.unreal.newtonfractals.fractal.newton.NewtonFractal;

import java.time.LocalDate;
import java.util.List;

/** Puts the parts of the window together. Close it to stop calculating. */
final class ExplorerView implements AutoCloseable {

    private static final KeyCombination UNDO = new KeyCodeCombination(KeyCode.Z, KeyCombination.CONTROL_DOWN);
    private static final KeyCombination REDO = new KeyCodeCombination(KeyCode.Y, KeyCombination.CONTROL_DOWN);
    private static final KeyCombination OTHER_REDO =
            new KeyCodeCombination(KeyCode.Z, KeyCombination.CONTROL_DOWN, KeyCombination.SHIFT_DOWN);

    private final LivePreview preview;
    private final ExplorerModel model;
    private final SceneDocument document;
    private final UserSettings settings;
    private final Dialogs dialogs;
    private final ExportModel exports;
    private final ExportForm exportForm;
    private final ExportDialog exportDialog;
    private final OpenRenderDialog openRenderDialog;
    private final PreviewPane previewPane;
    private final Scene scene;
    /** Whether the window closes as soon as the final render has stopped. */
    private boolean closing;

    /**
     * @param settings what the app remembers. The view changes them, but its creator saves them in the end
     * @param dialogs  answers questions, or null to ask the user
     */
    ExplorerView(ExplorerModel model, UserSettings settings, Dialogs dialogs, FileViewer files) {
        this.model = model;
        this.settings = settings;
        this.dialogs = dialogs != null ? dialogs : new WindowDialogs(this::window);
        document = new SceneDocument(model, this.dialogs, settings);
        Background background = Background.create();
        exports = new ExportModel(background, List.of(NewtonFractal.INSTANCE));
        exportForm = new ExportForm(model, exports, settings, background, document::fileName, LocalDate::now);
        exportDialog = new ExportDialog(model, exportForm, this.dialogs, this::window);
        openRenderDialog = new OpenRenderDialog(model, exports,
                new StoredRenders(background, List.of(NewtonFractal.INSTANCE)), settings, this.dialogs, files,
                this::loadScene, this::window);
        preview = new LivePreview(model.sceneColoring(), Platform::runLater);
        previewPane = new PreviewPane(model, preview);
        RootMouseHandler.install(previewPane, model);
        NavigationHandler.install(previewPane, model);

        BorderPane root = new BorderPane(previewPane);
        root.setTop(new MainMenu(model, document, new MainMenu.Actions(this::undo, this::redo, this::exportImage,
                this::openRender, this.dialogs::showControls, this::exit)));
        root.setRight(new Sidebar(model, settings, this::window, this::exportImage, new JobPanel(exports, files)));
        root.setBottom(new StatusBar(model, preview, previewPane));

        scene = new Scene(root, 1280, 860);
        scene.getStylesheets().add(ExplorerView.class.getResource("explorer.css").toExternalForm());
        // A filter sees keys before the control that has the focus.
        scene.addEventFilter(KeyEvent.KEY_PRESSED, this::keyPressed);
        // Enter in a field ends the input, so that keys such as Delete are meant for the picture again.
        scene.addEventHandler(ActionEvent.ACTION, event -> {
            if (event.getTarget() instanceof NumberField) {
                previewPane.requestFocus();
            }
        });
        // If the button was released where the window could not see it, a drag is still in progress.
        scene.addEventFilter(MouseEvent.ANY, event -> {
            boolean moved = event.getEventType() == MouseEvent.MOUSE_MOVED
                    || event.getEventType() == MouseEvent.MOUSE_DRAGGED;
            if (moved && !event.isPrimaryButtonDown()) {
                model.endGesture();
            }
        });
        previewPane.requestFocus();
    }

    /** Makes this the content of a window, which then asks about unsaved changes before it closes. */
    void attachTo(Stage stage) {
        stage.titleProperty().bind(document.titleProperty());
        stage.getIcons().setAll(AppIcons.all());
        stage.setScene(scene);
        stage.setOnCloseRequest(event -> {
            if (!mayClose(stage)) {
                event.consume(); // keeps the window open
            }
        });
        restoreSize(stage);
        // A window that is being maximized may change its size before it says so. That is known when this runs.
        Runnable sizeChanged = () -> Platform.runLater(() -> rememberSize(stage));
        stage.widthProperty().subscribe(sizeChanged);
        stage.heightProperty().subscribe(sizeChanged);
        stage.maximizedProperty().subscribe(sizeChanged);
    }

    private void restoreSize(Stage stage) {
        Dimension2D size = settings.window();
        if (size == null) {
            return;
        }
        Rectangle2D screen = Screen.getPrimary().getVisualBounds(); // it may be smaller than the last time
        stage.setWidth(Math.min(size.getWidth(), screen.getWidth()));
        stage.setHeight(Math.min(size.getHeight(), screen.getHeight()));
        stage.setMaximized(settings.maximized());
    }

    private void rememberSize(Stage stage) {
        if (stage.isShowing() && !stage.isIconified()) {
            Dimension2D normal = stage.isMaximized() && settings.window() != null ? settings.window()
                    : new Dimension2D(stage.getWidth(), stage.getHeight());
            settings.setWindow(normal, stage.isMaximized());
        }
    }

    /**
     * Asks about unsaved changes and about a render in progress. If that is to be stopped, the window stays open for the moment
     * that this takes, and then closes itself.
     */
    private boolean mayClose(Stage stage) {
        if (closing) {
            return true; // the user is in a hurry; unfinished files never look finished
        }
        if (!document.mayLeave()) {
            return false;
        }
        if (!exports.isBusy()) {
            return true;
        }
        if (!dialogs.askToStopRender()) {
            return false;
        }
        closing = true;
        exports.shutDown().thenRun(() -> Platform.runLater(stage::close));
        return false;
    }

    Scene scene() {
        return scene;
    }

    /** The main window, or null as long as there is none. */
    private Window window() {
        return scene == null ? null : scene.getWindow();
    }

    SceneDocument document() {
        return document;
    }

    PreviewPane previewPane() {
        return previewPane;
    }

    LivePreview preview() {
        return preview;
    }

    ExportModel exports() {
        return exports;
    }

    /** Stops everything in the background. What was already calculated for a final render is kept. */
    @Override
    public void close() {
        exportDialog.close();
        openRenderDialog.close();
        exports.shutDown();
        preview.close();
    }

    private void exportImage() {
        model.endGesture();
        exportDialog.open();
    }

    private void openRender() {
        model.endGesture();
        openRenderDialog.open();
    }

    private void loadScene(StoredRenders.Entry entry) {
        if (document.openRender(entry.render().settings(), entry.coloring())) {
            exportForm.prefer(entry.folder()); // to continue it, unless the scene is changed
        }
    }

    private void keyPressed(KeyEvent event) {
        boolean typing = event.getTarget() instanceof TextInputControl;
        if (UNDO.match(event)) {
            undo();
        } else if (REDO.match(event) || OTHER_REDO.match(event)) {
            redo();
        } else if (event.getCode() == KeyCode.HOME && !typing) {
            model.resetViewport();
        } else if (event.getCode() == KeyCode.DELETE && !typing) {
            model.removeRoot(model.selectedRoot());
        } else {
            return;
        }
        event.consume();
    }

    /** While something is being typed, that is undone first. */
    private void undo() {
        Node focused = scene.getFocusOwner();
        if (!(focused instanceof NumberField field && field.undoTyping())) {
            model.undo();
        }
    }

    private void redo() {
        Node focused = scene.getFocusOwner();
        if (!(focused instanceof NumberField field && field.redoTyping())) {
            model.redo();
        }
    }

    /** Does the same as the button in the title bar of the window. */
    private void exit() {
        scene.getWindow().fireEvent(new WindowEvent(scene.getWindow(), WindowEvent.WINDOW_CLOSE_REQUEST));
    }
}

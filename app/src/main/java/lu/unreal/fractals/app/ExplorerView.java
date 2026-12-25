package lu.unreal.fractals.app;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.event.EventDispatcher;
import javafx.event.EventType;
import javafx.geometry.Dimension2D;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.stage.PopupWindow;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import lu.unreal.fractals.engine.RenderEngine;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Puts the parts of the window together. Close it to stop calculating. */
final class ExplorerView implements AutoCloseable {

    /** The style of a node with the controls of a {@linkplain ExplorerModel#tryContent trial}, which are gone when that ends. */
    static final String TRIAL_CONTROLS = "trial-controls";

    private final LivePreview preview;
    private final ExplorerModel model;
    private final SceneDocument document;
    private final UserSettings settings;
    private final Dialogs dialogs;
    private final ExportModel exports;
    private final ExportForm exportForm;
    private final ExportDialog exportDialog;
    private final OpenRenderDialog openRenderDialog;
    /** Made when a fractal is first shown, and kept for when it is shown again. */
    private final Map<FractalModule, FractalControls> controlsOfAll = new HashMap<>();
    /** Those of the fractal being shown. */
    private FractalControls controls;
    private final PreviewPane previewPane;
    private final MainMenu menu;
    private final Sidebar sidebar;
    private final StatusBar statusBar;
    private final BorderPane root;
    private final Scene scene;
    /** Whether the Delete key is still down. It repeats then, but should only delete one thing. */
    private boolean deleteHeld;
    /** Whether the Escape key is down since a menu was open, which it closes. That is all it does until it is released. */
    private boolean escapeIsForMenu;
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
        exports = new ExportModel(background, model.modules().fractals());
        exportForm = new ExportForm(model, exports, settings, background, document::fileName, LocalDate::now);
        exportDialog = new ExportDialog(model, exportForm, this.dialogs, this::window);
        openRenderDialog = new OpenRenderDialog(model, exports, new StoredRenders(background, model.modules()), settings,
                this.dialogs, files, this::loadScene, this::window);
        preview = new LivePreview(RenderEngine.forPreview(), model.sceneColoring(), Platform::runLater);
        controls = controlsOfShown();
        previewPane = new PreviewPane(model, preview, controls);
        NavigationHandler.install(previewPane, model);

        root = new BorderPane(previewPane);
        menu = new MainMenu(model, document, new MainMenu.Actions(this::undo, this::redo, this::exportImage, this::openRender,
                () -> this.dialogs.showControls(controls.help()), this::exit));
        menu.show(controls);
        root.setTop(menu);
        sidebar = new Sidebar(model, document, settings, this::window, this::exportImage, new JobPanel(exports, files));
        sidebar.show(controls);
        root.setRight(sidebar);
        statusBar = new StatusBar(model, preview, previewPane);
        root.setBottom(statusBar);

        scene = new Scene(root, 1280, 860);
        scene.getStylesheets().add(ExplorerView.class.getResource("explorer.css").toExternalForm());
        // A filter sees keys before the control that has the focus.
        scene.addEventFilter(KeyEvent.KEY_PRESSED, this::keyPressed);
        scene.addEventFilter(KeyEvent.KEY_RELEASED, event -> deleteHeld &= event.getCode() != KeyCode.DELETE);
        // The key or the mouse button may be released where the window cannot see it.
        scene.windowProperty().flatMap(Window::focusedProperty).orElse(false).subscribe(focused -> {
            deleteHeld &= focused;
            if (!focused) {
                controls.windowLeft();
            }
        });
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
            if (moved && !event.isPrimaryButtonDown() && !event.isMiddleButtonDown()) {
                model.endGesture();
            }
        });
        previewPane.requestFocus();
        model.stateProperty().subscribe(state -> showControls());
        model.trialProperty().subscribe(active -> {
            if (!active && isInTrialControls(scene.getFocusOwner())) {
                previewPane.requestFocus(); // so that keys such as Delete are meant for the picture again
            }
        });
    }

    private FractalControls controlsOfShown() {
        return controlsOfAll.computeIfAbsent(model.module(), module -> module.createControls(model, settings));
    }

    private static boolean isInTrialControls(Node node) {
        while (node != null && !node.getStyleClass().contains(TRIAL_CONTROLS)) {
            node = node.getParent();
        }
        return node != null;
    }

    /** The only place where the window changes when another fractal is shown, whatever the reason. */
    private void showControls() {
        FractalControls wanted = controlsOfShown();
        if (wanted == controls) {
            return;
        }
        controls = wanted;
        previewPane.show(wanted);
        menu.show(wanted);
        Node focused = scene.getFocusOwner();
        sidebar.show(wanted);
        if (focused != null && focused.getScene() == null) {
            previewPane.requestFocus(); // it was in a section that is gone, and the next best control is not what is wanted
        }
    }

    /** Makes this the content of a window, which then asks about unsaved changes before it closes. */
    void attachTo(Stage stage) {
        stage.titleProperty().bind(document.titleProperty());
        stage.getIcons().setAll(AppIcons.all());
        stage.setScene(scene);
        // An open popup gets keys before every filter, and is closed when these see them. So this has to look even earlier.
        EventDispatcher usual = stage.getEventDispatcher();
        stage.setEventDispatcher((event, tail) -> {
            if (event instanceof KeyEvent key && key.getCode() == KeyCode.ESCAPE) {
                beforeEscape(key.getEventType(), stage);
            }
            return usual.dispatchEvent(event, tail);
        });
        stage.focusedProperty().subscribe(focused -> escapeIsForMenu &= focused); // it may be released elsewhere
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
        closeAfter(exports.shutDown(), stage);
        return false;
    }

    /**
     * Until then nothing can be changed any more, because the question about unsaved changes was already answered. Should stopping
     * fail, everything can be used again.
     */
    void closeAfter(CompletableFuture<Void> stopped, Stage stage) {
        setClosing(true);
        stopped.whenComplete((nothing, problem) -> Platform.runLater(() -> {
            if (problem == null) {
                stage.close();
            } else {
                setClosing(false);
            }
        }));
    }

    private void setClosing(boolean now) {
        closing = now;
        model.endGesture();
        exportDialog.close();
        openRenderDialog.close();
        for (Node part : List.of(previewPane, menu, sidebar)) {
            part.setDisable(now);
        }
        root.setBottom(now ? closingNote() : statusBar);
    }

    private static Node closingNote() {
        Label text = new Label("Closing as soon as the render has stopped. Finished tiles are kept...");
        text.setId("closing-note");
        HBox note = new HBox(text);
        note.getStyleClass().add("status-bar");
        return note;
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

    FractalControls controls() {
        return controls;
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
        controlsOfAll.values().forEach(FractalControls::close);
        preview.close();
    }

    private void exportImage() {
        model.endGesture();
        model.applyTrial();
        exportDialog.open();
    }

    private void openRender() {
        model.endGesture();
        model.applyTrial();
        openRenderDialog.open();
    }

    private void loadScene(StoredRenders.Entry entry) {
        if (document.openRender(entry.render().settings(), entry.coloring())) {
            exportForm.prefer(entry.folder()); // to continue it, unless the scene is changed
        }
    }

    private void keyPressed(KeyEvent event) {
        if (closing) {
            event.consume(); // a disabled menu would still react to its keys
            return;
        }
        boolean typing = event.getTarget() instanceof TextInputControl;
        if (UndoKeys.handle(event, scene, model)) {
            event.consume();
            return;
        }
        if (event.getCode() == KeyCode.HOME && !typing) {
            model.resetViewport();
        } else if (event.getCode() == KeyCode.DELETE) {
            boolean repeated = deleteHeld;
            deleteHeld = true;
            if (typing) {
                return;
            }
            if (!repeated) {
                controls.deleteSelected();
            }
        } else if (event.getCode() == KeyCode.ESCAPE && isEscapeForTrial()) {
            model.cancelTrial();
        } else {
            return;
        }
        event.consume();
    }

    private void beforeEscape(EventType<KeyEvent> type, Stage stage) {
        List<PopupWindow> popups = Window.getWindows().stream().filter(PopupWindow.class::isInstance).map(PopupWindow.class::cast)
                .filter(popup -> isOwnedBy(popup, stage)).toList();
        // A tooltip appears by itself, so Escape is never meant only for it. But it would keep the key for itself.
        popups.stream().filter(Tooltip.class::isInstance).forEach(PopupWindow::hide);
        escapeIsForMenu = type != KeyEvent.KEY_RELEASED
                && (escapeIsForMenu || popups.stream().anyMatch(popup -> !(popup instanceof Tooltip)));
    }

    private static boolean isOwnedBy(PopupWindow popup, Stage stage) {
        Window owner = popup.getOwnerWindow();
        while (owner instanceof PopupWindow parent) {
            owner = parent.getOwnerWindow();
        }
        return owner == stage;
    }

    /** An open menu, a drag, or input in a field that has nothing to do with the trial, is cancelled first. */
    private boolean isEscapeForTrial() {
        Node focused = scene.getFocusOwner();
        boolean isInputElsewhere = focused instanceof NumberField field && field.isEdited() && !isInTrialControls(field);
        return model.trialProperty().get() && !escapeIsForMenu && !model.gestureProperty().get() && !isInputElsewhere;
    }

    private void undo() {
        UndoKeys.undo(scene, model);
    }

    private void redo() {
        UndoKeys.redo(scene, model);
    }

    /** Does the same as the button in the title bar of the window. */
    private void exit() {
        scene.getWindow().fireEvent(new WindowEvent(scene.getWindow(), WindowEvent.WINDOW_CLOSE_REQUEST));
    }
}

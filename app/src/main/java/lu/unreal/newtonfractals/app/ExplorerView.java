package lu.unreal.newtonfractals.app;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

/** Puts the parts of the window together. Close it to stop calculating. */
final class ExplorerView implements AutoCloseable {

    private static final KeyCombination UNDO = new KeyCodeCombination(KeyCode.Z, KeyCombination.CONTROL_DOWN);
    private static final KeyCombination REDO = new KeyCodeCombination(KeyCode.Y, KeyCombination.CONTROL_DOWN);
    private static final KeyCombination OTHER_REDO =
            new KeyCodeCombination(KeyCode.Z, KeyCombination.CONTROL_DOWN, KeyCombination.SHIFT_DOWN);

    private final LivePreview preview;
    private final ExplorerModel model;
    private final SceneDocument document;
    private final PreviewPane previewPane;
    private final Scene scene;

    ExplorerView(ExplorerModel model) {
        this(model, null);
    }

    /** @param dialogs answers questions, or null to ask the user */
    ExplorerView(ExplorerModel model, Dialogs dialogs) {
        this.model = model;
        document = new SceneDocument(model, dialogs != null ? dialogs : new WindowDialogs(() -> scene().getWindow()));
        preview = new LivePreview(model.sceneColoring(), Platform::runLater);
        previewPane = new PreviewPane(model, preview);
        RootMouseHandler.install(previewPane, model);
        NavigationHandler.install(previewPane, model);

        BorderPane root = new BorderPane(previewPane);
        root.setTop(new MainMenu(model, document, this::undo, this::redo, this::exit));
        root.setRight(new Sidebar(model));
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
        stage.setScene(scene);
        stage.setOnCloseRequest(event -> {
            if (!document.mayLeave()) {
                event.consume(); // keeps the window open
            }
        });
    }

    Scene scene() {
        return scene;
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

    @Override
    public void close() {
        preview.close();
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

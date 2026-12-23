package lu.unreal.newtonfractals.app;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import lu.unreal.newtonfractals.fractal.newton.RootColoring;

/** Puts the parts of the window together. Close it to stop calculating. */
final class ExplorerView implements AutoCloseable {

    private final LivePreview preview = new LivePreview(new RootColoring(), Platform::runLater);
    private final PreviewPane previewPane;
    private final Scene scene;

    ExplorerView(ExplorerModel model) {
        previewPane = new PreviewPane(model, preview);
        NavigationHandler.install(previewPane, model);

        BorderPane root = new BorderPane(previewPane);
        root.setRight(new Sidebar(model));
        root.setBottom(new StatusBar(model, preview, previewPane));

        scene = new Scene(root, 1200, 800);
        scene.getStylesheets().add(ExplorerView.class.getResource("explorer.css").toExternalForm());
        // A filter sees keys before the control that has the focus. In a text field, Home moves the cursor instead.
        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.HOME && !(event.getTarget() instanceof TextInputControl)) {
                model.resetViewport();
                event.consume();
            }
        });
        previewPane.requestFocus();
    }

    Scene scene() {
        return scene;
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
}

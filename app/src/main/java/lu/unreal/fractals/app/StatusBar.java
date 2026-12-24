package lu.unreal.fractals.app;

import javafx.geometry.Point2D;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;

/** The line at the bottom: pointer position, zoom, state of the preview, and problems. */
final class StatusBar extends HBox {

    StatusBar(ExplorerModel model, LivePreview preview, PreviewPane pane) {
        getStyleClass().add("status-bar");
        Label cursor = label("cursor-position");
        Label zoom = label("zoom-factor");
        Label render = label("render-state");
        Label message = label("message");
        message.setTextOverrun(OverrunStyle.ELLIPSIS);
        message.setMaxWidth(Double.MAX_VALUE);
        message.setMinWidth(0);
        HBox.setHgrow(message, Priority.ALWAYS);
        Label ofFractal = label("fractal-state");
        getChildren().addAll(cursor, ofFractal, zoom, render, message);
        model.stateProperty().subscribe(state -> {
            ofFractal.setText(state.design().content().status());
            Settings.show(ofFractal, !ofFractal.getText().isEmpty());
        });

        Runnable updateCursor = () -> cursor.setText(cursorText(model.geometry(), pane.pointerProperty().get()));
        pane.pointerProperty().subscribe(updateCursor);
        model.geometryProperty().subscribe(updateCursor);
        Runnable updateZoom = () -> zoom.setText(StatusText.zoom(model.viewport(), model.startViewport()));
        model.stateProperty().subscribe(updateZoom);
        preview.frameProperty().subscribe(frame -> render.setText(StatusText.render(frame)));

        Runnable updateMessage = () -> message.setText(
                StatusText.message(preview.failureProperty().get(), model.limitProperty().get()));
        preview.failureProperty().subscribe(updateMessage);
        model.limitProperty().subscribe(updateMessage);
        updateCursor.run();
        updateZoom.run();
        updateMessage.run();
    }

    private static String cursorText(CanvasGeometry geometry, Point2D pointer) {
        return pointer == null ? "" : Numbers.complex(geometry.re(pointer.getX()), geometry.im(pointer.getY()),
                geometry.unitsPerPixel());
    }

    private static Label label(String id) {
        Label label = new Label();
        label.setId(id);
        label.setMinWidth(USE_PREF_SIZE);
        return label;
    }
}

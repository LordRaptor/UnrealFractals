package lu.unreal.fractals.app;

import javafx.geometry.Point2D;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.text.Text;

/**
 * The line at the bottom: the pointer and what is there in the picture, the state of the fractal, zoom, and the state of the
 * preview or a problem. The first ones have a fixed place, so that nothing jumps while the pointer moves.
 */
final class StatusBar extends HBox {

    /** Enough for the position of the pointer until it needs more than four decimals. */
    private static final double POINTER_WIDTH = 170;

    StatusBar(ExplorerModel model, LivePreview preview, PreviewPane pane) {
        getStyleClass().add("status-bar");
        Label cursor = label("cursor-position");
        Label result = label("pointer-result");
        Label zoom = label("zoom-factor");
        Label render = label("render-state");
        Label message = label("message");
        message.setTextOverrun(OverrunStyle.ELLIPSIS);
        message.setMaxWidth(Double.MAX_VALUE);
        message.setMinWidth(0);
        HBox.setHgrow(message, Priority.ALWAYS);
        Label ofFractal = label("fractal-state");
        getChildren().addAll(cursor, result, ofFractal, zoom, render, message);
        model.stateProperty().subscribe(state -> {
            ofFractal.setText(state.design().content().status());
            Settings.show(ofFractal, !ofFractal.getText().isEmpty());
        });

        Runnable updateCursor = () -> cursor.setText(cursorText(model.geometry(), pane.pointerProperty().get()));
        pane.pointerProperty().subscribe(updateCursor);
        model.geometryProperty().subscribe(updateCursor);
        Text ruler = new Text();
        ruler.fontProperty().bind(cursor.fontProperty());
        Runnable reserveSpace = () -> cursor.setMinWidth(widestPosition(model.geometry(), ruler));
        model.geometryProperty().subscribe(reserveSpace);
        cursor.fontProperty().subscribe(reserveSpace);
        Runnable updateResult = () -> result.setText(result(model, preview, pane.pointerProperty().get()));
        pane.pointerProperty().subscribe(updateResult);
        model.stateProperty().subscribe(updateResult);
        model.geometryProperty().subscribe(updateResult);
        preview.frameProperty().subscribe(updateResult);
        Runnable updateZoom = () -> zoom.setText(StatusText.zoom(model.viewport(), model.startViewport()));
        model.stateProperty().subscribe(updateZoom);
        preview.frameProperty().subscribe(frame -> render.setText(StatusText.render(frame)));

        Runnable updateMessage = () -> {
            message.setText(StatusText.message(preview.failureProperty().get(), model.limitProperty().get()));
            Settings.show(render, message.getText().isEmpty()); // there is not always space for both
        };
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

    /** Of all positions in the view. At the corners, the numbers are the longest. */
    private static double widestPosition(CanvasGeometry geometry, Text ruler) {
        double widest = POINTER_WIDTH;
        for (double x : new double[]{0, geometry.width()}) {
            for (double y : new double[]{0, geometry.height()}) {
                ruler.setText(cursorText(geometry, new Point2D(x, y)));
                widest = Math.max(widest, Math.ceil(ruler.getLayoutBounds().getWidth()) + 2);
            }
        }
        return widest;
    }

    /** What the picture says about the place under the pointer. Nothing is calculated for this. */
    private static String result(ExplorerModel model, LivePreview preview, Point2D pointer) {
        if (pointer == null) {
            return "";
        }
        CalculatedSample sample = preview.sampleAt(model.geometry().re(pointer.getX()), model.geometry().im(pointer.getY()));
        boolean isOfThis = sample != null
                && sample.source().definition().fractal().equals(model.state().definition().fractal());
        return isOfThis ? model.content().describe(sample) : "";
    }

    private static Label label(String id) {
        Label label = new Label();
        label.setId(id);
        label.setMinWidth(USE_PREF_SIZE);
        return label;
    }
}

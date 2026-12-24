package lu.unreal.newtonfractals.app;

import javafx.scene.image.ImageView;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;

import java.util.function.Consumer;

/**
 * A ring with all hues, like the angle of a complex number: red is at the right, and the hue grows counterclockwise. The
 * square inside has all shades of the chosen hue, more saturated to the right and brighter to the top.
 */
final class HueCircle extends Region {

    static final double SIZE = 220;
    static final double RING_WIDTH = 24;
    static final double SQUARE = 116;

    private static final double MIDDLE = SIZE / 2;
    /** How far outside of the ring it can still be grabbed. */
    private static final double TOLERANCE = 4;
    /** The ring has more pixels than needed, which keeps it sharp on a scaled display. */
    private static final int RING_DETAIL = 2;

    private enum Part { RING, SQUARE }

    private final ExplorerModel model;
    private final Consumer<Hsb> change;
    private final Rectangle hueFill = square();
    private final Circle hueMarker = marker();
    private final Circle shadeMarker = marker();
    private Hsb shown = new Hsb(0, 0, 0);
    /** What is being dragged, or null. */
    private Part dragged;

    /** @param change gets every new color while dragging, which is one step for undo */
    HueCircle(ExplorerModel model, Consumer<Hsb> change) {
        this.model = model;
        this.change = change;
        setId("hue-circle");
        getStyleClass().add("hue-circle");
        setMinSize(SIZE, SIZE);
        setPrefSize(SIZE, SIZE);
        setMaxSize(SIZE, SIZE);

        ImageView ring = new ImageView(drawRing());
        ring.setFitWidth(SIZE);
        ring.setFitHeight(SIZE);
        Rectangle white = square();
        white.setFill(gradient(1, 0, Color.WHITE, Color.color(1, 1, 1, 0)));
        Rectangle black = square();
        black.setFill(gradient(0, 1, Color.color(0, 0, 0, 0), Color.BLACK));
        getChildren().addAll(ring, hueFill, white, black, hueMarker, shadeMarker);

        setOnMousePressed(this::pressed);
        setOnMouseDragged(event -> {
            if (dragged != null && model.gestureProperty().get()) {
                moveTo(event);
            }
        });
        setOnMouseReleased(event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                endDrag();
            }
        });
    }

    void show(Hsb color) {
        shown = color;
        hueFill.setFill(Color.hsb(color.hue(), 1, 1));
        double angle = Math.toRadians(color.hue());
        double radius = MIDDLE - RING_WIDTH / 2;
        place(hueMarker, MIDDLE + radius * Math.cos(angle), MIDDLE - radius * Math.sin(angle));
        place(shadeMarker, MIDDLE + (color.saturation() - 0.5) * SQUARE, MIDDLE + (0.5 - color.brightness()) * SQUARE);
        hueMarker.setFill(Color.hsb(color.hue(), 1, 1));
        shadeMarker.setFill(RootHandles.toColor(color.rgb()));
    }

    /** Also call this when the circle disappears. */
    void endDrag() {
        if (dragged != null) {
            dragged = null;
            model.endGesture();
        }
    }

    private void pressed(MouseEvent event) {
        double radius = Math.hypot(event.getX() - MIDDLE, event.getY() - MIDDLE);
        if (event.getButton() != MouseButton.PRIMARY || radius > MIDDLE + TOLERANCE) {
            return;
        }
        requestFocus(); // ends input in a field
        dragged = radius >= MIDDLE - RING_WIDTH - TOLERANCE ? Part.RING : Part.SQUARE;
        model.beginGesture();
        moveTo(event);
    }

    private void moveTo(MouseEvent event) {
        double right = event.getX() - MIDDLE;
        double up = MIDDLE - event.getY();
        change.accept(switch (dragged) {
            case RING -> shown.withHue(Math.toDegrees(Math.atan2(up, right)));
            case SQUARE -> new Hsb(shown.hue(), Math.clamp(right / SQUARE + 0.5, 0, 1), Math.clamp(up / SQUARE + 0.5, 0, 1));
        });
    }

    private static WritableImage drawRing() {
        int size = (int) SIZE * RING_DETAIL;
        WritableImage image = new WritableImage(size, size);
        PixelWriter pixels = image.getPixelWriter();
        double outer = size / 2.0;
        double inner = outer - RING_WIDTH * RING_DETAIL;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double right = x + 0.5 - outer;
                double up = outer - y - 0.5;
                double radius = Math.hypot(right, up);
                double opacity = Math.clamp(Math.min(outer - radius, radius - inner) + 0.5, 0, 1); // smooth edges
                if (opacity > 0) {
                    pixels.setColor(x, y, Color.hsb(Math.toDegrees(Math.atan2(up, right)), 1, 1, opacity));
                }
            }
        }
        return image;
    }

    private static LinearGradient gradient(double endX, double endY, Color start, Color end) {
        return new LinearGradient(0, 0, endX, endY, true, CycleMethod.NO_CYCLE, new Stop(0, start), new Stop(1, end));
    }

    private static Rectangle square() {
        return new Rectangle(MIDDLE - SQUARE / 2, MIDDLE - SQUARE / 2, SQUARE, SQUARE);
    }

    private static Circle marker() {
        Circle marker = new Circle(7);
        marker.getStyleClass().add("marker");
        marker.setManaged(false);
        return marker;
    }

    private static void place(Circle circle, double x, double y) {
        circle.setCenterX(x);
        circle.setCenterY(y);
    }
}

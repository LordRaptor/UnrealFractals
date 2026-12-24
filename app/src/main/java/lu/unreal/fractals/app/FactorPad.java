package lu.unreal.fractals.app;

import javafx.css.PseudoClass;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.Shape;

/**
 * A small part of the complex plane for dragging A. The disc shows where simple roots attract. If A is outside of the
 * pad, the marker is at the edge.
 */
final class FactorPad extends Region {

    private static final PseudoClass OUTSIDE = PseudoClass.getPseudoClass("outside");

    private static final double HEIGHT = 150;
    /** Length of 1 on the pad. */
    private static final double UNIT = 60;
    /** Close to the real axis A becomes real, which is often wanted, hard to hit by hand, and faster to calculate. */
    private static final double SNAP = 3;

    private final RootsModel rootsModel;
    private final Rectangle clip = new Rectangle();
    private final Circle attracting = styled(new Circle(UNIT), "attracting");
    private final Line realAxis = styled(new Line(), "axis");
    private final Line imaginaryAxis = styled(new Line(), "axis");
    private final Circle one = styled(new Circle(2), "one");
    private final Circle marker = styled(new Circle(6), "marker");
    private boolean dragging;

    FactorPad(RootsModel rootsModel) {
        this.rootsModel = rootsModel;
        ExplorerModel model = rootsModel.explorer();
        setId("factor-pad");
        getStyleClass().add("factor-pad");
        getChildren().addAll(attracting, realAxis, imaginaryAxis, one, marker);
        setClip(clip);
        setMinHeight(HEIGHT);
        setPrefHeight(HEIGHT);
        Tooltip.install(this, new Tooltip("Drag to change A. Simple roots attract inside the disc."));

        setOnMousePressed(event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                requestFocus(); // ends input in a field
                model.beginGesture();
                dragging = true;
                moveTo(event);
            }
        });
        setOnMouseDragged(event -> {
            if (dragging) {
                moveTo(event);
            }
        });
        setOnMouseReleased(event -> {
            if (dragging && event.getButton() == MouseButton.PRIMARY) {
                model.endGesture();
            }
        });
        model.gestureProperty().subscribe((before, active) -> dragging &= active);
        model.stateProperty().subscribe(state -> requestLayout());
    }

    private void moveTo(MouseEvent event) {
        double x = Math.clamp(event.getX(), 0, getWidth());
        double y = Math.clamp(event.getY(), 0, getHeight());
        double up = getHeight() / 2 - y;
        double im = Math.abs(up) <= SNAP ? 0 : up / UNIT;
        rootsModel.setFactor(Numbers.round(1 + (x - getWidth() / 2) / UNIT, 0.1), Numbers.round(im, 0.1));
    }

    @Override
    protected void layoutChildren() {
        double middle = getWidth() / 2; // A = 1
        double axis = getHeight() / 2;
        clip.setWidth(getWidth());
        clip.setHeight(getHeight());
        place(attracting, middle, axis);
        place(one, middle, axis);
        place(realAxis, 0, axis, getWidth(), axis);
        place(imaginaryAxis, middle - UNIT, 0, middle - UNIT, getHeight());

        double x = middle + (rootsModel.factor().re() - 1) * UNIT;
        double y = axis - rootsModel.factor().im() * UNIT;
        double shownX = Math.clamp(x, 0, getWidth());
        double shownY = Math.clamp(y, 0, getHeight());
        place(marker, shownX, shownY);
        marker.pseudoClassStateChanged(OUTSIDE, x != shownX || y != shownY);
    }

    private static <T extends Shape> T styled(T shape, String styleClass) {
        shape.getStyleClass().add(styleClass);
        shape.setManaged(false);
        return shape;
    }

    private static void place(Circle circle, double x, double y) {
        circle.setCenterX(x);
        circle.setCenterY(y);
    }

    private static void place(Line line, double startX, double startY, double endX, double endY) {
        line.setStartX(startX);
        line.setStartY(startY);
        line.setEndX(endX);
        line.setEndY(endY);
    }
}

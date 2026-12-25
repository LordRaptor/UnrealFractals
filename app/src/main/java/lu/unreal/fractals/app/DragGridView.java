package lu.unreal.fractals.app;

import javafx.geometry.Point2D;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.paint.Color;

import java.util.List;

/**
 * Shows the {@link DragGrid} and the position of what is dragged. The lines are drawn only once for each view, and not again with
 * every movement.
 */
final class DragGridView {

    /** Thin light lines with a dark edge on both sides are visible on any picture, whatever its colors. */
    private static final double WIDTH = 1;
    private static final double EDGE_WIDTH = 3;
    private static final double OPACITY = 0.38;
    private static final double EDGE_OPACITY = 0.2;
    private static final double AXIS_OPACITY = 0.75;
    private static final double AXIS_EDGE_OPACITY = 0.4;
    /** From the position to the text. */
    private static final double LABEL_DISTANCE = 18;

    private final Canvas lines = new Canvas();
    private final Label position = new Label();
    /** What the lines are, or null while nothing is shown. */
    private DragGrid grid;
    private double re;
    private double im;
    private boolean isExact;
    private Notation notation;

    DragGridView() {
        lines.setMouseTransparent(true);
        lines.setManaged(false);
        position.setId("drag-position");
        position.getStyleClass().add("root-hint");
        position.setMouseTransparent(true);
        position.setManaged(false);
        hide();
    }

    /** Belongs below the handles. */
    Canvas lines() {
        return lines;
    }

    /** Belongs above the handles. */
    Label position() {
        return position;
    }

    DragGrid grid() {
        return grid;
    }

    /** Has an effect with the next {@link #place}. See {@link PreviewPane#showDragGrid}. */
    void show(double newRe, double newIm, boolean isOnCrossing, Notation newNotation) {
        re = newRe;
        im = newIm;
        isExact = isOnCrossing;
        notation = newNotation;
    }

    void hide() {
        notation = null;
        grid = null;
        lines.setVisible(false);
        lines.setWidth(0); // needs no memory
        position.setVisible(false);
    }

    /** Call this at most once per screen update. */
    void place(CanvasGeometry geometry) {
        if (notation == null) {
            return;
        }
        DragGrid wanted = new DragGrid(geometry, notation);
        if (!wanted.equals(grid)) {
            grid = wanted;
            draw(geometry);
        }
        position.setText(text(geometry.unitsPerPixel()));
        lines.setVisible(true);
        position.setVisible(true);
        position.applyCss();
        position.autosize();
        Point2D place = beside(geometry.x(re), geometry.y(im), position.getWidth(), position.getHeight(), geometry.width(),
                geometry.height());
        position.relocate(place.getX(), place.getY());
    }

    private String text(double resolution) {
        if (notation == Notation.POLAR) {
            PolarPoint point = PolarPoint.of(re, im);
            return isExact ? point.toString() : point.text(resolution);
        }
        return isExact ? Numbers.exact(re, im) : Numbers.complex(re, im, resolution);
    }

    private void draw(CanvasGeometry geometry) {
        lines.setWidth(geometry.width());
        lines.setHeight(geometry.height());
        GraphicsContext graphics = lines.getGraphicsContext2D();
        graphics.clearRect(0, 0, geometry.width(), geometry.height());
        List<DragGrid.Line> all = grid.lines();
        List<DragGrid.Line> axes = all.stream().filter(DragGrid.Line::isAxis).toList();
        List<DragGrid.Line> others = all.stream().filter(line -> !line.isAxis()).toList();
        draw(graphics, others, Color.gray(0, EDGE_OPACITY), EDGE_WIDTH);
        draw(graphics, others, Color.gray(1, OPACITY), WIDTH);
        draw(graphics, axes, Color.gray(0, AXIS_EDGE_OPACITY), EDGE_WIDTH);
        draw(graphics, axes, Color.gray(1, AXIS_OPACITY), WIDTH);
    }

    /** All at once, so that they are not stronger where they cross. */
    private static void draw(GraphicsContext graphics, List<DragGrid.Line> lines, Color color, double width) {
        graphics.setStroke(color);
        graphics.setLineWidth(width);
        graphics.beginPath();
        for (DragGrid.Line line : lines) {
            double[] points = line.points();
            // Between two pixels, a straight line would be wider and fainter than the others.
            boolean isVertical = points.length == 4 && points[0] == points[2];
            boolean isHorizontal = points.length == 4 && points[1] == points[3];
            for (int i = 0; i < points.length; i += 2) {
                double x = isVertical ? middleOfPixel(points[i]) : points[i];
                double y = isHorizontal ? middleOfPixel(points[i + 1]) : points[i + 1];
                if (i == 0) {
                    graphics.moveTo(x, y);
                } else {
                    graphics.lineTo(x, y);
                }
            }
        }
        graphics.stroke();
    }

    private static double middleOfPixel(double position) {
        return Math.floor(position) + 0.5;
    }

    /**
     * The place for a label next to a point: inside the canvas and not over the point, which itself can be outside.
     *
     * @param width of the canvas
     */
    static Point2D beside(double x, double y, double labelWidth, double labelHeight, double width, double height) {
        double lastX = Math.max(0, width - labelWidth);
        double lastY = Math.max(0, height - labelHeight);
        double besideY = Math.clamp(y - labelHeight / 2, 0, lastY);
        if (x + LABEL_DISTANCE <= lastX) {
            return new Point2D(Math.max(0, x + LABEL_DISTANCE), besideY);
        }
        double onLeft = x - LABEL_DISTANCE - labelWidth;
        if (onLeft >= 0) {
            return new Point2D(Math.min(onLeft, lastX), besideY);
        }
        double below = y + LABEL_DISTANCE;
        return new Point2D(Math.clamp(x - labelWidth / 2, 0, lastX),
                Math.clamp(below <= lastY ? below : y - LABEL_DISTANCE - labelHeight, 0, lastY));
    }
}

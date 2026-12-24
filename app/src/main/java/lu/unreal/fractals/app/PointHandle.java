package lu.unreal.fractals.app;

import javafx.scene.Group;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Shape;

import java.util.List;

/**
 * Marks a point of a map. The four lines and the white ring with a dark edge are visible on any background, and tell it from
 * everything in the picture without looking at the colors.
 */
final class PointHandle extends Group {

    private static final double RADIUS = 5.5;
    private static final double HOVERED_RADIUS = 7;
    /** Where the lines begin and end, from the middle. */
    private static final double INNER = 8;
    private static final double OUTER = 14;

    private final Circle edge = styled(new Circle(), "edge");
    private final Circle ring = styled(new Circle(), "ring");
    private final Circle disc = styled(new Circle(), "disc");

    PointHandle(String id) {
        setId(id);
        getStyleClass().add("point-handle");
        setManaged(false);
        setMouseTransparent(true);
        for (String style : List.of("line-edge", "line")) {
            for (int[] direction : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                getChildren().add(styled(new Line(INNER * direction[0], INNER * direction[1],
                        OUTER * direction[0], OUTER * direction[1]), style));
            }
        }
        getChildren().addAll(edge, ring, disc);
        setHovered(false);
    }

    void setHovered(boolean hovered) {
        double radius = hovered ? HOVERED_RADIUS : RADIUS;
        disc.setRadius(radius);
        ring.setRadius(radius + 2);
        edge.setRadius(radius + 3.5);
    }

    /** Puts it where the point is, or hides it if that is outside. */
    void show(CanvasGeometry geometry, double re, double im) {
        double x = geometry.x(re);
        double y = geometry.y(im);
        // Positions far outside could be too large for the graphics card.
        boolean near = x > -OUTER && y > -OUTER && x < geometry.width() + OUTER && y < geometry.height() + OUTER;
        setVisible(near);
        if (near) {
            setLayoutX(x);
            setLayoutY(y);
        }
    }

    private static <S extends Shape> S styled(S shape, String styleClass) {
        shape.getStyleClass().add(styleClass);
        return shape;
    }
}

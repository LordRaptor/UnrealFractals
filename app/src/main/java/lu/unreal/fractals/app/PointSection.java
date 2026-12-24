package lu.unreal.fractals.app;

import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TitledPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

import java.util.List;

import static lu.unreal.fractals.app.Settings.decimalField;

/**
 * The marked point c of a fractal with two sides in the window: its handle, and a section with its value and a small picture of
 * the other side.
 */
final class PointSection implements AutoCloseable {

    /** A value of c that is worth a look. */
    record Known(String name, double re, double im) {
    }

    /**
     * What is called differently for every fractal.
     *
     * @param id          of the section
     * @param pictureOfC  the title above the small picture of c, such as "Julia set of c"
     * @param pictureHint what that small picture is
     * @param handleHint  next to the handle on the map
     * @param known       the title of the menu with the known values
     * @param knownHint   more about them, or an empty text
     */
    record Texts(String id, String pictureOfC, String pictureHint, String handleHint, String known, String knownHint) {
    }

    /** From the middle of the handle to its text. */
    private static final double HINT_DISTANCE = 22;

    private final MarkedPoint point;
    private final PointHandle handle = new PointHandle("point-handle");
    private final Label handleHint = new Label();
    private final Group handles = new Group(handle, handleHint);
    private final OtherSidePicture otherSide;
    private final TitledPane section;

    /** @param max the largest value of a coordinate of c */
    PointSection(MarkedPoint point, UserSettings settings, double max, Texts texts, List<Known> known) {
        this.point = point;
        handles.setManaged(false);
        handleHint.getStyleClass().add("handle-hint");
        handleHint.setManaged(false);
        handleHint.setVisible(false);

        MenuButton knownValues = new MenuButton(texts.known());
        knownValues.setId("known-values");
        knownValues.setMaxWidth(Double.MAX_VALUE);
        if (!texts.knownHint().isEmpty()) {
            knownValues.setTooltip(new Tooltip(texts.knownHint()));
        }
        for (Known value : known) {
            MenuItem item = new MenuItem(value.name() + ": " + Numbers.exact(value.re(), value.im()));
            item.setOnAction(event -> point.moveTo(value.re(), value.im()));
            knownValues.getItems().add(item);
        }
        Label hint = new Label();
        hint.setId("other-side-hint");
        hint.getStyleClass().add("hint");
        hint.setWrapText(true);
        hint.setMinHeight(Region.USE_PREF_SIZE);
        section = Settings.folding(texts.id(), "", settings, fields(max), knownValues);
        otherSide = new OtherSidePicture(point, section.expandedProperty());
        add(otherSide, hint);
        point.explorer().stateProperty().subscribe(state -> {
            boolean map = point.isMapShown();
            section.setText(map ? texts.pictureOfC() : "Parameter c");
            handleHint.setText(map ? texts.handleHint() : "c");
            hint.setText(map ? texts.pictureHint() + " Click it to open it."
                    : "Drag on the map to change c. Turn the wheel to zoom it. Click it to open it.");
        });
    }

    private Node fields(double max) {
        NumberField re = decimalField("c-re", point.explorer(), point::re, value -> point.moveTo(value, point.im()));
        NumberField im = decimalField("c-im", point.explorer(), point::im, value -> point.moveTo(point.re(), value));
        return complexFields("c", re, im, max);
    }

    /** A complex number in one line. */
    static HBox complexFields(String label, NumberField re, NumberField im, double max) {
        for (NumberField field : List.of(re, im)) {
            field.setTooltip(new Tooltip((field == re ? "Real" : "Imaginary") + " part, up to " + Numbers.exact(max)));
            field.setPrefWidth(100);
            HBox.setHgrow(field, Priority.ALWAYS);
        }
        HBox fields = new HBox(new Label(label), re, new Label("+"), im, new Label("i"));
        fields.getStyleClass().add("complex-fields");
        return fields;
    }

    /** Adds something at the end of the section. */
    void add(Node... nodes) {
        ((Pane) section.getContent()).getChildren().addAll(nodes);
    }

    TitledPane section() {
        return section;
    }

    /** The handle and its text. */
    Node handles() {
        return handles;
    }

    void placeHandle(CanvasGeometry geometry) {
        if (!point.isHandleShown()) {
            handle.setVisible(false);
            handleHint.setVisible(false);
            return;
        }
        handle.show(geometry, point.re(), point.im());
        handleHint.autosize();
        double right = handle.getLayoutX() + HINT_DISTANCE;
        boolean fits = right + handleHint.getWidth() <= geometry.width();
        handleHint.relocate(fits ? right : handle.getLayoutX() - HINT_DISTANCE - handleHint.getWidth(),
                handle.getLayoutY() - handleHint.getHeight() / 2);
    }

    void showHovered(boolean hovered) {
        handle.setHovered(hovered);
        handleHint.setVisible(hovered);
    }

    OtherSidePicture otherSide() {
        return otherSide;
    }

    /** Stops calculating for good. */
    @Override
    public void close() {
        otherSide.close();
    }
}

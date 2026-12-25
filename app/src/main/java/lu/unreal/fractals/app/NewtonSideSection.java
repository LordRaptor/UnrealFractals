package lu.unreal.fractals.app;

import javafx.beans.binding.Bindings;
import javafx.scene.control.Label;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/**
 * A section with a small picture of the other side. There is one for the map and one for the Newton fractal, because they have
 * different places in the sidebar and are folded separately. Only one of them is visible.
 */
final class NewtonSideSection implements AutoCloseable {

    private final NewtonModel newton;
    private final UserSettings settings;
    private final boolean onMap;
    private final Label hint = new Label();
    /** Which root the map is about, in words and for the keyboard. */
    private final RootChoice choice;
    private final TitledPane section;
    private final OtherSidePicture picture;

    /** @param onMap whether this is visible on the map, and shows the Newton fractal */
    NewtonSideSection(NewtonModel newton, UserSettings settings, boolean onMap) {
        this.newton = newton;
        this.settings = settings;
        this.onMap = onMap;
        choice = new RootChoice("map-of", null, newton::selectRoot);
        String id = onMap ? "newton-picture" : "newton-map";
        hint.setId(id + "-hint");
        hint.getStyleClass().add("hint");
        hint.setWrapText(true);
        hint.setMinHeight(Region.USE_PREF_SIZE);
        section = Settings.folding(id, "", settings, hint);
        picture = new OtherSidePicture(newton, Bindings.and(section.expandedProperty(), section.visibleProperty()));
        ((Pane) section.getContent()).getChildren().addFirst(picture);
        if (onMap) {
            Label name = new Label("Map of");
            name.setMinWidth(Region.USE_PREF_SIZE);
            HBox line = new HBox(name, choice);
            line.getStyleClass().add("complex-fields");
            HBox.setHgrow(choice, Priority.ALWAYS);
            ((Pane) section.getContent()).getChildren().addFirst(line);
        }
        newton.explorer().stateProperty().subscribe(state -> update());
        newton.explorer().selectedPartProperty().subscribe(selected -> update());
        settings.notationProperty().subscribe(notation -> update());
    }

    private void update() {
        Settings.show(section, newton.isMapShown() == onMap);
        if (onMap) {
            choice.show(newton.roots(), newton.linkedRoot(), settings.notation());
            section.setText("Newton fractal of this position");
            hint.setText("Drag the selected root in the map to change it, or double-click a point to open its Newton fractal.");
        } else {
            int number = newton.linkedNumber();
            section.setText(number == 0 ? "Map of a root" : "Map of root " + number);
            hint.setText(!newton.content().isMapDefined() ? "The map of a root needs at least 3 roots."
                    : "Drag on the map to move root " + number + ". Turn the wheel to zoom it. Click it to open it. "
                    + "It is about the selected root.");
        }
    }

    TitledPane section() {
        return section;
    }

    OtherSidePicture picture() {
        return picture;
    }

    /** Stops calculating for good. */
    @Override
    public void close() {
        picture.close();
    }
}

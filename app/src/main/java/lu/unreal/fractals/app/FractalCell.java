package lu.unreal.fractals.app;

import javafx.beans.binding.Bindings;
import javafx.beans.binding.ObjectBinding;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

import java.util.List;

/** A fractal in the open list of the chooser, with the name of its file and a star for unsaved changes. */
final class FractalCell extends ListCell<FractalModule> {

    private final HBox content;
    /** Null for an empty cell. This does not keep the cell alive when the list is gone. */
    private final ObjectBinding<SceneFile> scene;
    private final Tooltip path = new Tooltip();

    FractalCell(ReadOnlyObjectProperty<List<SceneFile>> files) {
        scene = Bindings.createObjectBinding(() -> files.get().stream().filter(file -> file.module().equals(getItem()))
                .findFirst().orElse(null), files, itemProperty());
        Label fractal = new Label();
        fractal.setMinWidth(Region.USE_PREF_SIZE);
        Label mark = new Label();
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        content = new HBox(fractal, space, mark);
        content.getStyleClass().add("content");
        getStyleClass().add("fractal-cell");
        setPrefWidth(0); // as wide as the list, so that a long name does not make that wider
        scene.subscribe(now -> {
            fractal.setText(now == null ? "" : now.fractal());
            mark.setText(now == null ? "" : now.mark());
            setGraphic(now == null ? null : content);
            setAccessibleText(now == null ? "" : now.fractal() + " " + now.mark());
            if (now != null && now.file() != null) {
                path.setText(now.file().toString());
                setTooltip(path);
            } else {
                setTooltip(null);
            }
        });
    }
}

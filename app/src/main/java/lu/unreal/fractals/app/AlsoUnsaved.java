package lu.unreal.fractals.app;

import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;

import java.util.List;
import java.util.function.Consumer;

/** Names the fractals with unsaved changes that are not shown now. There only is such a line if there are any. */
final class AlsoUnsaved extends FlowPane {

    private final ExplorerModel model;
    private final ReadOnlyObjectProperty<List<SceneFile>> files;
    private final Consumer<FractalModule> show;
    private List<SceneFile> named;

    /** @param show shows a fractal whose name was clicked */
    AlsoUnsaved(ExplorerModel model, ReadOnlyObjectProperty<List<SceneFile>> files, Consumer<FractalModule> show) {
        this.model = model;
        this.files = files;
        this.show = show;
        setId("also-unsaved");
        getStyleClass().add("also-unsaved");
        files.subscribe(now -> update());
        model.stateProperty().subscribe(state -> update());
    }

    private void update() {
        List<SceneFile> others = files.get().stream()
                .filter(scene -> scene.isUnsaved() && !scene.module().equals(model.module())).toList();
        if (others.equals(named)) {
            return;
        }
        named = others;
        Label text = new Label("Also unsaved:");
        text.getStyleClass().add("hint");
        getChildren().setAll(text);
        for (SceneFile scene : others) {
            Hyperlink link = new Hyperlink(scene.fractal());
            link.setId("unsaved-" + scene.id());
            link.setTooltip(new Tooltip("Show " + scene.description()));
            link.setOnAction(event -> show.accept(scene.module()));
            getChildren().add(link);
        }
        Settings.show(this, !others.isEmpty());
    }
}

package lu.unreal.fractals.app;

import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import lu.unreal.fractals.fractal.Fractal;

import java.util.List;

/** Chooses which side of a fractal is shown, if it has several. */
final class SideSwitch extends HBox {

    private final ExplorerModel model;
    /** The one that the buttons are for. */
    private FractalModule module;

    SideSwitch(ExplorerModel model) {
        this.model = model;
        setId("side-switch");
        getStyleClass().add("side-switch");
        model.stateProperty().subscribe(state -> update());
    }

    private void update() {
        if (!model.module().equals(module)) {
            module = model.module();
            List<Fractal<?>> sides = module.sideNames().isEmpty() ? List.of() : module.fractals();
            getChildren().clear();
            for (int i = 0; i < sides.size(); i++) {
                getChildren().add(button(sides.get(i), module.sideNames().get(i)));
            }
            Settings.show(this, !sides.isEmpty());
        }
        getChildren().forEach(button -> ((ToggleButton) button).setSelected(isShown((Fractal<?>) button.getUserData())));
    }

    private ToggleButton button(Fractal<?> side, String name) {
        ToggleButton button = new ToggleButton(name);
        button.setId("side-" + side.id());
        button.setUserData(side);
        button.setPrefWidth(100); // all the same, whatever their text
        button.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(button, Priority.ALWAYS);
        button.setOnAction(event -> {
            if (!isShown(side)) {
                model.showOtherSide(model.content());
            }
            update(); // the button of the side being shown stays pressed
        });
        return button;
    }

    private boolean isShown(Fractal<?> side) {
        return side.equals(model.state().definition().fractal());
    }
}

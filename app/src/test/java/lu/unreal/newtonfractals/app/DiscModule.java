package lu.unreal.newtonfractals.app;

import javafx.scene.control.MenuItem;
import javafx.scene.control.TitledPane;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.shape.Circle;
import lu.unreal.newtonfractals.app.DiscFractal.Disc;
import lu.unreal.newtonfractals.app.ExplorerModel.Limit;
import lu.unreal.newtonfractals.fractal.Fractal;
import lu.unreal.newtonfractals.fractal.FractalDefinition;

import java.util.List;

/** Shows that another fractal, with a content, controls and a handle of its own, needs no change to any shared class. */
final class DiscModule implements FractalModule {

    static final FractalModules ONLY_DISCS = new FractalModules(List.of(new DiscModule()));
    static final Limit TOO_LARGE = new Limit("The disc is too large");

    record Content(Disc disc) implements FractalContent {

        @Override
        public FractalDefinition<Disc> definition() {
            return new FractalDefinition<>(DiscFractal.INSTANCE, disc);
        }

        @Override
        public String whyEmpty() {
            return disc.radius() == 0 ? "The disc has no size." : "";
        }

        @Override
        public String summary() {
            return "Radius " + disc.radius();
        }
    }

    @Override
    public List<Fractal<?>> fractals() {
        return List.of(DiscFractal.INSTANCE);
    }

    @Override
    public FractalContent start() {
        return new Content(new Disc(0, 0, 2));
    }

    @Override
    public FractalContent read(FractalDefinition<?> definition, List<Integer> partColors) {
        return new Content((Disc) definition.parameters());
    }

    @Override
    public FractalControls createControls(ExplorerModel model, UserSettings settings) {
        return new Controls(model, settings);
    }

    /** One handle in the middle of the disc, and a field for its radius. */
    private record Controls(ExplorerModel model, UserSettings settings, Circle handle, Pane handles)
            implements FractalControls {

        Controls(ExplorerModel model, UserSettings settings) {
            this(model, settings, new Circle(8), new Pane());
            handle.setId("disc-handle");
            handle.setManaged(false);
            handles.setMouseTransparent(true);
            handles.getChildren().add(handle);
        }

        private Disc disc() {
            return ((Content) model.content()).disc();
        }

        private boolean setRadius(double radius) {
            if (radius < 0) {
                return false;
            }
            if (radius > 100) {
                return model.refuse(TOO_LARGE);
            }
            model.changeContent(new Content(new Disc(disc().re(), disc().im(), radius)));
            return true;
        }

        @Override
        public List<TitledPane> sections() {
            return List.of(Settings.folding("disc", "Disc", settings, Settings.rows(Settings.row("Radius",
                    Settings.decimalField("radius", model, () -> disc().radius(), this::setRadius)))));
        }

        @Override
        public void placeHandles(CanvasGeometry geometry) {
            handle.setCenterX(geometry.x(disc().re()));
            handle.setCenterY(geometry.y(disc().im()));
        }

        /** A press near the handle begins a drag, as long as the model does not end it. */
        @Override
        public void install(PreviewPane pane) {
            boolean[] dragging = {false};
            model.gestureProperty().subscribe((before, active) -> dragging[0] &= active);
            pane.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
                if (Math.hypot(event.getX() - handle.getCenterX(), event.getY() - handle.getCenterY()) < 8) {
                    event.consume();
                    model.beginGesture();
                    dragging[0] = true;
                }
            });
            pane.addEventFilter(MouseEvent.MOUSE_DRAGGED, event -> {
                if (dragging[0]) {
                    event.consume();
                    CanvasGeometry geometry = model.geometry();
                    model.changeContent(new Content(new Disc(geometry.roundedRe(event.getX()),
                            geometry.roundedIm(event.getY()), disc().radius())));
                }
            });
            pane.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> {
                if (dragging[0]) {
                    event.consume();
                    model.endGesture();
                }
            });
        }

        @Override
        public String hint() {
            return disc().radius() == 0 ? "Type a radius" : "";
        }

        @Override
        public List<MenuItem> editItems() {
            return List.of(MainMenu.item("Double the radius", null, () -> setRadius(2 * disc().radius())));
        }

        @Override
        public void deleteSelected() {
            setRadius(0);
        }

        @Override
        public List<InputHelp> help() {
            return List.of(new InputHelp("Move the disc", "Drag its middle"));
        }
    }
}

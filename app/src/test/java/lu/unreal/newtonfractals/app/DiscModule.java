package lu.unreal.newtonfractals.app;

import javafx.event.EventHandler;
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

    static final DiscModule INSTANCE = new DiscModule();
    static final FractalModules ONLY_DISCS = new FractalModules(List.of(INSTANCE));
    static final FractalModules WITH_NEWTON = new FractalModules(List.of(NewtonModule.INSTANCE, INSTANCE));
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
    public String displayName() {
        return "Disc";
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
        return new Controls(new Model(this, model), settings);
    }

    /** What the controls see, also while another fractal is shown. */
    private record Model(DiscModule module, ExplorerModel explorer) {

        Disc disc() {
            return ((Content) explorer.stateOf(module).design().content()).disc();
        }
    }

    /** One handle in the middle of the disc, and a field for its radius. */
    private static final class Controls implements FractalControls {

        private final Model discs;
        private final ExplorerModel model;
        private final Circle handle = new Circle(8);
        private final Pane handles = new Pane(handle);
        private final List<TitledPane> sections;
        private final List<MenuItem> editItems;

        Controls(Model discs, UserSettings settings) {
            this.discs = discs;
            model = discs.explorer();
            handle.setId("disc-handle");
            handle.setManaged(false);
            handles.setMouseTransparent(true);
            sections = List.of(Settings.folding("disc", "Disc", settings, Settings.rows(Settings.row("Radius",
                    Settings.decimalField("radius", model, () -> disc().radius(), this::setRadius)))));
            editItems = List.of(MainMenu.item("Double the radius", null, () -> setRadius(2 * disc().radius())));
        }

        private Disc disc() {
            return discs.disc();
        }

        @Override
        public Pane handles() {
            return handles;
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
            return sections;
        }

        @Override
        public void placeHandles(CanvasGeometry geometry) {
            handle.setCenterX(geometry.x(disc().re()));
            handle.setCenterY(geometry.y(disc().im()));
        }

        /** A press near the handle begins a drag, as long as the model does not end it. */
        @Override
        public EventHandler<MouseEvent> mouseHandler(PreviewPane pane) {
            boolean[] dragging = {false};
            model.gestureProperty().subscribe((before, active) -> dragging[0] &= active);
            return event -> {
                if (event.getEventType() == MouseEvent.MOUSE_PRESSED
                        && Math.hypot(event.getX() - handle.getCenterX(), event.getY() - handle.getCenterY()) < 8) {
                    event.consume();
                    model.beginGesture();
                    dragging[0] = true;
                } else if (event.getEventType() == MouseEvent.MOUSE_DRAGGED && dragging[0]) {
                    event.consume();
                    CanvasGeometry geometry = model.geometry();
                    model.changeContent(new Content(new Disc(geometry.roundedRe(event.getX()),
                            geometry.roundedIm(event.getY()), disc().radius())));
                } else if (event.getEventType() == MouseEvent.MOUSE_RELEASED && dragging[0]) {
                    event.consume();
                    model.endGesture();
                }
            };
        }

        @Override
        public String hint() {
            return disc().radius() == 0 ? "Type a radius" : "";
        }

        @Override
        public List<MenuItem> editItems() {
            return editItems;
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

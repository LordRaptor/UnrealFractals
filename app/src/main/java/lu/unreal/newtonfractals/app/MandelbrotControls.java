package lu.unreal.newtonfractals.app;

import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.control.TitledPane;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;

import java.util.List;

/** The Mandelbrot set only needs what all fractals have: the view and the colors. */
final class MandelbrotControls implements FractalControls {

    private final Pane handles = new Pane();

    @Override
    public List<TitledPane> sections() {
        return List.of();
    }

    @Override
    public Node handles() {
        return handles;
    }

    @Override
    public void placeHandles(CanvasGeometry geometry) {
    }

    @Override
    public EventHandler<MouseEvent> mouseHandler(PreviewPane pane) {
        return event -> { };
    }

    @Override
    public List<InputHelp> help() {
        return List.of(new InputHelp("Change a color of the palette", "Click it"),
                new InputHelp("Add or remove a color anywhere", "Right-click a color of the palette"));
    }
}

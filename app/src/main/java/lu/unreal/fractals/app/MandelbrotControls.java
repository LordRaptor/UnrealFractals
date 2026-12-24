package lu.unreal.fractals.app;

import javafx.event.EventHandler;
import javafx.scene.Cursor;
import javafx.scene.control.TitledPane;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import lu.unreal.fractals.app.PointSection.Known;
import lu.unreal.fractals.fractal.mandelbrot.JuliaFractal;

import java.util.List;

/** The point c in the window: its handle on the Mandelbrot set, and a section with a small picture of the other side. */
final class MandelbrotControls implements FractalControls {

    /** Values of c with a well-known Julia set. */
    static final List<Known> KNOWN = List.of(new Known("Spirals", -0.8, 0.156), new Known("Rabbit", -0.1226, 0.7449),
            new Known("Basilica", -1, 0), new Known("San Marco", -0.75, 0), new Known("Siegel disc", -0.390541, -0.586788),
            new Known("Dendrite", 0, 1));

    private static final PointSection.Texts TEXTS = new PointSection.Texts("parameter-c", "Julia set of c",
            "The Julia set of the marked point.", "c: double-click to open its Julia set", "Well-known values", "");

    private final MandelbrotModel model;
    private final PointSection c;
    private final Pane handles;
    /** Null until it is needed. */
    private PointMouseHandler mouse;

    MandelbrotControls(MandelbrotModel model, UserSettings settings) {
        this.model = model;
        c = new PointSection(model, settings, JuliaFractal.MAX_PARAMETER, TEXTS, KNOWN);
        handles = new Pane(c.handles());
        handles.setMouseTransparent(true);
    }

    @Override
    public List<TitledPane> sections() {
        return List.of(c.section());
    }

    @Override
    public Pane handles() {
        return handles;
    }

    @Override
    public void placeHandles(CanvasGeometry geometry) {
        c.placeHandle(geometry);
    }

    @Override
    public EventHandler<MouseEvent> mouseHandler(PreviewPane pane) {
        mouse = new PointMouseHandler(pane, model, c::showHovered, PlaceTest.NEVER);
        return mouse;
    }

    @Override
    public Cursor cursor() {
        return mouse == null ? null : mouse.cursor();
    }

    @Override
    public List<InputHelp> help() {
        return List.of(new InputHelp("Change c", "Drag its handle, or drag on the small Mandelbrot set"),
                new InputHelp("Open the Julia set of a point", "Double-click the point"),
                new InputHelp("Change to the other side", "Click its small picture"),
                new InputHelp("Zoom the small Mandelbrot set", "Turn the mouse wheel over it"),
                new InputHelp("Change a color of the palette", "Click it"),
                new InputHelp("Add or remove a color anywhere", "Right-click a color of the palette"));
    }

    OtherSidePicture otherSide() {
        return c.otherSide();
    }

    @Override
    public void close() {
        c.close();
    }
}

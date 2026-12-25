package lu.unreal.fractals.app;

import javafx.event.Event;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.MenuButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TitledPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.input.ScrollEvent;
import lu.unreal.fractals.app.Dialogs.UnsavedChanges;
import lu.unreal.fractals.engine.PreviewFrame;
import lu.unreal.fractals.engine.PreviewRequest;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.mandelbrot.JuliaFractal;
import lu.unreal.fractals.fractal.mandelbrot.JuliaFractal.Parameter;
import lu.unreal.fractals.fractal.mandelbrot.MandelbrotFractal;
import lu.unreal.fractals.scene.ImageSize;
import lu.unreal.fractals.scene.Quality;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The link between the Mandelbrot set and its Julia sets in the window, in both directions. */
class JuliaWindowTest extends WindowTest {

    private final MandelbrotModel c = new MandelbrotModel(model);

    JuliaWindowTest() {
        super(new ExplorerModel(FractalModules.OF_THE_APP, MandelbrotContent.START, System::nanoTime));
    }

    private OtherSidePicture small() {
        return ((MandelbrotControls) view.controls()).otherSide();
    }

    private void waitForSmallPicture() throws Exception {
        Fx.waitFor("the small picture is final", () -> {
            layout();
            return small().isFinal();
        });
    }

    private double x() {
        return model.geometry().x(c.re());
    }

    private double y() {
        return model.geometry().y(c.im());
    }

    private void wheelOverSmall(double x, double y, double distance) {
        wheelOverSmall(x, y, distance, false);
    }

    private void wheelOverSmall(double x, double y, double distance, boolean inertia) {
        Point2D scene = small().localToScene(x, y);
        Event.fireEvent(small(), new ScrollEvent(ScrollEvent.SCROLL, scene.getX(), scene.getY(), 0, 0, false, false, false,
                false, false, inertia, 0, distance, 0, distance, ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0,
                new PickResult(view.scene().getRoot(), scene.getX(), scene.getY())));
    }

    /** Whether the values of a picture were calculated for this c. */
    private static boolean showsJuliaSet(PaintedFrame frame, double re, double im) {
        return frame.source().definition().equals(JuliaFractal.of(new Parameter(re, im)));
    }

    @Test
    void draggingTheHandleOnlyChangesTheSmallPicture() throws Exception {
        waitForSmallPicture();
        PreviewFrame map = view.preview().calculatedFrame();
        PreviewRequest request = model.previewRequestProperty().get();
        PaintedFrame before = small().preview().frameProperty().get();
        assertTrue(showsJuliaSet(before, -0.8, 0.156));
        Fx.run(() -> {
            double x = x();
            double y = y();
            drag(pane, x + 6, y, x + 60, y + 10, x + 106, y - 50);
            assertEquals(x + 100, x(), 0.6, "it is held where it was grabbed");
            assertEquals(y - 50, y(), 0.6);
            assertEquals(MandelbrotFractal.INSTANCE.startViewport(), model.viewport());
            assertEquals(Numbers.exact(c.re()), text("#c-re"));
            assertEquals(model.content().status(), text("#fractal-state"));
            layout();
            assertEquals(x(), find("#point-handle", Node.class).getLayoutX());
        });
        waitForSmallPicture();
        Fx.run(() -> {
            assertTrue(showsJuliaSet(small().preview().frameProperty().get(), c.re(), c.im()));
            assertEquals(request, model.previewRequestProperty().get());
            assertSame(map, view.preview().calculatedFrame());
            press(pane, KeyCode.Z, true, false);
            assertEquals(MandelbrotContent.START, model.content(), "one step");
            assertFalse(model.canUndoProperty().get());
        });
    }

    @Test
    void theHandleSaysWhatItIsForWhileThePointerIsOverIt() throws Exception {
        Fx.run(() -> {
            layout();
            Node hint = find(".handle-hint", Node.class);
            assertFalse(hint.isVisible());
            mouse(pane, MouseEvent.MOUSE_MOVED, x() + 5, y(), 0, false, true);
            assertTrue(hint.isVisible());
            mouse(pane, MouseEvent.MOUSE_MOVED, x() + 50, y(), 0, false, true);
            assertFalse(hint.isVisible());
            assertNull(pane.getCursor());
            model.handlesVisibleProperty().set(false);
            mouse(pane, MouseEvent.MOUSE_MOVED, x(), y(), 0, false, true);
            assertFalse(hint.isVisible());
            Viewport before = model.viewport();
            drag(pane, x(), y(), x() + 40, y());
            assertNotEquals(before, model.viewport(), "a handle that cannot be seen cannot be grabbed");
            assertEquals(MandelbrotContent.START.c(), c.content().c());
        });
    }

    @Test
    void theStatusBarSaysWhatIsUnderThePointer() throws Exception {
        waitForFinalPicture();
        Fx.run(() -> {
            CanvasGeometry geometry = model.geometry();
            mouse(pane, MouseEvent.MOUSE_MOVED, geometry.x(0), geometry.y(0), 0, false, true);
            assertEquals("inside", text("#pointer-result"));
            mouse(pane, MouseEvent.MOUSE_MOVED, geometry.x(0.5), geometry.y(1), 0, false, true);
            assertTrue(text("#pointer-result").matches("[1-9]\\d* iterations"), text("#pointer-result"));
        });
    }

    @Test
    void aDoubleClickOpensTheJuliaSetOfThatPlace() throws Exception {
        Fx.run(() -> {
            double x = model.geometry().x(-1);
            double y = model.geometry().y(0);
            doubleClick(x, y);
            assertFalse(c.isMapShown());
            assertEquals(-1, c.re(), 0.004);
            assertEquals(0, c.im(), 0.004);
            assertEquals(JuliaFractal.INSTANCE.startViewport(), model.viewport());
            layout();
            assertEquals("Parameter c", find("#section-parameter-c", TitledPane.class).getText());
            assertFalse(find("#point-handle", Node.class).isVisible());
            assertTrue(find("#small-point-handle", Node.class).isVisible());
            Parameter opened = c.content().c();
            doubleClick(200, 200);
            assertFalse(c.isMapShown());
            assertEquals(opened, c.content().c(), "there are no points to choose here");
        });
        waitForFinalPicture();
        waitForSmallPicture();
        Fx.run(() -> {
            assertTrue(showsJuliaSet(view.preview().frameProperty().get(), c.re(), c.im()));
            assertEquals(MandelbrotFractal.DEFINITION, small().preview().frameProperty().get().source().definition());
            press(pane, KeyCode.Z, true, false);
            assertEquals(MandelbrotContent.START, model.content(), "one step");
        });
        waitForFinalPicture();
    }

    @Test
    void aDoubleClickOnTheHandleKeepsThePoint() throws Exception {
        Fx.run(() -> {
            doubleClick(x() + 7, y());
            assertFalse(c.isMapShown());
            assertEquals(MandelbrotContent.START.c(), c.content().c());
        });
    }

    @Test
    void draggingOnTheSmallMapChangesTheLargePicture() throws Exception {
        Fx.run(c::showOtherSide);
        waitForFinalPicture();
        waitForSmallPicture();
        PreviewRequest map = Fx.call(() -> small().requested());
        Fx.run(() -> {
            CanvasGeometry geometry = new CanvasGeometry(c.otherSide().viewport(), AspectRatio.MATCH_WINDOW,
                    small().getWidth(), small().getHeight(), 1);
            double x = geometry.x(-1.2);
            double y = geometry.y(0.3);
            drag(small(), 30, 30, 50, 60, x, y);
            assertEquals(-1.2, c.re(), 0.02);
            assertEquals(0.3, c.im(), 0.02);
            layout();
            Node handle = find("#small-point-handle", Node.class);
            assertEquals(x, handle.getLayoutX(), 1);
            assertEquals(y, handle.getLayoutY(), 1);
            drag(small(), x + 5, y, x + 5, y - 20);
            assertEquals(-1.2, c.re(), 0.02, "held where it was grabbed");
            drag(small(), x, y - 20, -500, 5000);
            assertEquals(geometry.re(0), c.re(), 0.02, "it stays on the map");
            assertEquals(geometry.im(geometry.height()), c.im(), 0.02);
        });
        waitForFinalPicture();
        Fx.run(() -> {
            layout();
            assertTrue(showsJuliaSet(view.preview().frameProperty().get(), c.re(), c.im()));
            assertEquals(map, small().requested(), "the map stays as it is");
            for (int i = 0; i < 3; i++) {
                press(pane, KeyCode.Z, true, false);
            }
            assertEquals(MandelbrotContent.START.c(), c.content().c());
            assertFalse(c.isMapShown());
        });
        waitForFinalPicture();
    }

    @Test
    void aClickOnTheSmallPictureOpensIt() throws Exception {
        Fx.run(() -> {
            layout();
            mouse(small(), MouseEvent.MOUSE_PRESSED, 40, 40, 1, false, true);
            mouse(small(), MouseEvent.MOUSE_RELEASED, 40, 40, 1, false, true);
            assertFalse(c.isMapShown());
            layout();
            mouse(small(), MouseEvent.MOUSE_PRESSED, 40, 40, 1, false, true);
            mouse(small(), MouseEvent.MOUSE_RELEASED, 40, 40, 1, false, true);
            assertTrue(c.isMapShown());
            assertEquals(MandelbrotContent.START, model.content(), "the point was not moved");
            layout();
            drag(small(), 40, 40, 60, 60);
            assertEquals(MandelbrotContent.START, model.content(), "a Julia set has no points to choose");
        });
    }

    @Test
    void theWheelZoomsTheSmallMap() throws Exception {
        Fx.run(() -> {
            layout();
            aimAtSmall(100, 50);
            wheelOverSmall(100, 50, 120);
            assertEquals(MandelbrotContent.START, model.content(), "only the map can be zoomed");
            c.showOtherSide();
            find("#sections", ScrollPane.class).setVvalue(0);
            layout();
            aimAtSmall(100, 50);
            Viewport before = c.otherSide().viewport();
            CanvasGeometry geometry = new CanvasGeometry(before, AspectRatio.MATCH_WINDOW, small().getWidth(),
                    small().getHeight(), 1);
            for (int i = 0; i < 4; i++) {
                wheelOverSmall(100, 50, 40);
            }
            Viewport zoomed = c.otherSide().viewport();
            assertEquals(before.height() / Math.pow(1.2, 4), zoomed.height(), 1e-9);
            assertEquals(geometry.re(100), geometry.withViewport(zoomed).re(100), 1e-9);
            assertEquals(JuliaFractal.INSTANCE.startViewport(), model.viewport());
            press(pane, KeyCode.Z, true, false);
            assertEquals(before, c.otherSide().viewport(), "one step");
            for (int i = 0; i < 400; i++) {
                wheelOverSmall(100, 50, 40);
            }
            assertEquals(ExplorerModel.Limit.PRECISION, model.limitProperty().get());
            c.showOtherSide();
            assertTrue(model.viewport().height() < 1e-9, "the same map");
        });
        waitForFinalPicture();
    }

    /** Moves the mouse over the small picture to this place. */
    private void aimAtSmall(double x, double y) {
        mouse(small(), MouseEvent.MOUSE_ENTERED, x - 20, y, 0, false, true);
        mouse(small(), MouseEvent.MOUSE_MOVED, x, y, 0, false, true);
    }

    /** Scrolling moves the map under the resting pointer. That must neither stop the scrolling nor zoom the map. */
    @Test
    void scrollingTheSidebarDoesNotZoomTheMapThatComesUnderThePointer() throws Exception {
        Fx.run(() -> {
            c.showOtherSide();
            c.moveTo(-1, 0);
            model.undo();
            layout();
            ScrollPane sidebar = find("#sections", ScrollPane.class);
            aimAtSmall(100, 100);
            sidebar.setVvalue(0.1);
            layout();
            Viewport map = c.otherSide().viewport();
            Point2D resting = small().localToScene(100, 100);
            for (int i = 0; i < 3; i++) {
                double before = sidebar.getVvalue();
                Point2D here = small().sceneToLocal(resting);
                mouse(small(), MouseEvent.MOUSE_ENTERED, here.getX(), here.getY(), 0, false, true);
                mouse(small(), MouseEvent.MOUSE_MOVED, here.getX() + 1, here.getY(), 0, false, true);
                wheelOverSmall(here.getX(), here.getY(), -10);
                layout();
                assertTrue(sidebar.getVvalue() > before, "it goes on scrolling, also if the hand is not quite steady");
            }
            assertEquals(map, c.otherSide().viewport());
            assertTrue(model.canRedoProperty().get());

            aimAtSmall(100, 100);
            wheelOverSmall(100, 100, -10, true);
            layout();
            assertEquals(map, c.otherSide().viewport(), "this scrolling has begun elsewhere and only runs out");
            sidebar.setVvalue(0.1);
            layout();
            aimAtSmall(100, 100);
            double before = sidebar.getVvalue();
            wheelOverSmall(100, 100, 40);
            Viewport zoomed = c.otherSide().viewport();
            assertTrue(zoomed.height() < map.height());
            wheelOverSmall(100, 100, 40, true);
            assertTrue(c.otherSide().viewport().height() < zoomed.height(), "this has begun here");
            assertEquals(before, sidebar.getVvalue());
        });
    }

    @Test
    void aDoubleClickOnTheSmallPictureOpensItOnlyOnce() throws Exception {
        Fx.run(() -> {
            layout();
            for (int clicks = 1; clicks <= 3; clicks++) {
                mouse(small(), MouseEvent.MOUSE_PRESSED, 40, 40, clicks, false, true);
                mouse(small(), MouseEvent.MOUSE_RELEASED, 40, 40, clicks, false, true);
            }
            assertFalse(c.isMapShown());
            model.undo();
            assertTrue(c.isMapShown());
            assertFalse(model.canUndoProperty().get());
        });
    }

    /** The end can come from elsewhere, for example when a dialog opens. What the mouse does after that is not for c. */
    @Test
    void anInterruptedDragOfTheHandleLeavesThePointThere() throws Exception {
        Fx.run(() -> {
            double x = x();
            double y = y();
            mouse(pane, MouseEvent.MOUSE_PRESSED, x, y, 1, false, true);
            mouse(pane, MouseEvent.MOUSE_DRAGGED, x + 40, y, 1, false, false);
            MandelbrotContent then = c.content();
            assertNotEquals(MandelbrotContent.START, then);
            model.endGesture();
            mouse(pane, MouseEvent.MOUSE_DRAGGED, x + 90, y + 50, 1, false, false);
            mouse(pane, MouseEvent.MOUSE_RELEASED, x + 90, y + 50, 1, false, false);
            assertEquals(then, c.content());
            assertEquals(MandelbrotFractal.INSTANCE.startViewport(), model.viewport());
        });
    }

    @Test
    void anInterruptedDragOnTheSmallMapLeavesThePointThere() throws Exception {
        Fx.run(() -> {
            c.showOtherSide();
            layout();
            MandelbrotContent before = c.content();
            mouse(small(), MouseEvent.MOUSE_PRESSED, 30, 30, 1, false, true);
            mouse(small(), MouseEvent.MOUSE_DRAGGED, 50, 60, 1, false, false);
            MandelbrotContent then = c.content();
            assertNotEquals(before, then);
            model.endGesture();
            mouse(small(), MouseEvent.MOUSE_DRAGGED, 90, 90, 1, false, false);
            mouse(small(), MouseEvent.MOUSE_RELEASED, 90, 90, 1, false, false);
            assertEquals(then, c.content());

            mouse(small(), MouseEvent.MOUSE_PRESSED, 30, 30, 1, false, true);
            model.endGesture();
            mouse(small(), MouseEvent.MOUSE_RELEASED, 30, 30, 1, false, true);
            assertEquals(then, c.content(), "not a click either");
        });
    }

    /** The pointer rests while the handle comes and goes. */
    @Test
    void theHandleOnlyLooksHoveredWhileItIsUnderThePointer() throws Exception {
        Fx.run(() -> {
            layout();
            Node hint = find(".handle-hint", Node.class);
            double x = x();
            double y = y();
            drag(pane, x, y, x + 40, y, x + 80, y);
            assertTrue(hint.isVisible());
            press(pane, KeyCode.Z, true, false);
            assertFalse(hint.isVisible(), "it is back where it was");
            assertNull(pane.getCursor());
            press(pane, KeyCode.Y, true, false);
            assertTrue(hint.isVisible());
            assertNotNull(pane.getCursor());
            model.setViewport(new Viewport(0, 0, 1));
            assertFalse(hint.isVisible(), "another view");
            model.undo();
            assertTrue(hint.isVisible());
            c.showOtherSide();
            assertFalse(hint.isVisible(), "the other side");
            assertNull(pane.getCursor());
            layout();
            assertFalse(hint.isVisible());
            c.showOtherSide();
            assertTrue(hint.isVisible());
            chooseFractal(NewtonModule.INSTANCE);
            assertNull(pane.getCursor());
            chooseFractal(MandelbrotModule.INSTANCE);
            assertTrue(hint.isVisible());
        });
    }

    @Test
    void fieldsAndWellKnownValuesChangeThePoint() throws Exception {
        Fx.run(() -> {
            layout();
            field("c-re").requestFocus();
            field("c-re").setText("-1.25");
            field("c-im").requestFocus();
            field("c-im").setText("0.02");
            assertEquals(new Parameter(-1.25, 0.02), c.content().c());
            field("c-im").setText("2000");
            assertTrue(has(field("c-im"), "invalid"));
            assertEquals(new Parameter(-1.25, 0.02), c.content().c());
            press(field("c-im"), KeyCode.ESCAPE);
            assertEquals("0.02", text("#c-im"));
            MenuButton known = find("#known-values", MenuButton.class);
            for (int i = 0; i < known.getItems().size(); i++) {
                known.getItems().get(i).fire();
                PointSection.Known value = MandelbrotControls.KNOWN.get(i);
                assertEquals(new Parameter(value.re(), value.im()), c.content().c());
            }
            assertEquals("Dendrite: 0 + 1i", known.getItems().getLast().getText());
            assertTrue(c.isMapShown());
        });
    }

    @Test
    void theButtonsChangeTheSide() throws Exception {
        Fx.run(() -> {
            layout();
            ToggleButton map = find("#side-mandelbrot", ToggleButton.class);
            ToggleButton julia = find("#side-julia", ToggleButton.class);
            assertTrue(map.isSelected());
            map.fire();
            assertTrue(map.isSelected(), "a second click changes nothing");
            assertTrue(c.isMapShown());
            julia.fire();
            assertFalse(c.isMapShown());
            assertTrue(julia.isSelected());
            assertFalse(map.isSelected());
            press(pane, KeyCode.Z, true, false);
            assertTrue(map.isSelected());
            assertFalse(julia.isSelected());
            chooseFractal(NewtonModule.INSTANCE);
            assertTrue(find("#side-newton", ToggleButton.class).isSelected());
            assertFalse(find("#side-newton-map", ToggleButton.class).isSelected());
            assertNull(view.scene().lookup("#side-julia"));
            assertFalse(find("#fractal-state", Node.class).isVisible());
            chooseFractal(MandelbrotModule.INSTANCE);
            assertTrue(find("#side-mandelbrot", ToggleButton.class).isSelected());
        });
        waitForFinalPicture();
    }

    @SuppressWarnings("unchecked")
    private void chooseFractal(FractalModule module) {
        ((ComboBox<FractalModule>) find("#fractal", ComboBox.class)).setValue(module);
        layout();
    }

    @Test
    void theSmallPictureRestsWhileItCannotBeSeen() throws Exception {
        waitForSmallPicture();
        Fx.run(() -> {
            TitledPane section = find("#section-parameter-c", TitledPane.class);
            LivePreview preview = small().preview();
            PreviewFrame last = preview.calculatedFrame();
            section.setExpanded(false);
            c.moveTo(-1, 0);
            layout();
            assertNull(small().requested());
            assertSame(last, preview.calculatedFrame());
            section.setExpanded(true);
            layout();
            assertNotNull(small().requested());
            assertSame(preview, small().preview());
        });
        waitForSmallPicture();
        OtherSidePicture hidden = Fx.call(this::small);
        Fx.run(() -> {
            assertTrue(showsJuliaSet(hidden.preview().frameProperty().get(), -1, 0));
            chooseFractal(NewtonModule.INSTANCE);
            assertNull(hidden.requested());
            model.zoomAt(100, 100, 2);
            layout();
            assertNull(hidden.requested());
            chooseFractal(MandelbrotModule.INSTANCE);
            assertSame(hidden, small());
        });
        waitForSmallPicture();
        waitForFinalPicture();
    }

    @Test
    void noThreadIsNeededWhileTheSectionIsFoldedFromTheStart() throws Exception {
        waitForSmallPicture();
        Fx.run(() -> {
            view.close();
            settings.setFolded("parameter-c", true);
            view = new ExplorerView(model, settings, dialogs, files);
            pane = view.previewPane();
            view.attachTo(stage);
            layout();
            c.moveTo(-1, 0);
            layout();
            assertNull(small().preview());
        });
        assertEquals(0, smallPreviewThreads(), "those of the first window have ended");
        waitForFinalPicture();
    }

    private static long smallPreviewThreads() {
        return Thread.getAllStackTraces().keySet().stream().filter(thread -> thread.getName().startsWith("small-preview")).count();
    }

    @Test
    void newColorsReachTheSmallPictureWithoutCalculating() throws Exception {
        waitForSmallPicture();
        PreviewFrame values = small().preview().calculatedFrame();
        int before = small().preview().frameProperty().get().argb()[0];
        Fx.run(() -> chooseColor("#palette-colors-2", "#123456")); // another color model could change the width of the sidebar
        waitForSmallPicture();
        assertSame(values, small().preview().calculatedFrame());
        assertNotEquals(before, small().preview().frameProperty().get().argb()[0]);
    }

    /** The picture of c at z = 0 has the values of the map at c. */
    @Test
    void bothSidesAgree() throws Exception {
        Fx.run(() -> model.setColorModel(model.coloring().models().getLast()));
        waitForSmallPicture();
        for (double[] place : new double[][]{{0.6, 0.6}, {-1.9, 0.4}, {-1, 0}}) {
            Fx.run(() -> {
                model.setViewport(new Viewport(place[0], place[1], 1e-6));
                c.moveTo(place[0], place[1]);
            });
            waitForFinalPicture();
            int onTheMap = Fx.call(this::colorInTheMiddle);
            Fx.run(() -> {
                c.showOtherSide();
                model.setViewport(new Viewport(0, 0, 1e-6));
            });
            waitForFinalPicture();
            assertEquals(onTheMap, Fx.call(this::colorInTheMiddle));
            Fx.run(c::showOtherSide);
        }
    }

    private int colorInTheMiddle() {
        PaintedFrame frame = view.preview().frameProperty().get();
        return frame.argb()[frame.height() / 2 * frame.width() + frame.width() / 2];
    }

    @Test
    void bothSidesCanBeRendered() throws Exception {
        for (String name : new String[]{"map", "julia"}) {
            Fx.run(() -> {
                model.setOutputSize(new ImageSize(60, 40));
                model.setFinalQuality(new Quality(500, 1));
                view.exports().start(new ExportModel.Request(new RenderFolders.Choice(renderFolder, name, "", null),
                        model.state().renderSettings(OptionalInt.empty()), model.state().coloringWithParts()));
            });
            Fx.waitFor("the image is finished", () -> !view.exports().isBusy());
            assertTrue(Files.exists(renderFolder.resolve(name + "/images/palette.png")), name);
            Fx.run(c::showOtherSide);
        }
        StoredRenders renders = new StoredRenders(new Background(Runnable::run, Runnable::run), FractalModules.OF_THE_APP);
        renders.search(renderFolder);
        StoredRenders.Entry julia = renders.entries().stream().filter(entry -> entry.name().equals("julia")).findFirst().orElseThrow();
        assertTrue(renders.describe(julia).contains("Julia set of c = -0.8 + 0.156i"));
        Fx.run(() -> {
            assertTrue(c.isMapShown());
            dialogs.answer = UnsavedChanges.DISCARD;
            assertTrue(view.document().openRender(julia.render().settings(), julia.coloring()));
            assertFalse(c.isMapShown());
        });
        waitForFinalPicture();
    }

    @Test
    void theHelpNamesTheLink() throws Exception {
        Fx.run(() -> {
            menuItem("Help", "Mouse and keyboard").fire();
            assertTrue(dialogs.calls.getLast().contains("Open the Julia set of a point"), dialogs.calls.toString());
        });
    }
}

package lu.unreal.newtonfractals.app;

import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextField;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.input.ScrollEvent;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.newton.Root;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Uses the real window. Also fails if the versions of JavaFX and Java do not fit together. */
@Timeout(value = 120, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class ExplorerAppTest {

    private final ExplorerModel model = new ExplorerModel();
    private ExplorerView view;
    private PreviewPane pane;
    private Stage stage;

    @BeforeEach
    void open() throws Exception {
        Fx.run(() -> {
            view = new ExplorerView(model);
            pane = view.previewPane();
            stage = new Stage();
            stage.setScene(view.scene());
            stage.show();
        });
        waitForFinalPicture();
    }

    @AfterEach
    void close() throws Exception {
        Fx.run(() -> {
            stage.close();
            view.close();
        });
    }

    @Test
    void showsEachRootInItsOwnColorWithImaginaryValuesUpwards() throws Exception {
        Fx.run(() -> {
            CanvasGeometry geometry = model.geometry();
            assertEquals(pane.getWidth(), geometry.width());
            WritableImage shown = pane.snapshot(null, null);
            Color right = colorAt(shown, geometry, ExplorerModel.START_ROOTS.get(0));
            Color above = colorAt(shown, geometry, ExplorerModel.START_ROOTS.get(1));
            Color below = colorAt(shown, geometry, ExplorerModel.START_ROOTS.get(2));
            assertEquals(210, right.getHue(), 25);  // blue, see RootColoring
            assertEquals(343, above.getHue(), 25);  // red
            assertEquals(120, below.getHue(), 25);  // green
        });
    }

    @Test
    void thePictureHasOnePixelPerScreenPixel() throws Exception {
        Fx.run(() -> {
            PaintedFrame frame = view.preview().frameProperty().get();
            double scale = stage.getOutputScaleX();
            assertEquals(Math.round(pane.getWidth() * scale), frame.width());
            assertEquals(Math.round(pane.getHeight() * scale), frame.height());
            assertEquals(1, frame.factor());
        });
    }

    @Test
    void theWheelZoomsAtThePointer() throws Exception {
        Fx.run(() -> {
            double re = model.geometry().re(200);
            double im = model.geometry().im(150);
            scroll(200, 150, 80);
            assertEquals(4 / 1.44, model.viewport().height(), 1e-9);
            assertEquals(re, model.geometry().re(200), 1e-12);
            assertEquals(im, model.geometry().im(150), 1e-12);
        });
        waitForFinalPicture();
        assertEquals("Zoom 1.44x", text("#zoom-factor"));
        assertEquals(Fx.call(() -> Numbers.exact(model.viewport().height())), text("#height"));
    }

    @Test
    void draggingPansButAClickDoesNot() throws Exception {
        Fx.run(() -> {
            double re = model.geometry().re(100);
            double im = model.geometry().im(100);
            mouse(MouseEvent.MOUSE_PRESSED, 100, 100, false, true);
            mouse(MouseEvent.MOUSE_DRAGGED, 101, 100, false, true);
            assertEquals(Viewport.DEFAULT, model.viewport());
            mouse(MouseEvent.MOUSE_DRAGGED, 150, 130, false, false);
            mouse(MouseEvent.MOUSE_DRAGGED, 160, 120, false, false);
            mouse(MouseEvent.MOUSE_RELEASED, 160, 120, false, false);
            assertEquals(re, model.geometry().re(160), 1e-12);
            assertEquals(im, model.geometry().im(120), 1e-12);
            Viewport panned = model.viewport();
            mouse(MouseEvent.MOUSE_DRAGGED, 300, 300, false, false);
            assertEquals(panned, model.viewport());
        });
    }

    @Test
    void shiftAndDraggingZoomsToARectangleThatGrowsToTheAspectRatio() throws Exception {
        Fx.run(() -> {
            CanvasGeometry before = model.geometry();
            Node rectangle = pane.lookup(".zoom-target");
            mouse(MouseEvent.MOUSE_PRESSED, 100, 100, true, true);
            mouse(MouseEvent.MOUSE_DRAGGED, 120, 200, true, false);
            assertTrue(rectangle.isVisible());
            assertEquals(Viewport.DEFAULT, model.viewport());
            mouse(MouseEvent.MOUSE_RELEASED, 120, 200, true, false);
            assertFalse(rectangle.isVisible());
            assertEquals(before.re(110), model.viewport().centerRe(), 1e-12);
            assertEquals(before.im(150), model.viewport().centerIm(), 1e-12);
            assertEquals(before.im(100) - before.im(200), model.viewport().height(), 1e-12);
        });
    }

    @Test
    void escapeCancelsTheZoomRectangle() throws Exception {
        Fx.run(() -> {
            mouse(MouseEvent.MOUSE_PRESSED, 100, 100, true, true);
            mouse(MouseEvent.MOUSE_DRAGGED, 220, 200, true, false);
            press(pane, KeyCode.ESCAPE);
            assertFalse(pane.lookup(".zoom-target").isVisible());
            mouse(MouseEvent.MOUSE_RELEASED, 220, 200, true, false);
            assertEquals(Viewport.DEFAULT, model.viewport());
        });
    }

    @Test
    void homeResetsExceptInATextField() throws Exception {
        Fx.run(() -> {
            scroll(200, 150, 80);
            Viewport zoomed = model.viewport();
            press(view.scene().lookup("#height"), KeyCode.HOME);
            assertEquals(zoomed, model.viewport());
            press(pane, KeyCode.HOME);
            assertEquals(Viewport.DEFAULT, model.viewport());
        });
    }

    @Test
    void fieldsApplyValidInputAndMarkTheRest() throws Exception {
        Fx.run(() -> {
            TextField height = (TextField) view.scene().lookup("#height");
            TextField center = (TextField) view.scene().lookup("#center-re");
            TextField iterations = (TextField) view.scene().lookup("#iteration-limit");
            center.setText("0.50");
            assertEquals("0.50", center.getText(), "typing is not disturbed by its own effect");
            height.setText("2.0");
            iterations.setText("250");
            assertEquals(new Viewport(0.5, 0, 2), model.viewport());
            assertEquals(250, model.iterationLimitProperty().get());
            for (String invalid : new String[]{"", "-1", "0", "x", "1e-200", "1e300"}) {
                height.setText(invalid);
                assertEquals(new Viewport(0.5, 0, 2), model.viewport());
                assertTrue(isMarkedInvalid(height), invalid);
            }
            height.fireEvent(new ActionEvent());
            assertEquals("2", height.getText());
            assertFalse(isMarkedInvalid(height));
        });
    }

    @Test
    void aFixedAspectRatioDimsTheOutside() throws Exception {
        double[] brightness = new double[2];
        Fx.run(() -> brightness[0] = pane.snapshot(null, null).getPixelReader().getColor(5, 5).getBrightness());
        Fx.run(() -> {
            @SuppressWarnings("unchecked")
            ComboBox<AspectRatio> choice = (ComboBox<AspectRatio>) view.scene().lookup("#aspect-ratio");
            choice.setValue(AspectRatio.CHOICES.get(1));
            assertEquals(Viewport.DEFAULT, model.viewport());
        });
        waitForFinalPicture();
        Fx.run(() -> brightness[1] = pane.snapshot(null, null).getPixelReader().getColor(5, 5).getBrightness());
        assertTrue(brightness[1] < 0.6 * brightness[0], brightness[0] + " -> " + brightness[1]);
    }

    @Test
    void resizingTheWindowKeepsTheViewportAndFillsTheNewSize() throws Exception {
        double before = Fx.call(pane::getWidth);
        Fx.run(() -> stage.setWidth(stage.getWidth() - 200));
        Fx.waitFor("the pane is narrower", () -> pane.getWidth() < before);
        waitForFinalPicture();
        assertEquals(Viewport.DEFAULT, model.viewport());
        thePictureHasOnePixelPerScreenPixel();
    }

    private void waitForFinalPicture() throws Exception {
        Fx.waitFor("the final picture is shown", () -> {
            PaintedFrame frame = view.preview().frameProperty().get();
            return frame != null && frame.isFinal() && frame.request().equals(model.previewRequestProperty().get());
        });
    }

    private String text(String id) throws Exception {
        return Fx.call(() -> switch (view.scene().lookup(id)) {
            case Labeled label -> label.getText();
            case TextField field -> field.getText();
            default -> throw new AssertionError(id);
        });
    }

    private static boolean isMarkedInvalid(Node node) {
        return node.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("invalid"));
    }

    private static Color colorAt(WritableImage image, CanvasGeometry geometry, Root root) {
        double x = geometry.width() / 2 + (root.re() - geometry.re(geometry.width() / 2))
                / (geometry.unitsPerPixel() * geometry.scale());
        double y = geometry.height() / 2 - root.im() / (geometry.unitsPerPixel() * geometry.scale());
        return image.getPixelReader().getColor((int) x, (int) y);
    }

    private void scroll(double x, double y, double distance) {
        Point2D scene = pane.localToScene(x, y);
        Event.fireEvent(pane, new ScrollEvent(ScrollEvent.SCROLL, scene.getX(), scene.getY(), 0, 0, false, false, false,
                false, false, false, 0, distance, 0, distance, ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, pick(scene)));
    }

    private void mouse(EventType<MouseEvent> type, double x, double y, boolean shift, boolean stillSincePress) {
        Point2D scene = pane.localToScene(x, y);
        Event.fireEvent(pane, new MouseEvent(type, scene.getX(), scene.getY(), 0, 0, MouseButton.PRIMARY, 1, shift, false,
                false, false, type != MouseEvent.MOUSE_RELEASED, false, false, false, false, stillSincePress,
                pick(scene)));
    }

    /** Event coordinates are relative to the picked node when an event is created by hand. */
    private PickResult pick(Point2D scene) {
        return new PickResult(view.scene().getRoot(), scene.getX(), scene.getY());
    }

    private static void press(Node target, KeyCode key) {
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", key, false, false, false, false));
    }
}

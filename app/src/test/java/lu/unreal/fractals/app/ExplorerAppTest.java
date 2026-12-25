package lu.unreal.fractals.app;

import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextField;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.paint.Color;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.newton.Root;
import lu.unreal.fractals.scene.FrameShape;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The preview, navigation and settings in the window. Also fails if the versions of JavaFX and Java do not fit together. */
class ExplorerAppTest extends WindowTest {

    @Test
    void showsEachRootInItsOwnColorWithImaginaryValuesUpwards() throws Exception {
        // The handles have the same colors and would hide a wrong picture.
        Fx.run(() -> model.handlesVisibleProperty().set(false));
        Fx.run(() -> {
            CanvasGeometry geometry = model.geometry();
            assertEquals(pane.getWidth(), geometry.width());
            WritableImage shown = pane.snapshot(null, null);
            Color right = colorAt(shown, geometry, NewtonContent.START_ROOTS.get(0));
            Color above = colorAt(shown, geometry, NewtonContent.START_ROOTS.get(1));
            Color below = colorAt(shown, geometry, NewtonContent.START_ROOTS.get(2));
            assertEquals(210, right.getHue(), 25);  // blue, see ByRootModel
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
            scroll(200, 150, 0, 80);
            assertEquals(4 / 1.44, model.viewport().height(), 1e-9);
            assertEquals(re, model.geometry().re(200), 1e-12);
            assertEquals(im, model.geometry().im(150), 1e-12);
        });
        waitForFinalPicture();
        assertEquals("Zoom 1.44x", Fx.call(() -> text("#zoom-factor")));
        assertEquals(Fx.call(() -> Numbers.exact(model.viewport().height())), Fx.call(() -> text("#height")));
    }

    @Test
    void draggingWithTheMiddleButtonPansButAClickDoesNot() throws Exception {
        Fx.run(() -> {
            double re = model.geometry().re(100);
            double im = model.geometry().im(100);
            mouse(pane, MouseEvent.MOUSE_PRESSED, MouseButton.MIDDLE, 100, 100, 1, false, true);
            mouse(pane, MouseEvent.MOUSE_DRAGGED, MouseButton.MIDDLE, 101, 100, 1, false, true);
            assertEquals(Viewport.DEFAULT, model.viewport());
            mouse(pane, MouseEvent.MOUSE_DRAGGED, MouseButton.MIDDLE, 150, 130, 1, false, false);
            mouse(pane, MouseEvent.MOUSE_DRAGGED, MouseButton.MIDDLE, 160, 120, 1, false, false);
            mouse(pane, MouseEvent.MOUSE_RELEASED, MouseButton.MIDDLE, 160, 120, 1, false, false);
            assertEquals(re, model.geometry().re(160), 1e-12);
            assertEquals(im, model.geometry().im(120), 1e-12);
            Viewport panned = model.viewport();
            mouse(pane, MouseEvent.MOUSE_DRAGGED, MouseButton.MIDDLE, 300, 300, 1, false, false);
            assertEquals(panned, model.viewport());
        });
    }

    @Test
    void draggingZoomsToARectangleThatGrowsToTheAspectRatio() throws Exception {
        dragsARectangle(false);
    }

    /** Shift has no other meaning, and was needed until version 1.6. */
    @Test
    void shiftDoesNotDisturbTheZoomRectangle() throws Exception {
        dragsARectangle(true);
    }

    private void dragsARectangle(boolean shift) throws Exception {
        Fx.run(() -> {
            CanvasGeometry before = model.geometry();
            Node rectangle = pane.lookup(".zoom-target");
            mouse(pane, MouseEvent.MOUSE_PRESSED, 100, 100, 1, shift, true);
            mouse(pane, MouseEvent.MOUSE_DRAGGED, 120, 200, 1, shift, false);
            assertTrue(rectangle.isVisible());
            assertEquals(Viewport.DEFAULT, model.viewport());
            mouse(pane, MouseEvent.MOUSE_RELEASED, 120, 200, 1, shift, false);
            assertFalse(rectangle.isVisible());
            assertEquals(before.re(110), model.viewport().centerRe(), 1e-12);
            assertEquals(before.im(150), model.viewport().centerIm(), 1e-12);
            assertEquals(before.im(100) - before.im(200), model.viewport().height(), 1e-12);
        });
    }

    @Test
    void aClickWithAnUnsteadyHandDoesNotZoom() throws Exception {
        Fx.run(() -> {
            drag(pane, 100, 100, 103, 102);
            assertEquals(Viewport.DEFAULT, model.viewport());
            assertFalse(model.canUndoProperty().get());
        });
    }

    @Test
    void aSecondButtonDoesNotDisturbADrag() throws Exception {
        Fx.run(() -> {
            mouse(pane, MouseEvent.MOUSE_PRESSED, 100, 100, 1, false, true);
            mouse(pane, MouseEvent.MOUSE_DRAGGED, 150, 180, 1, false, false);
            Event.fireEvent(pane, new MouseEvent(MouseEvent.MOUSE_PRESSED, 150, 180, 0, 0, MouseButton.MIDDLE, 1, false, false, false,
                    false, true, true, false, false, false, true, null));
            mouse(pane, MouseEvent.MOUSE_RELEASED, MouseButton.MIDDLE, 150, 180, 1, false, true);
            assertTrue(pane.lookup(".zoom-target").isVisible());
            assertEquals(Viewport.DEFAULT, model.viewport());
            mouse(pane, MouseEvent.MOUSE_RELEASED, 120, 200, 1, false, false);
            assertTrue(model.viewport().height() < Viewport.DEFAULT.height());
        });
    }

    @Test
    void escapeCancelsTheZoomRectangle() throws Exception {
        Fx.run(() -> {
            mouse(pane, MouseEvent.MOUSE_PRESSED, 100, 100, 1, false, true);
            mouse(pane, MouseEvent.MOUSE_DRAGGED, 220, 200, 1, false, false);
            press(pane, KeyCode.ESCAPE);
            assertFalse(pane.lookup(".zoom-target").isVisible());
            mouse(pane, MouseEvent.MOUSE_RELEASED, 220, 200, 1, false, false);
            assertEquals(Viewport.DEFAULT, model.viewport());
        });
    }

    @Test
    void homeResetsExceptInATextField() throws Exception {
        Fx.run(() -> {
            scroll(200, 150, 0, 80);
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
            assertEquals(250, model.state().previewQuality().iterationLimit());
            for (String invalid : new String[]{"", "-1", "0", "x", "1e-200", "1e300"}) {
                height.setText(invalid);
                assertEquals(new Viewport(0.5, 0, 2), model.viewport());
                assertTrue(has(height, "invalid"), invalid);
            }
            height.fireEvent(new ActionEvent());
            assertEquals("2", height.getText());
            assertFalse(has(height, "invalid"));
        });
    }

    @Test
    void aFixedAspectRatioDimsTheOutside() throws Exception {
        double[] brightness = new double[2];
        Fx.run(() -> brightness[0] = pane.snapshot(null, null).getPixelReader().getColor(5, 5).getBrightness());
        Fx.run(() -> {
            @SuppressWarnings("unchecked")
            ComboBox<FrameShape> choice = (ComboBox<FrameShape>) view.scene().lookup("#aspect-ratio");
            choice.setValue(FrameShape.SQUARE);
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

    @Test
    void theOldPictureMovesAndGrowsUntilThereIsANewOne() throws Exception {
        Fx.run(() -> {
            view.preview().close(); // no new picture will arrive
            ImageView picture = (ImageView) pane.getChildrenUnmodifiable().getFirst();
            layout();
            double x = picture.getX();
            double width = picture.getFitWidth();
            model.pan(30, 0);
            layout();
            assertEquals(x + 30, picture.getX(), 1e-6);
            model.zoomAt(0, 0, 2);
            layout();
            assertEquals(2 * width, picture.getFitWidth(), 1e-6);
            assertEquals(2 * (x + 30), picture.getX(), 1e-6);
        });
    }

    @Test
    void shiftAndTheWheelAlsoZooms() throws Exception {
        Fx.run(() -> {
            scroll(200, 150, 40, 0);
            assertEquals(4 / 1.2, model.viewport().height(), 1e-9);
        });
    }

    /** The build runs this once more with a display scale of 150%. */
    @Test
    void usesTheScaleOfTheDisplay() throws Exception {
        String expected = System.getProperty("glass.win.uiScale");
        Assumptions.assumeTrue(expected != null);
        assertEquals(Double.parseDouble(expected), Fx.call(stage::getOutputScaleX));
        thePictureHasOnePixelPerScreenPixel();
    }

    private static Color colorAt(WritableImage image, CanvasGeometry geometry, Root root) {
        double x = geometry.width() / 2 + (root.re() - geometry.re(geometry.width() / 2))
                / (geometry.unitsPerPixel() * geometry.scale());
        double y = geometry.height() / 2 - root.im() / (geometry.unitsPerPixel() * geometry.scale());
        return image.getPixelReader().getColor((int) x, (int) y);
    }
}

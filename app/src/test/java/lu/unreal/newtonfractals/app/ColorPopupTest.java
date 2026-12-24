package lu.unreal.newtonfractals.app;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Each test opens and uses the popup in one go, because it closes itself when another window gets the focus. */
class ColorPopupTest extends WindowTest {

    private static final double MIDDLE = HueCircle.SIZE / 2;
    private static final double RING = HueCircle.SIZE / 2 - HueCircle.RING_WIDTH / 2;

    private ColorPopup popup;

    private void open(int root, int rgb) {
        newton.setRootColor(root, rgb);
        layout();
        ColorButton button = find("#root-" + root + "-color", ColorButton.class);
        button.fire();
        popup = button.popup();
        assertTrue(popup.isShowing());
        popup.getScene().getRoot().applyCss();
        popup.getScene().getRoot().layout();
    }

    private Node node(String selector) {
        return popup.getScene().getRoot().lookup(selector);
    }

    private NumberField code(String id) {
        return (NumberField) node("#" + id);
    }

    private void assertCodes(String hex, String red, String green, String blue) {
        assertEquals(hex, code("color-hex").getText());
        assertEquals(red, code("color-red").getText());
        assertEquals(green, code("color-green").getText());
        assertEquals(blue, code("color-blue").getText());
    }

    private int color(int root) {
        return newton.roots().find(root).orElseThrow().rgb();
    }

    @Test
    void showsTheCodesOfTheColor() throws Exception {
        Fx.run(() -> {
            open(1, 0xFF8000);
            assertCodes("#FF8000", "255", "128", "0");
            assertEquals("30", code("color-hue").getText());
            assertEquals("100", code("color-saturation").getText());
            assertEquals("100", code("color-brightness").getText());
            String tooltip = find("#root-1-color", ColorButton.class).getTooltip().getText();
            assertTrue(tooltip.contains("#FF8000 · RGB 255, 128, 0"), tooltip);
            newton.setRootColor(1, 0x0000FF);
            assertCodes("#0000FF", "0", "0", "255");
        });
    }

    @Test
    void codesCanBeTyped() throws Exception {
        Fx.run(() -> {
            open(2, 0xFF0000);
            NumberField hex = code("color-hex");
            hex.setText("#12345");
            assertTrue(has(hex, "invalid"));
            assertEquals(0xFF0000, color(2));
            hex.setText("#123456");
            assertFalse(has(hex, "invalid"));
            assertEquals(0x123456, color(2));
            code("color-green").setText("255");
            assertEquals(0x12FF56, color(2));
            code("color-green").setText("256");
            assertEquals(0x12FF56, color(2));
            hex.requestFocus();
            press(hex, KeyCode.TAB);
            assertEquals(code("color-red"), popup.getScene().getFocusOwner());
            hex.setText("FF0000");
            code("color-hue").setText("240");
            assertEquals(0x0000FF, color(2));
            code("color-brightness").setText("0");
            assertEquals(0x000000, color(2));
            assertEquals("240", code("color-hue").getText(), "black must not forget the hue");
        });
    }

    @Test
    void theRingChangesOnlyTheHueInOneStepForUndo() throws Exception {
        Fx.run(() -> {
            open(1, 0xFF0000);
            Node circle = node("#hue-circle");
            drag(circle, MIDDLE + RING, MIDDLE, MIDDLE, MIDDLE - RING, MIDDLE - RING, MIDDLE);
            assertEquals(0x00FFFF, color(1));
            assertCodes("#00FFFF", "0", "255", "255");
            press(circle, KeyCode.Z, true, false);
            assertEquals(0xFF0000, color(1));
            assertCodes("#FF0000", "255", "0", "0");
            press(circle, KeyCode.Y, true, false);
            assertEquals(0x00FFFF, color(1));
        });
    }

    @Test
    void theSquareChangesSaturationAndBrightnessAndKeepsTheHue() throws Exception {
        Fx.run(() -> {
            open(1, 0x0000FF);
            Node circle = node("#hue-circle");
            double corner = HueCircle.SQUARE / 2;
            drag(circle, MIDDLE, MIDDLE, MIDDLE - corner, MIDDLE - corner);
            assertEquals(0xFFFFFF, color(1));
            drag(circle, MIDDLE, MIDDLE, 0, HueCircle.SIZE); // far outside of the square
            assertEquals(0x000000, color(1));
            drag(circle, MIDDLE, MIDDLE, MIDDLE + corner, MIDDLE - corner);
            assertEquals(0x0000FF, color(1), "white and black kept the hue");
        });
    }

    @Test
    void choosesFromThePalette() throws Exception {
        Fx.run(() -> {
            open(3, 0x123456);
            Node white = node(".color-swatch");
            assertFalse(has(white, "selected"));
            mouse(white, MouseEvent.MOUSE_PRESSED, 5, 5, 1, false, true);
            assertEquals(0xFFFFFF, color(3));
            assertTrue(has(white, "selected"));
            assertCodes("#FFFFFF", "255", "255", "255");
            assertTrue(popup.isShowing());
        });
    }

    @Test
    void keysAreNotMeantForThePicture() throws Exception {
        Fx.run(() -> {
            open(1, 0xFF0000);
            node("#hue-circle").requestFocus();
            // As from the keyboard: the main window gets the key and passes it on.
            Event.fireEvent(stage, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DELETE, false, false, false, false));
            assertEquals(3, newton.roots().entries().size());
            Event.fireEvent(stage, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
            assertFalse(popup.isShowing());
        });
    }

    @Test
    void closesWithItsRootAndEndsTheInput() throws Exception {
        Fx.run(() -> {
            open(1, 0xFF0000);
            code("color-hex").setText("#00FF00");
            popup.hide();
            open(1, 0x0000FF);
            code("color-hex").setText("#00FFFF");
            popup.hide();
            model.undo();
            assertEquals(0x0000FF, color(1), "each time is a step of its own");
            open(1, 0x0000FF);
            newton.removeRoot(1);
            assertFalse(popup.isShowing());
        });
    }
}

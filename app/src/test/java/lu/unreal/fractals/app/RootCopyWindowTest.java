package lu.unreal.fractals.app;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.input.KeyCode;
import javafx.scene.text.Text;
import lu.unreal.fractals.fractal.newton.Root;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The button for copying the roots of the other fractal. */
class RootCopyWindowTest extends WindowTest {

    private final NovaModel nova = new NovaModel(model);

    @SuppressWarnings("unchecked")
    private void choose(FractalModule module) {
        find("#fractal", ComboBox.class).setValue(module);
        layout();
    }

    private Button copy() {
        return find("#copy-roots", Button.class);
    }

    /** Also as a disabled button, which has no tooltip. */
    private void assertButton(boolean enabled, String text) {
        layout();
        assertEquals(enabled, !copy().isDisabled());
        assertEquals(text, copy().getText());
        assertEquals(text, ((Text) copy().lookup(".text")).getText(), "nothing is cut off");
        assertTrue(copy().getWidth() <= find("#root-list", Node.class).getLayoutBounds().getWidth() + 1);
    }

    @Test
    void theButtonCopiesFromTheOtherFractal() throws Exception {
        Fx.run(() -> {
            unfold("roots");
            assertButton(false, "Same roots and A as Nova");
            newton.moveRoot(1, 2, 0.5);
            newton.setRootColor(2, 0x123456);
            assertButton(true, "Copy roots and A from Nova");
            assertTrue(copy().getTooltip().getText().contains("Ctrl+Z"));
            choose(NovaModule.INSTANCE);
            for (int side = 0; side < 2; side++) {
                assertButton(true, "Copy roots and A from Newton");
                copy().fire();
                assertButton(false, "Same roots and A as Newton");
                assertEquals(new Root(2, 0.5), nova.roots().positions().getFirst());
                Node first = view.scene().getRoot().lookup(".root-row");
                assertTrue(first.lookupAll(".text-field").stream().map(NumberField.class::cast)
                        .anyMatch(field -> field.getText().equals("2")));
                press(pane, KeyCode.Z, true, false);
                assertButton(true, "Copy roots and A from Newton");
                assertEquals("1", text("#root-1-re"));
                nova.showOtherSide();
            }
            choose(NewtonModule.INSTANCE);
            assertButton(true, "Copy roots and A from Nova");
            copy().fire();
            assertButton(false, "Same roots and A as Nova");
            choose(MandelbrotModule.INSTANCE);
            assertNull(view.scene().getRoot().lookup("#copy-roots"));
        });
        waitForFinalPicture();
    }

    /** What was typed belongs to the root that had the row before. */
    @Test
    void typedPolarNumbersAreNotTakenForThoseOfACopy() throws Exception {
        Fx.run(() -> {
            unfold("roots");
            settings.notationProperty().set(Notation.POLAR);
            newton.moveRoot(1, 3, 0);
            choose(NovaModule.INSTANCE);
            nova.moveRoot(1, 0, 0);
            field("root-1-angle").setText("90"); // makes no difference yet
            press(field("root-1-angle"), KeyCode.ENTER);
            assertEquals("90", text("#root-1-angle"));
            copy().fire();
            int id = nova.roots().entries().getFirst().id();
            assertEquals("3", text("#root-" + id + "-distance"));
            assertEquals("0", text("#root-" + id + "-angle"));
            assertFalse(nova.canCopyRoots());
            press(pane, KeyCode.Z, true, false);
            assertEquals("0", text("#root-1-distance"));
            assertEquals("0", text("#root-1-angle"));
        });
        waitForFinalPicture();
    }
}

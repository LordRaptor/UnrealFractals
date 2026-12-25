package lu.unreal.fractals.app;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import lu.unreal.fractals.fractal.newton.Root;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The list of roots with distances and angles. */
class PolarRootsTest extends WindowTest {

    private final NovaModel nova = new NovaModel(model);

    private void choose(Notation notation) {
        find(notation == Notation.POLAR ? "#notation-polar" : "#notation-cartesian", ToggleButton.class).fire();
        layout();
        assertEquals(notation, settings.notation());
    }

    private Root position(int id) {
        return newton.roots().find(id).orElseThrow().position();
    }

    private void set(String field, String text) {
        field(field).requestFocus();
        field(field).setText(text);
    }

    private Node lookup(String selector) {
        return view.scene().getRoot().lookup(selector);
    }

    @Test
    void theSwitchChangesOnlyWhatIsShown() throws Exception {
        Fx.run(() -> {
            newton.moveRoot(1, 0.123456789, -1.1);
            model.load(model.state());
            SceneState before = model.state();
            String title = view.document().titleProperty().get();
            for (int i = 0; i < 2; i++) {
                choose(Notation.POLAR);
                assertNull(lookup("#root-2-re"));
                assertEquals("1", text("#root-2-distance"));
                assertEquals("120", text("#root-2-angle"));
                assertEquals("-120", text("#root-3-angle"));
                assertTrue(find("#notation-polar", ToggleButton.class).isSelected());
                assertFalse(find("#notation-cartesian", ToggleButton.class).isSelected());
                for (String field : List.of("root-1-distance", "root-1-angle", "root-2-distance", "root-2-angle")) {
                    field(field).requestFocus();
                    press(field(field), KeyCode.ENTER);
                }
                choose(Notation.POLAR); // stays pressed
                choose(Notation.CARTESIAN);
                assertNull(lookup("#root-2-angle"));
                assertEquals("-0.5", text("#root-2-re"));
            }
            assertSame(before.design(), model.state().design());
            assertFalse(model.canUndoProperty().get());
            assertEquals(title, view.document().titleProperty().get());
        });
    }

    @Test
    void typingIsLiveAndOneStep() throws Exception {
        Fx.run(() -> {
            choose(Notation.POLAR);
            NumberField angle = field("root-1-angle");
            angle.requestFocus();
            assertEquals(1, newton.selectedRoot());
            angle.selectAll();
            type(angle, "9");
            Root first = position(1);
            type(angle, "0");
            assertNotEquals(first, position(1));
            assertEquals(new Root(0, 1), position(1));
            layout();
            assertEquals(model.geometry().y(1), handles().getChildren().getFirst().getLayoutY(), 1e-6);
            set("root-1-distance", "2,5");
            assertEquals(new Root(0, 2.5), position(1));
            assertEquals("90", text("#root-1-angle"));
            press(field("root-1-distance"), KeyCode.ENTER);
            press(pane, KeyCode.Z, true, false);
            assertEquals(new Root(0, 1), position(1));
            press(pane, KeyCode.Z, true, false);
            assertEquals(new Root(1, 0), position(1));
            assertEquals("0", text("#root-1-angle"));
            assertFalse(model.canUndoProperty().get());
        });
    }

    @Test
    void typingTheOldValueAgainLeavesNothingToUndo() throws Exception {
        Fx.run(() -> {
            choose(Notation.POLAR);
            for (String field : List.of("root-2-angle", "root-2-distance")) {
                String old = field(field).getText();
                set(field, "7");
                set(field, old);
                pane.requestFocus();
                assertEquals(new Root(-0.5, Math.sqrt(0.75)), position(2));
                assertFalse(model.canUndoProperty().get());
            }
        });
    }

    @Test
    void anyAngleIsAcceptedAndShownWithinHalfATurn() throws Exception {
        Fx.run(() -> {
            choose(Notation.POLAR);
            set("root-1-angle", "450");
            assertEquals("450", text("#root-1-angle"), "not changed while typing");
            assertEquals(new Root(0, 1), position(1));
            pane.requestFocus();
            assertEquals("90", text("#root-1-angle"));
        });
    }

    @Test
    void refusedDistancesAreMarkedAndExplained() throws Exception {
        Fx.run(() -> {
            choose(Notation.POLAR);
            set("root-1-distance", "2");
            for (String refused : List.of("-1", "-0", "-0.", "-0,0", "x", "", "1e10")) {
                set("root-1-distance", refused);
                assertTrue(has(field("root-1-distance"), "invalid"), refused);
                assertEquals(new Root(2, 0), position(1));
            }
            assertEquals("That is outside the range that can be used", text("#message"));
            press(field("root-1-distance"), KeyCode.ESCAPE);
            assertEquals("2", text("#root-1-distance"));
            assertEquals("", text("#message"));
        });
    }

    @Test
    void anAngleAtZeroWaitsForTheDistance() throws Exception {
        Fx.run(() -> {
            newton.moveRoot(1, 0, 0);
            model.load(model.state());
            choose(Notation.POLAR);
            assertEquals("0", text("#root-1-angle"));
            set("root-1-angle", "90");
            assertFalse(has(field("root-1-angle"), "invalid"));
            pane.requestFocus();
            assertEquals("90", text("#root-1-angle"), "not lost");
            assertFalse(model.canUndoProperty().get());
            newton.moveRoot(2, 1, 1); // the others do not matter
            set("root-1-distance", "3");
            assertEquals(new Root(0, 3), position(1));

            newton.moveRoot(1, 0, 0);
            set("root-1-angle", "90");
            newton.moveRoot(1, 1, 0);
            newton.moveRoot(1, 0, 0);
            pane.requestFocus();
            assertEquals("0", text("#root-1-angle"), "moved in another way");
        });
    }

    /** A position does not say anything about what was typed for another scene. */
    @Test
    void anAngleAtZeroIsForgottenWithTheScene() throws Exception {
        Fx.run(() -> {
            newton.moveRoot(1, 0, 0);
            SceneState scene = model.state();
            model.load(scene);
            choose(Notation.POLAR);
            for (boolean isTyping : new boolean[]{true, false}) {
                set("root-1-angle", "90");
                if (!isTyping) {
                    pane.requestFocus();
                }
                model.load(scene);
                pane.requestFocus();
                assertEquals("0", text("#root-1-angle"));
                set("root-1-distance", "2");
                assertEquals(new Root(2, 0), position(1));
                pane.requestFocus();
                model.undo();
            }
            set("root-1-angle", "90");
            newton.moveRoot(2, 5, 5);
            model.undo();
            model.redo();
            pane.requestFocus();
            assertEquals("90", text("#root-1-angle"), "undo of something else");
        });
    }

    @Test
    void aStoredMinusZeroLeavesNothingToUndo() throws Exception {
        Fx.run(() -> {
            newton.moveRoot(1, -0.0, -0.0);
            model.load(model.state());
            choose(Notation.POLAR);
            set("root-1-angle", "90");
            pane.requestFocus();
            assertEquals("90", text("#root-1-angle"));
            assertFalse(model.canUndoProperty().get());
        });
    }

    @SuppressWarnings("unchecked")
    @Test
    void theNumbersOfAnotherRootMakeADoubleRoot() throws Exception {
        Fx.run(() -> {
            choose(Notation.POLAR);
            set("root-1-angle", "120");
            assertEquals(2, newton.roots().highestMultiplicity());
            layout();
            assertTrue(text("#attraction-hint").contains("2-fold"));
            pane.requestFocus();
            model.undo();
            ((ComboBox<FractalModule>) find("#fractal", ComboBox.class)).setValue(NovaModule.INSTANCE);
            layout();
            set("root-3-angle", "0");
            assertEquals(2, nova.roots().highestMultiplicity());
            set("root-1-distance", "2");
            set("root-3-distance", "2");
            assertEquals(2, nova.roots().highestMultiplicity());
        });
    }

    @Test
    void typingAppliesATrial() throws Exception {
        Fx.run(() -> {
            choose(Notation.POLAR);
            find("#arrange-roots", Button.class).fire();
            find("#arrange-radius", NumberField.class).setText("1.5");
            assertEquals("1.5", text("#root-2-distance"));
            choose(Notation.CARTESIAN);
            choose(Notation.POLAR);
            field("root-1-angle").requestFocus();
            assertTrue(model.trialProperty().get());
            set("root-1-angle", "90");
            assertFalse(model.trialProperty().get());
            assertEquals(new Root(0, 1.5), position(1));
            model.undo();
            assertEquals(new Root(1.5, 0), position(1));
            model.undo();
            assertFalse(model.canUndoProperty().get());
        });
    }

    @SuppressWarnings("unchecked")
    @Test
    void newtonAndNovaShareTheSwitch() throws Exception {
        Fx.run(() -> {
            choose(Notation.POLAR);
            ((ComboBox<FractalModule>) find("#fractal", ComboBox.class)).setValue(NovaModule.INSTANCE);
            layout();
            assertEquals("120", text("#root-2-angle"));
            assertTrue(String.valueOf(((ComboBox<Object>) find("#map-start", ComboBox.class)).getItems().get(1))
                    .contains("1.00 ∠ 120.0°"));
            set("root-2-angle", "90");
            assertEquals(new Root(0, 1), nova.roots().find(2).orElseThrow().position());
            assertTrue(find("#c-re", Node.class).isVisible(), "c is no root");
            choose(Notation.CARTESIAN);
            ((ComboBox<FractalModule>) find("#fractal", ComboBox.class)).setValue(NewtonModule.INSTANCE);
            layout();
            assertEquals("0", text("#root-1-im"));
        });
    }

    @SuppressWarnings("unchecked")
    @Test
    void theMenuOfTheMapFollowsTheSwitch() throws Exception {
        Fx.run(() -> {
            newton.showOtherSide();
            layout();
            ComboBox<Object> menu = (ComboBox<Object>) find("#map-of", ComboBox.class);
            Object chosen = menu.getValue();
            choose(Notation.POLAR);
            assertTrue(String.valueOf(menu.getItems().get(1)).contains("1.00 ∠ 120.0°"), String.valueOf(menu.getItems()));
            assertEquals(menu.getItems().getFirst(), menu.getValue());
            choose(Notation.CARTESIAN);
            assertEquals(chosen, menu.getValue());
            assertFalse(model.trialProperty().get());
        });
    }

    @Test
    void theChoiceIsNotInTheSceneFile(@TempDir Path folder) throws Exception {
        Fx.run(() -> {
            dialogs.file = folder.resolve("a.json");
            view.document().saveAs();
            byte[] before = read(dialogs.file);
            choose(Notation.POLAR);
            view.document().save();
            assertArrayEquals(before, read(dialogs.file));
        });
    }

    private static byte[] read(Path file) {
        try {
            return Files.readAllBytes(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void theRowsAreNotWiderAndSayWhatTheyShow() throws Exception {
        Fx.run(() -> {
            newton.addRandomRoots(61, new Random(1));
            layout();
            Node list = find("#root-list", Node.class);
            double width = field("root-1-re").getParent().getLayoutBounds().getWidth();
            choose(Notation.POLAR);
            Node row = field("root-1-angle").getParent();
            assertEquals(width, row.getLayoutBounds().getWidth());
            assertTrue(row.prefWidth(-1) <= width && find("#root-64-delete", Node.class).getBoundsInParent().getMaxX() <= width);
            assertTrue(list.isVisible());
            assertTrue(field("root-1-angle").getAccessibleText().contains("ngle"));
            Tooltip tooltip = field("root-2-angle").getTooltip();
            tooltip.show(stage);
            assertTrue(tooltip.getText().contains("1 ∠ 120°"), tooltip.getText());
            assertTrue(tooltip.getText().contains("-0.5 + 0.8660254037844386i"), tooltip.getText());
            tooltip.hide();
            for (int id = 1; id <= 64; id++) {
                newton.removeRoot(id);
            }
            assertFalse(find("#notation", Node.class).isVisible(), "there is nothing to show");
        });
    }
}

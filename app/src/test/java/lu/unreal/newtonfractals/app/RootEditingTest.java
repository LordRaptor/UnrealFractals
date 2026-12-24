package lu.unreal.newtonfractals.app;

import javafx.event.ActionEvent;
import javafx.geometry.Dimension2D;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.image.PixelReader;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseEvent;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.newton.Root;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Editing the roots and A with the mouse and the keyboard, undo, and the shortcuts for scenes. */
class RootEditingTest extends WindowTest {

    private double x(int id) {
        return model.geometry().x(position(id).re());
    }

    private double y(int id) {
        return model.geometry().y(position(id).im());
    }

    private Root position(int id) {
        return model.roots().find(id).orElseThrow().position();
    }

    private int count() {
        return model.roots().entries().size();
    }

    private void assertPosition(double re, double im, Root actual) {
        assertEquals(re, actual.re(), model.geometry().unitsPerPixel());
        assertEquals(im, actual.im(), model.geometry().unitsPerPixel());
    }

    @Test
    void aDoubleClickAddsAndSelectsARootWithoutPanning() throws Exception {
        Fx.run(() -> {
            double re = model.geometry().re(200);
            double im = model.geometry().im(150);
            click(200, 150, 1);
            assertEquals(3, count());
            click(200, 150, 2);
            assertEquals(4, count());
            assertEquals(4, model.selectedRoot());
            assertPosition(re, im, position(4));
            assertEquals(Viewport.DEFAULT, model.viewport());
            press(pane, KeyCode.Z, true, false);
            assertEquals(3, count());
        });
    }

    @Test
    void aDoubleClickOnAHandleOnlySelectsIt() throws Exception {
        Fx.run(() -> {
            doubleClick(x(1), y(1));
            assertEquals(3, count());
            assertEquals(1, model.selectedRoot());
            doubleClick(200, 150);
            assertEquals(4, count());
            click(300, 100, 1);
            assertEquals(RootList.NONE, model.selectedRoot());
        });
    }

    @Test
    void draggingAHandleMovesItsRootLiveAndIsOneStep() throws Exception {
        Fx.run(() -> {
            double x = x(1);
            double y = y(1);
            mouse(pane, MouseEvent.MOUSE_PRESSED, x + 5, y - 3, 1, false, true);
            assertEquals(new Root(1, 0), position(1));
            mouse(pane, MouseEvent.MOUSE_DRAGGED, x + 25, y - 3, 1, false, false);
            assertPosition(model.geometry().re(x + 20), 0, position(1)); // does not jump to the pointer
            Object kernel = model.previewRequestProperty().get().kernel();
            mouse(pane, MouseEvent.MOUSE_DRAGGED, x + 65, y - 53, 1, false, false);
            assertFalse(kernel == model.previewRequestProperty().get().kernel());
            mouse(pane, MouseEvent.MOUSE_RELEASED, x + 65, y - 53, 1, false, false);
            assertPosition(model.geometry().re(x + 60), model.geometry().im(y - 50), position(1));
            assertEquals(Viewport.DEFAULT, model.viewport());
            assertEquals(Numbers.exact(position(1).re()), text("#root-1-re"));
            layout();
            Node handle = pane.rootHandles().getChildren().getFirst();
            assertEquals(x + 60, handle.getLayoutX(), 1);
            assertEquals(y - 50, handle.getLayoutY(), 1);

            press(pane, KeyCode.Z, true, false);
            assertEquals(new Root(1, 0), position(1));
            assertFalse(model.canUndoProperty().get());
            press(pane, KeyCode.Y, true, false);
            assertPosition(model.geometry().re(x + 60), model.geometry().im(y - 50), position(1));
            press(pane, KeyCode.Z, true, false);
            press(pane, KeyCode.Z, true, true);
            assertPosition(model.geometry().re(x + 60), model.geometry().im(y - 50), position(1));
        });
        waitForFinalPicture();
    }

    @Test
    void rootsAtTheSamePositionCanBeSeparated() throws Exception {
        Fx.run(() -> {
            model.moveRoot(2, 1, 0);
            layout();
            assertTrue(text("#attraction-hint").contains("2-fold"));
            drag(pane, x(1), y(1), x(1) + 50, y(1) + 50);
            assertEquals(new Root(1, 0), position(1));
            assertPosition(model.geometry().re(x(1) + 50), model.geometry().im(y(1) + 50), position(2));
        });
    }

    @Test
    void deleteRemovesTheSelectedRootExceptWhileTyping() throws Exception {
        Fx.run(() -> {
            press(pane, KeyCode.DELETE);
            assertEquals(3, count());
            click(x(2), y(2), 1);
            NumberField field = field("root-2-re");
            field.requestFocus();
            press(field, KeyCode.DELETE);
            assertEquals(3, count());
            field.setText("0.25");
            press(field, KeyCode.ENTER);
            assertSame(pane, view.scene().getFocusOwner());
            press(view.scene().getFocusOwner(), KeyCode.DELETE);
            assertEquals(2, count());
            assertTrue(model.roots().find(2).isEmpty());
            assertNull(view.scene().lookup("#root-2-re"));
        });
    }

    @Test
    void theListIsLinkedToTheHandles() throws Exception {
        Fx.run(() -> {
            click(x(3), y(3), 1);
            Node row = field("root-3-re").getParent();
            assertTrue(has(row, "selected"));
            assertFalse(has(field("root-1-re").getParent(), "selected"));
            mouse(field("root-1-re"), MouseEvent.MOUSE_PRESSED, 3, 3, 1, false, true);
            assertEquals(1, model.selectedRoot());
            layout();
            assertTrue(has(pane.rootHandles().getChildren().getFirst(), "selected"));
            find("#root-1-delete", Button.class).fire();
            assertEquals(2, count());
            ColorPicker color = find("#root-2-color", ColorPicker.class);
            color.setValue(Color.web("#123456"));
            color.fireEvent(new ActionEvent()); // as after choosing one
            assertEquals(0x123456, model.roots().find(2).orElseThrow().rgb());
        });
    }

    @Test
    void aFieldUndoesItsOwnInputFirst() throws Exception {
        Fx.run(() -> {
            NumberField field = field("root-1-re");
            field.requestFocus();
            field.selectAll();
            type(field, "1.75");
            assertEquals(new Root(1.75, 0), position(1));
            press(field, KeyCode.Z, true, false);
            assertFalse(field.getText().equals("1.75"));
            assertSame(field, view.scene().getFocusOwner());
            press(field, KeyCode.Y, true, false);
            assertEquals("1.75", field.getText());
            assertEquals(new Root(1.75, 0), position(1));

            press(field, KeyCode.ENTER);
            press(view.scene().getFocusOwner(), KeyCode.Z, true, false);
            assertEquals("1", field.getText());
            assertEquals(new Root(1, 0), position(1));
            assertFalse(model.canUndoProperty().get(), "all input was one step");
            field.requestFocus();
            press(field, KeyCode.Y, true, false);
            assertEquals(new Root(1.75, 0), position(1), "nothing was typed, so this is for the scene");
        });
    }

    @Test
    void leavingAFieldOrEscapeRestoresItsValueAndTheMessage() throws Exception {
        Fx.run(() -> {
            unfold("viewport");
            NumberField height = field("height");
            height.requestFocus();
            height.setText("1e300");
            assertFalse(text("#message").isEmpty());
            press(height, KeyCode.ESCAPE);
            assertEquals("4", height.getText());
            assertFalse(has(height, "invalid"));
            assertEquals("", text("#message"));

            height.setText("1e300");
            click(300, 100, 1);
            assertSame(pane, view.scene().getFocusOwner());
            assertEquals("4", height.getText());
            assertEquals("", text("#message"));

            height.requestFocus();
            height.setText("x");
            scroll(300, 100, 0, 40);
            assertSame(pane, view.scene().getFocusOwner());
            assertFalse(has(height, "invalid"));
        });
    }

    @Test
    void theFactorCanBeDraggedOnThePadAndReset() throws Exception {
        Fx.run(() -> {
            layout();
            FactorPad pad = find("#factor-pad", FactorPad.class);
            double middle = pad.getWidth() / 2;
            double axis = pad.getHeight() / 2;
            drag(pad, middle, axis, middle + 30, axis - 20, middle - 30, axis - 30);
            assertEquals(new Factor(0.5, 0.5), model.factor());
            assertEquals("0.5", text("#factor-im"));
            drag(pad, middle, axis, middle + 60, axis + 2);
            assertEquals(new Factor(2, 0), model.factor());
            assertTrue(text("#attraction-hint").contains("do not attract"));
            find("#reset-factor", Button.class).fire();
            assertEquals(Factor.ONE, model.factor());
            for (int i = 0; i < 3; i++) {
                model.undo();
            }
            assertFalse(model.canUndoProperty().get());
        });
    }

    /** As when another window takes the focus during a drag. */
    @Test
    void aDragWhoseReleaseWasLostEndsWithTheNextMove() throws Exception {
        Fx.run(() -> {
            layout();
            FactorPad pad = find("#factor-pad", FactorPad.class);
            Node thumb = find("#by-root-strength-slider", SettingSlider.class).lookup(".thumb");
            List<Runnable> lostDrags = List.of(
                    () -> dragWithoutRelease(pane, x(1), y(1), false),
                    () -> dragWithoutRelease(pane, 200, 150, false),
                    () -> dragWithoutRelease(pane, 200, 150, true),
                    () -> dragWithoutRelease(pad, 50, 50, false),
                    () -> dragWithoutRelease(thumb, 5, 5, false));
            for (Runnable lostDrag : lostDrags) {
                SceneState before = model.state();
                lostDrag.run();
                assertTrue(model.gestureProperty().get());
                mouse(pane, MouseEvent.MOUSE_MOVED, 300, 100, 0, false, false);
                assertFalse(model.gestureProperty().get());
                assertFalse(pane.lookup(".zoom-target").isVisible());
                SceneState after = model.state();
                mouse(pane, MouseEvent.MOUSE_DRAGGED, 320, 130, 1, false, false);
                mouse(pad, MouseEvent.MOUSE_DRAGGED, 30, 30, 1, false, false);
                assertEquals(after, model.state(), "nothing is dragged any more");
                model.undo();
                assertEquals(before, model.state());
                assertFalse(model.canUndoProperty().get());
            }
        });
    }

    private void dragWithoutRelease(Node target, double x, double y, boolean shift) {
        mouse(target, MouseEvent.MOUSE_PRESSED, x, y, 1, shift, true);
        mouse(target, MouseEvent.MOUSE_DRAGGED, x - 30, y + 20, 1, shift, false);
    }

    @Test
    void typingTheOldValueAgainLeavesNothingToUndo() throws Exception {
        Fx.run(() -> {
            NumberField field = field("root-1-re");
            field.requestFocus();
            field.setText("1.75");
            field.setText("1");
            pane.requestFocus();
            assertFalse(model.canUndoProperty().get());
        });
    }

    @Test
    void closingTheWindowAsksAboutChanges() throws Exception {
        Fx.run(() -> {
            model.moveRoot(1, 2, 2);
            stage.fireEvent(new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST));
            assertEquals(List.of("unsaved Untitled"), dialogs.calls);
            assertTrue(stage.isShowing());
            dialogs.answer = Dialogs.UnsavedChanges.DISCARD;
            stage.fireEvent(new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST));
            assertFalse(stage.isShowing());
        });
    }

    /** With the title bar of the window for custom colors, which has shown its color in the button until then. */
    @Test
    void closingTheCustomColorWindowRestoresTheButton() throws Exception {
        for (String id : List.of("root-1-color", "by-root-unconverged")) {
            ColorButton button = Fx.call(() -> find("#" + id, ColorButton.class));
            Color before = Fx.call(button::getValue);
            Stage custom = openCustomColors(button);
            Fx.run(() -> {
                webField(custom).setText("#123456");
                webField(custom).fireEvent(new ActionEvent());
                assertEquals(Color.web("#123456"), button.getValue());
                custom.fireEvent(new WindowEvent(custom, WindowEvent.WINDOW_CLOSE_REQUEST));
                assertFalse(custom.isShowing());
            });
            Fx.waitFor("the button shows the color in use", () -> button.getValue().equals(before));
            Fx.run(button::hide);
            assertFalse(Fx.call(() -> model.canUndoProperty().get()));

            Stage again = openCustomColors(button);
            Fx.run(() -> {
                webField(again).setText("#123456");
                webField(again).fireEvent(new ActionEvent());
                again.getScene().getRoot().lookupAll(".button").stream().map(Button.class::cast)
                        .filter(Button::isDefaultButton).findFirst().orElseThrow().fire();
            });
            Fx.run(() -> {
                assertEquals(Color.web("#123456"), button.getValue(), "a chosen color stays");
                assertTrue(model.canUndoProperty().get());
                model.undo();
                assertEquals(before, button.getValue());
                button.hide();
            });
        }
    }

    private static TextField webField(Stage custom) {
        custom.getScene().getRoot().applyCss();
        return custom.getScene().getRoot().lookupAll(".text-input").stream().filter(TextField.class::isInstance)
                .map(TextField.class::cast).filter(field -> field.getText().startsWith("#")).findFirst().orElseThrow();
    }

    private Stage openCustomColors(ColorButton button) throws Exception {
        return Fx.call(() -> {
            button.show();
            Hyperlink link = Window.getWindows().stream().map(window -> window.getScene().getRoot().lookup(".hyperlink"))
                    .filter(Objects::nonNull).map(Hyperlink.class::cast).findFirst().orElseThrow();
            link.fire();
            return Window.getWindows().stream().filter(window -> window instanceof Stage && window != stage)
                    .map(Stage.class::cast).findFirst().orElseThrow();
        });
    }

    /** They are also shortcuts in the menu. */
    @Test
    void homeAndDeleteBelongToAFieldWithTheFocus() throws Exception {
        Fx.run(() -> {
            model.selectRoot(1);
            model.setViewport(new Viewport(1, 1, 1));
            NumberField field = field("factor-re");
            field.requestFocus();
            field.end();
            press(field, KeyCode.DELETE);
            press(field, KeyCode.HOME);
            assertEquals(3, count());
            assertEquals(new Viewport(1, 1, 1), model.viewport());
            assertEquals(0, field.getCaretPosition());
        });
    }

    @Test
    void foldedSectionsAndTheWindowSizeAreRemembered() throws Exception {
        Fx.run(() -> {
            assertFalse(find("#section-viewport", TitledPane.class).isExpanded());
            unfold("viewport");
            find("#section-roots", TitledPane.class).setExpanded(false);
            stage.setWidth(900);
            stage.setHeight(700);
        });
        Fx.waitFor("the size is remembered", () -> new Dimension2D(900, 700).equals(settings.window()));
        assertFalse(settings.maximized());
        assertEquals(Set.of("roots", "preview-quality", "polynomial", "final-render"), settings.foldedSections());
        Fx.run(() -> {
            Stage next = new Stage();
            try (ExplorerView again = new ExplorerView(new ExplorerModel(), settings, dialogs, files)) {
                again.attachTo(next);
                assertEquals(900, next.getWidth());
                assertEquals(700, next.getHeight());
            }
        });
    }

    @Test
    void hiddenHandlesCannotBeDragged() throws Exception {
        Fx.run(() -> {
            find("#show-handles", CheckBox.class).setSelected(false);
            assertFalse(pane.rootHandles().isVisible());
            drag(pane, x(1), y(1), x(1) + 50, y(1));
            assertEquals(new Root(1, 0), position(1));
            assertFalse(model.viewport().equals(Viewport.DEFAULT));
        });
    }

    @Test
    void aMessageTellsThatThereAreTooManyRoots() throws Exception {
        Fx.run(() -> {
            while (!model.roots().isFull()) {
                find("#add-root", Button.class).fire();
            }
            layout();
            ScrollPane list = find("#root-list", ScrollPane.class);
            assertEquals(1, list.getVvalue(), 0.01, "the new root is visible");
            assertEquals("", text("#message"));
            Viewport before = model.viewport();
            model.handlesVisibleProperty().set(false); // so that this place is empty
            doubleClick(5, 5);
            assertEquals(64, count());
            assertEquals("There can be at most 64 roots", text("#message"));
            assertEquals(before, model.viewport());
        });
    }

    @Test
    void withoutRootsThereIsAHintOnADarkCanvas() throws Exception {
        Fx.run(() -> {
            layout();
            assertFalse(find("#empty-hint", Node.class).isVisible());
            for (int id = 1; id <= 3; id++) {
                model.removeRoot(id);
            }
        });
        waitForFinalPicture();
        Fx.run(() -> {
            layout();
            assertTrue(find("#empty-hint", Node.class).isVisible());
            assertTrue(pane.snapshot(null, null).getPixelReader().getColor(5, 5).getBrightness() < 0.1);
            doubleClick(200, 150);
        });
        waitForFinalPicture();
        Fx.run(() -> {
            layout();
            assertFalse(find("#empty-hint", Node.class).isVisible());
            assertTrue(pane.snapshot(null, null).getPixelReader().getColor(5, 5).getBrightness() > 0.2);
        });
    }

    @Test
    void thePolynomialFollowsTheRoots() throws Exception {
        Fx.waitFor("the polynomial is shown", () -> text("#polynomial").equals("z³ − 1"));
        Fx.run(() -> model.removeRoot(1));
        Fx.waitFor("the polynomial is updated", () -> text("#polynomial").equals("z² + z + 1"));
    }

    @Test
    void shortcutsSaveAndOpenScenes(@TempDir Path folder) throws Exception {
        Fx.run(() -> {
            model.moveRoot(1, 2, 2);
            dialogs.file = folder.resolve("a.json");
            press(pane, KeyCode.S, true, false);
            assertTrue(Files.exists(dialogs.file));
            press(pane, KeyCode.S, true, true);
            assertEquals(2, dialogs.calls.size());
            press(pane, KeyCode.N, true, false);
            assertEquals(new Root(1, 0), position(1));
            press(field("height"), KeyCode.O, true, false);
            assertEquals(new Root(2, 2), position(1));
            assertEquals("a.json - Fractal Explorer", view.document().titleProperty().get());
        });
    }

    @Test
    void handlesAreDrawnInTheColorOfTheirRootInsideAWhiteRing() throws Exception {
        Fx.run(() -> {
            model.setRootColor(1, 0x204060);
            layout();
            PixelReader shown = pane.snapshot(null, null).getPixelReader();
            int x = (int) x(1);
            int y = (int) y(1);
            assertEquals(Color.web("#204060"), shown.getColor(x, y));
            assertTrue(shown.getColor(x + 6, y).getBrightness() > 0.9);
            Color without = shown.getColor(x + 12, y);
            model.selectRoot(1);
            layout();
            Color with = pane.snapshot(null, null).getPixelReader().getColor(x + 12, y);
            assertTrue(with.getSaturation() < 0.2 && without.getSaturation() > 0.3, without + " -> " + with);
        });
    }
}

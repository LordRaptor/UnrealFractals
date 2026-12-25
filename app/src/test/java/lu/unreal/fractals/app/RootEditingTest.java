package lu.unreal.fractals.app;

import javafx.geometry.Dimension2D;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TitledPane;
import javafx.scene.image.PixelReader;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;
import lu.unreal.fractals.app.FractalControls.InputHelp;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.newton.Root;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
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
        return newton.roots().find(id).orElseThrow().position();
    }

    private int count() {
        return newton.roots().entries().size();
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
            assertEquals(4, newton.selectedRoot());
            assertPosition(re, im, position(4));
            assertEquals(Viewport.DEFAULT, model.viewport());
            press(pane, KeyCode.Z, true, false);
            assertEquals(3, count());
        });
    }

    /** Without numbers, nothing but the color would tell which row is meant elsewhere. */
    @Test
    void theRowsAreNumberedInTheirOrder() throws Exception {
        Fx.run(() -> {
            newton.removeRoot(1);
            newton.addRoot(new Root(1, 1));
            layout();
            assertEquals(List.of("1", "2", "3"),
                    List.of(text("#root-2-number"), text("#root-3-number"), text("#root-4-number")));
        });
    }

    @Test
    void theMenuAddsAndDeletesRoots() throws Exception {
        Fx.run(() -> {
            assertTrue(menuItem("Edit", "Delete root").isDisable(), "nothing is selected");
            menuItem("Edit", "Add root").fire();
            assertEquals(4, count());
            assertEquals(4, newton.selectedRoot());
            assertFalse(menuItem("Edit", "Delete root").isDisable());
            menuItem("Edit", "Delete root").fire();
            assertEquals(List.of(1, 2, 3), newton.roots().entries().stream().map(RootEntry::id).toList());
            assertTrue(menuItem("Edit", "Delete root").isDisable());
        });
    }

    @Test
    void theHelpSaysWhatCanBeDoneWithRoots() throws Exception {
        Fx.run(() -> {
            menuItem("Help", "Mouse and keyboard").fire();
            assertEquals("controls " + List.of(new InputHelp("Add a root", "Double-click an empty place"),
                    new InputHelp("Move a root", "Drag its handle"),
                    new InputHelp("Snap a root to the grid", "Hold Shift while dragging it"),
                    new InputHelp("Delete the selected root", "Delete")), dialogs.calls.getLast());
        });
    }

    @Test
    void aDoubleClickOnAHandleOnlySelectsIt() throws Exception {
        Fx.run(() -> {
            doubleClick(x(1), y(1));
            assertEquals(3, count());
            assertEquals(1, newton.selectedRoot());
            doubleClick(200, 150);
            assertEquals(4, count());
            click(300, 100, 1);
            assertEquals(RootList.NONE, newton.selectedRoot());
        });
    }

    /** The mouse does not move, but the handles do. */
    @Test
    void aHandleOnlyLooksHoveredWhileItIsUnderThePointer() throws Exception {
        Fx.run(() -> {
            double x = x(1);
            double y = y(1);
            Node handle = handles().getChildren().getFirst();
            layout();
            double normal = handle.getBoundsInLocal().getWidth();
            drag(pane, x, y, x + 60, y, x + 90, y);
            assertTrue(handle.getBoundsInLocal().getWidth() > normal);
            assertEquals(Cursor.OPEN_HAND, pane.getCursor());
            press(pane, KeyCode.Z, true, false);
            assertEquals(normal, handle.getBoundsInLocal().getWidth());
            assertNull(pane.getCursor());
            press(pane, KeyCode.Y, true, false);
            assertTrue(handle.getBoundsInLocal().getWidth() > normal);
            model.handlesVisibleProperty().set(false);
            assertNull(pane.getCursor());
            model.handlesVisibleProperty().set(true);
            assertEquals(Cursor.OPEN_HAND, pane.getCursor());
            model.zoomAt(0, 0, 2);
            assertNull(pane.getCursor());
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
            Node handle = handles().getChildren().getFirst();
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
            newton.moveRoot(2, 1, 0);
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
            assertTrue(newton.roots().find(2).isEmpty());
            assertNull(view.scene().lookup("#root-2-re"));
        });
    }

    /** On the map, another root is selected after each, so that a key held too long would delete all of them. */
    @Test
    void holdingDeleteRemovesOnlyOneRoot() throws Exception {
        Fx.run(() -> {
            newton.showOtherSide();
            for (int i = 0; i < 5; i++) {
                hold(pane, KeyCode.DELETE, false, false);
            }
            assertEquals(2, count());
            press(pane, KeyCode.DELETE);
            assertEquals(2, count(), "this was only the release");
            press(pane, KeyCode.DELETE);
            assertEquals(1, count());
            newton.showOtherSide();
            newton.selectRoot(newton.roots().entries().getFirst().id());
            NumberField field = field("root-" + newton.selectedRoot() + "-re");
            field.requestFocus();
            hold(field, KeyCode.DELETE, false, false);
            hold(pane, KeyCode.DELETE, false, false);
            assertEquals(1, count(), "it began while typing");
        });
    }

    @Test
    void theHandleUnderThePointerSaysWhichRootItIs() throws Exception {
        Fx.run(() -> {
            newton.removeRoot(1);
            layout();
            assertFalse(rootHint(3).isVisible());
            mouse(pane, MouseEvent.MOUSE_MOVED, x(3), y(3), 0, false, true);
            assertTrue(rootHint(3).isVisible());
            assertEquals("Root 2  " + ColorCodes.hex(newton.roots().colors().getLast()), rootHint(3).getText());
            assertFalse(rootHint(2).isVisible());
            assertTrue(rootHint(3).localToScene(rootHint(3).getLayoutBounds()).getMinX() > x(3), "right of the handle");
            mouse(pane, MouseEvent.MOUSE_PRESSED, x(3), y(3), 1, false, true);
            assertFalse(rootHint(3).isVisible(), "it would hide what changes while dragging");
            mouse(pane, MouseEvent.MOUSE_RELEASED, x(3), y(3), 1, false, true);
            assertTrue(rootHint(3).isVisible());
            // At the right edge there is only space on the other side.
            newton.moveRoot(3, model.geometry().re(pane.getWidth() - 10), 0);
            layout();
            mouse(pane, MouseEvent.MOUSE_MOVED, x(3), y(3), 0, false, true);
            layout();
            Label hint = rootHint(3);
            assertTrue(hint.getWidth() > 50);
            assertTrue(hint.localToScene(hint.getLayoutBounds()).getMaxX() <= x(3));
        });
    }

    private Label rootHint(int id) {
        return (Label) handles().getChildren().get(newton.content().number(id) - 1).lookup(".root-hint");
    }

    @Test
    void theListIsLinkedToTheHandles() throws Exception {
        Fx.run(() -> {
            click(x(3), y(3), 1);
            Node row = field("root-3-re").getParent();
            assertTrue(has(row, "selected"));
            assertFalse(has(field("root-1-re").getParent(), "selected"));
            mouse(field("root-1-re"), MouseEvent.MOUSE_PRESSED, 3, 3, 1, false, true);
            assertEquals(1, newton.selectedRoot());
            layout();
            assertTrue(has(handles().getChildren().getFirst(), "selected"));
            find("#root-1-delete", Button.class).fire();
            assertEquals(2, count());
            chooseColor("#root-2-color", "#123456");
            assertEquals(0x123456, newton.roots().find(2).orElseThrow().rgb());
        });
    }

    @Test
    void addsRandomRoots() throws Exception {
        Fx.run(() -> {
            assertEquals("5", field("random-count").getText());
            find("#add-random", Button.class).fire();
            assertEquals(8, count());
            field("random-count").setText("65");
            assertTrue(has(field("random-count"), "invalid"));
            field("random-count").setText("2");
            find("#add-random", Button.class).fire();
            assertEquals(10, count());
            model.undo();
            assertEquals(8, count());
            assertEquals("2", field("random-count").getText());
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
            assertEquals(new Factor(0.5, 0.5), newton.factor());
            assertEquals("0.5", text("#factor-im"));
            drag(pad, middle, axis, middle + 60, axis + 2);
            assertEquals(new Factor(2, 0), newton.factor());
            assertTrue(text("#attraction-hint").contains("do not attract"));
            find("#reset-factor", Button.class).fire();
            assertEquals(Factor.ONE, newton.factor());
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
                    () -> dragWithoutRelease(pane, MouseButton.PRIMARY, x(1), y(1)),
                    () -> dragWithoutRelease(pane, MouseButton.PRIMARY, 200, 150),
                    () -> dragWithoutRelease(pane, MouseButton.MIDDLE, 200, 150),
                    () -> dragWithoutRelease(pad, MouseButton.PRIMARY, 50, 50),
                    () -> dragWithoutRelease(thumb, MouseButton.PRIMARY, 5, 5));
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

    private void dragWithoutRelease(Node target, MouseButton button, double x, double y) {
        mouse(target, MouseEvent.MOUSE_PRESSED, button, x, y, 1, false, true);
        mouse(target, MouseEvent.MOUSE_DRAGGED, button, x - 30, y + 20, 1, false, false);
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
            newton.moveRoot(1, 2, 2);
            stage.fireEvent(new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST));
            assertEquals(List.of("unsaved your Newton scene"), dialogs.calls);
            assertTrue(stage.isShowing());
            dialogs.answer = Dialogs.UnsavedChanges.DISCARD;
            stage.fireEvent(new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST));
            assertFalse(stage.isShowing());
        });
    }

    /** They are also shortcuts in the menu. */
    @Test
    void homeAndDeleteBelongToAFieldWithTheFocus() throws Exception {
        Fx.run(() -> {
            newton.selectRoot(1);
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
            assertFalse(handles().isVisible());
            drag(pane, x(1), y(1), x(1) + 50, y(1));
            assertEquals(new Root(1, 0), position(1));
            assertFalse(model.viewport().equals(Viewport.DEFAULT));
        });
    }

    @Test
    void aMessageTellsThatThereAreTooManyRoots() throws Exception {
        Fx.run(() -> {
            while (!newton.roots().isFull()) {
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
                newton.removeRoot(id);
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
        Fx.run(() -> newton.removeRoot(1));
        Fx.waitFor("the polynomial is updated", () -> text("#polynomial").equals("z² + z + 1"));
    }

    @Test
    void shortcutsSaveAndOpenScenes(@TempDir Path folder) throws Exception {
        Fx.run(() -> {
            newton.moveRoot(1, 2, 2);
            dialogs.file = folder.resolve("a.json");
            press(pane, KeyCode.S, true, false);
            assertTrue(Files.exists(dialogs.file));
            press(pane, KeyCode.S, true, true);
            assertEquals(2, dialogs.calls.size());
            press(pane, KeyCode.N, true, false);
            assertEquals(new Root(1, 0), position(1));
            press(field("height"), KeyCode.O, true, false);
            assertEquals(new Root(2, 2), position(1));
            assertEquals("a.json - Unreal Fractals", view.document().titleProperty().get());
        });
    }

    @Test
    void handlesAreDrawnInTheColorOfTheirRootInsideAWhiteRing() throws Exception {
        Fx.run(() -> {
            newton.setRootColor(1, 0x204060);
            layout();
            PixelReader shown = pane.snapshot(null, null).getPixelReader();
            int x = (int) x(1);
            int y = (int) y(1);
            assertEquals(Color.web("#204060"), shown.getColor(x, y));
            assertTrue(shown.getColor(x + 6, y).getBrightness() > 0.9);
            Color without = shown.getColor(x + 12, y);
            newton.selectRoot(1);
            layout();
            Color with = pane.snapshot(null, null).getPixelReader().getColor(x + 12, y);
            assertTrue(with.getSaturation() < 0.2 && without.getSaturation() > 0.3, without + " -> " + with);
        });
    }
}

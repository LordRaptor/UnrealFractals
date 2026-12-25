package lu.unreal.fractals.app;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.event.Event;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.newton.Root;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The grid over the picture while a root is dragged, and snapping to it. */
class RootDragGridTest extends WindowTest {

    private Root position(int id) {
        return newton.roots().find(id).orElseThrow().position();
    }

    private double x(double re) {
        return model.geometry().x(re);
    }

    private double y(double im) {
        return model.geometry().y(im);
    }

    private void press(double re, double im) {
        mouse(pane, MouseEvent.MOUSE_PRESSED, x(re), y(im), 1, false, true);
    }

    private void move(double re, double im, boolean shift) {
        mouse(pane, MouseEvent.MOUSE_DRAGGED, x(re), y(im), 1, shift, false);
        layout();
    }

    private void letGo() {
        mouse(pane, MouseEvent.MOUSE_RELEASED, 0, 0, 1, false, false);
        layout();
    }

    private void shift(boolean isDown) {
        Event.fireEvent(view.scene().getFocusOwner(), new KeyEvent(isDown ? KeyEvent.KEY_PRESSED : KeyEvent.KEY_RELEASED, "", "",
                KeyCode.SHIFT, isDown, false, false, false));
        layout();
    }

    private boolean isShown() {
        DragGridView grid = pane.dragGrid();
        assertEquals(grid.lines().isVisible(), grid.position().isVisible());
        assertEquals(grid.lines().isVisible(), grid.grid() != null);
        return grid.lines().isVisible();
    }

    private String label() {
        return pane.dragGrid().position().getText();
    }

    @Test
    void theGridIsThereFromTheFirstMovementUntilTheRelease() throws Exception {
        Fx.run(() -> {
            layout();
            assertFalse(isShown());
            press(1, 0);
            layout();
            assertFalse(isShown(), "only pressed");
            mouse(pane, MouseEvent.MOUSE_DRAGGED, x(1) + 1, y(0), 1, false, true);
            layout();
            assertFalse(isShown(), "an unsteady hand");
            move(0.5, 0.31, false);
            assertTrue(isShown());
            assertEquals(Notation.CARTESIAN, pane.dragGrid().grid().notation());
            assertEquals(pane.getWidth(), pane.dragGrid().lines().getWidth());
            assertEquals(Numbers.complex(position(1).re(), position(1).im(), model.geometry().unitsPerPixel()), label());
            assertTrue(pane.dragGrid().lines().isMouseTransparent() && pane.dragGrid().position().isMouseTransparent());
            assertTrue(pane.dragGrid().lines().getParent().getChildrenUnmodifiable().indexOf(pane.dragGrid().lines())
                    < pane.dragGrid().lines().getParent().getChildrenUnmodifiable().indexOf(handles()));
            letGo();
            assertFalse(isShown());
        });
    }

    @Test
    void itIsOnlyDrawnAgainIfTheViewOrTheNotationChanges() throws Exception {
        Fx.run(() -> {
            press(1, 0);
            move(0.5, 0.31, false);
            DragGrid first = pane.dragGrid().grid();
            move(0.7, 0.1, false);
            move(0.7, 0.2, true);
            assertSame(first, pane.dragGrid().grid());
            settings.notationProperty().set(Notation.POLAR);
            move(0.7, 0.1, false);
            DragGrid polar = pane.dragGrid().grid();
            assertNotSame(first, polar);
            assertEquals(Notation.POLAR, polar.notation());
            scroll(100, 100, 0, 80);
            layout();
            assertEquals(model.geometry(), pane.dragGrid().grid().geometry());
            assertEquals(handles().getChildren().getFirst().getLayoutX(), x(position(1).re()), 1e-6);
            letGo();
        });
    }

    @Test
    void itGoesWithTheDragWhateverEndsThat() throws Exception {
        Fx.run(() -> {
            SceneState scene = model.state();
            Runnable[] ends = {
                    () -> mouse(pane, MouseEvent.MOUSE_MOVED, 5, 5, 0, false, false), // the release was lost
                    () -> model.load(scene),
                    newton::showOtherSide,
                    () -> model.chooseFractal(NovaModule.INSTANCE, SceneState.startingWith(NovaModule.INSTANCE.start())),
                    () -> newton.removeRoot(1)};
            for (int i = 0; i < ends.length; i++) {
                model.load(scene);
                layout();
                press(position(1).re(), position(1).im());
                move(0.5, 0.31, false);
                assertTrue(isShown(), "" + i);
                ends[i].run();
                layout();
                assertFalse(isShown(), "" + i);
                letGo();
            }
        });
    }

    @Test
    void otherDragsHaveNoGrid() throws Exception {
        Fx.run(() -> {
            for (MouseButton button : new MouseButton[]{MouseButton.PRIMARY, MouseButton.MIDDLE}) {
                mouse(pane, MouseEvent.MOUSE_PRESSED, button, 50, 50, 1, false, true);
                mouse(pane, MouseEvent.MOUSE_DRAGGED, button, 90, 90, 1, false, false);
                layout();
                assertFalse(isShown());
                model.endGesture();
            }
            model.chooseFractal(NovaModule.INSTANCE, SceneState.startingWith(NovaModule.INSTANCE.start()));
            layout();
            NovaModel nova = new NovaModel(model);
            press(nova.re(), nova.im());
            move(nova.re() + 0.2, 0.3, false);
            assertTrue(nova.re() != 0 || nova.im() != 0);
            assertFalse(isShown());
            letGo();
        });
    }

    @Test
    void itAlsoAppearsOnTheMapOfARoot() throws Exception {
        Fx.run(() -> {
            newton.selectRoot(2);
            newton.showOtherSide();
            layout();
            press(position(2).re(), position(2).im());
            move(0.52, 0.31, true);
            assertTrue(isShown());
            letGo();
            assertEquals(position(2), snapped(position(2)));
            assertFalse(isShown());
        });
    }

    private Root snapped(Root place) {
        Offset nearest = new DragGrid(model.geometry(), settings.notation()).nearest(place.re(), place.im()).orElseThrow();
        return new Root(nearest.x(), nearest.y());
    }

    @Test
    void shiftSnapsToACrossingInOneStep() throws Exception {
        Fx.run(() -> {
            model.setViewport(new Viewport(0, 0, 2));
            model.load(model.state()); // nothing to undo
            layout();
            double step = new DragGrid(model.geometry(), Notation.CARTESIAN).step();
            assertEquals(0.2, step, 0.11);
            press(1, 0);
            move(0.62, 0.41, true);
            assertEquals(new Root(0.6, 0.4), position(1));
            assertEquals("0.6 + 0.4i", label());
            letGo();
            assertEquals(new Root(0.6, 0.4), position(1));
            model.undo();
            assertEquals(new Root(1, 0), position(1));
            assertFalse(model.canUndoProperty().get());
        });
    }

    /** Where the root would be counts, not the pointer that holds it at its edge. */
    @Test
    void theEdgeOfAHandleMakesNoDifference() throws Exception {
        Fx.run(() -> {
            double points = new DragGrid(model.geometry(), Notation.CARTESIAN).step() / model.geometry().unitsPerPixel()
                    / model.geometry().scale();
            mouse(pane, MouseEvent.MOUSE_PRESSED, x(1) + 10, y(0), 1, false, true);
            mouse(pane, MouseEvent.MOUSE_DRAGGED, x(1) + 10 + points / 2 - 5, y(0), 1, true, false);
            assertEquals(new Root(1, 0), position(1));
            letGo();
        });
    }

    @Test
    void theShiftKeyWorksWithoutAMovement() throws Exception {
        Fx.run(() -> {
            press(1, 0);
            shift(true);
            shift(false);
            assertEquals(new Root(1, 0), position(1));
            assertFalse(isShown());
            move(0.53, 0.33, false);
            Root free = position(1);
            shift(true);
            assertEquals(snapped(free), position(1));
            shift(false);
            assertEquals(free, position(1));
            letGo();
            shift(true);
            assertEquals(free, position(1), "nothing is dragged");
        });
    }

    /** Also if the mouse does not move, so that the root is always on the grid being shown. */
    @Test
    void aSnappedRootFollowsEveryChangeOfTheView() throws Exception {
        Fx.run(() -> {
            Region root = (Region) view.scene().getRoot();
            double width = root.getWidth();
            double height = root.getHeight();
            for (Notation notation : Notation.values()) {
                settings.notationProperty().set(notation);
                model.load(model.state());
                layout();
                SceneState before = model.state();
                double x = x(0.7137);
                double y = y(0.2871);
                press(1, 0);
                move(0.7137, 0.2871, true);
                assertIsOnCrossingNear(x, y);
                for (double wheel : new double[]{40, -40}) {
                    for (int i = 0; i < 20; i++) {
                        scroll(x, y, 0, wheel);
                        layout();
                        assertIsOnCrossingNear(x, y);
                    }
                }
                scroll(x, y, 0, -200);
                layout();
                assertIsOnCrossingNear(x, y);
                press(pane, KeyCode.HOME);
                layout();
                assertIsOnCrossingNear(x, y);
                model.setViewport(new Viewport(0.5, 0.5, 1.5));
                layout();
                assertIsOnCrossingNear(x, y);
                for (double factor : new double[]{0.8, 0.9, 1}) {
                    root.resize(width * factor, height * factor);
                    layout();
                    assertIsOnCrossingNear(x, y);
                }
                letGo();
                model.undo();
                assertEquals(before, model.state(), "one step");
                assertFalse(model.canUndoProperty().get());
            }
        });
    }

    private void assertIsOnCrossingNear(double x, double y) {
        Optional<Offset> nearest = new DragGrid(model.geometry(), settings.notation())
                .nearest(model.geometry().re(x), model.geometry().im(y));
        Root now = position(1);
        // Far into a zoom there may be no crossing between two rays.
        assertEquals(nearest.map(place -> new Root(place.x(), place.y())).orElseGet(() -> newton.rootAt(x, y)), now);
        assertTrue(now.re() >= model.geometry().re(0) && now.re() <= model.geometry().re(pane.getWidth()), "in sight");
        assertTrue(now.im() <= model.geometry().im(0) && now.im() >= model.geometry().im(pane.getHeight()), "in sight");
        assertEquals(model.geometry(), pane.dragGrid().grid().geometry());
        assertEquals(x(now.re()), handles().getChildren().getFirst().getLayoutX(), 1e-6);
        if (nearest.isEmpty()) {
            return;
        }
        assertEquals(settings.notation() == Notation.POLAR ? PolarPoint.of(now.re(), now.im()).toString()
                : Numbers.exact(now.re(), now.im()), label());
        if (settings.notation() == Notation.CARTESIAN) {
            assertEquals(Numbers.exact(now.re()), text("#root-1-re"));
        }
    }

    /** Between two rays there is no crossing, so it is where the pointer holds it. */
    @Test
    void withoutACrossingInSightTheRootIsAtThePointer() throws Exception {
        Fx.run(() -> {
            settings.notationProperty().set(Notation.POLAR);
            double x = x(0.71);
            double y = y(0.29);
            press(1, 0);
            move(0.71, 0.29, true);
            scroll(x, y, 0, 40 * 30);
            layout();
            assertEquals(newton.rootAt(x, y), position(1));
            letGo();
        });
    }

    @Test
    void withoutShiftZoomingDoesNotMoveTheRoot() throws Exception {
        Fx.run(() -> {
            press(1, 0);
            move(0.71, 0.29, false);
            Root before = position(1);
            scroll(50, 50, 0, 200);
            layout();
            assertEquals(before, position(1));
            letGo();
            model.zoomAt(50, 50, 2);
            assertEquals(before, position(1));
        });
    }

    /** The button may have been released where the window could not see it. */
    @Test
    void whileTheWindowHasNoFocusOnlyAMovementContinuesTheDrag() throws Exception {
        Fx.run(() -> {
            press(1, 0);
            move(0.53, 0.33, false);
            Root free = position(1);
            view.controls().windowLeft();
            shift(true);
            assertEquals(free, position(1));
            move(0.53, 0.33, true);
            Root onCrossing = position(1);
            assertEquals(snapped(free), onCrossing);
            view.controls().windowLeft();
            shift(false);
            scroll(50, 50, 0, 200);
            assertEquals(onCrossing, position(1));
            move(0.53, 0.33, false);
            assertEquals(newton.rootAt(x(0.53), y(0.33)), position(1), "the button was still down");
            shift(true);
            assertEquals(snapped(free), position(1));
            letGo();
        });
    }

    @Test
    void polarCrossingsHaveExactNumbers() throws Exception {
        Fx.run(() -> {
            settings.notationProperty().set(Notation.POLAR);
            model.setViewport(new Viewport(0, 0, 5));
            layout();
            press(1, 0);
            move(0.35, 0.36, false);
            assertEquals(PolarPoint.of(position(1).re(), position(1).im()).text(model.geometry().unitsPerPixel()), label());
            move(0.35, 0.36, true);
            assertEquals("0.5 ∠ 45°", label());
            assertEquals("0.5", text("#root-1-distance"));
            assertEquals("45", text("#root-1-angle"));
            move(0.01, 0.02, true);
            assertEquals(new Root(0, 0), position(1));
            assertEquals("0 ∠ 0°", label());
            letGo();
        });
    }

    /** These differ in the last digit from what is calculated for the angle. */
    @Test
    void aRootSnapsExactlyOntoAnother() throws Exception {
        Fx.run(() -> {
            settings.notationProperty().set(Notation.POLAR);
            press(1, 0);
            move(-0.49, 0.85, true);
            assertEquals(2, newton.roots().highestMultiplicity());
            move(0.99, 0.01, true);
            letGo();
            assertEquals(new Root(1, 0), position(1));
            assertFalse(model.canUndoProperty().get(), "back where it was");
        });
    }

    @Test
    void crossingsOutsideTheRangeAreRefused() throws Exception {
        Fx.run(() -> {
            model.setViewport(new Viewport(9e8, 0, 9e8));
            newton.moveRoot(1, 9e8, 0);
            layout();
            press(9e8, 0);
            move(1.2e9, 0, true);
            assertEquals(new Root(9e8, 0), position(1));
            assertEquals(ExplorerModel.Limit.RANGE, model.limitProperty().get());
            assertTrue(isShown());
            letGo();
        });
    }

    @Test
    void shiftBeforeTheDragStillDrawsARectangle() throws Exception {
        Fx.run(() -> {
            mouse(pane, MouseEvent.MOUSE_PRESSED, x(1), y(0), 1, true, true);
            mouse(pane, MouseEvent.MOUSE_DRAGGED, x(1) + 80, y(0) + 80, 1, true, false);
            layout();
            assertFalse(isShown());
            assertEquals(new Root(1, 0), position(1));
            model.endGesture();
        });
    }
}

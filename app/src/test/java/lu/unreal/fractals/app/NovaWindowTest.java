package lu.unreal.fractals.app;

import javafx.event.Event;
import javafx.geometry.Point2D;
import javafx.scene.Cursor;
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
import lu.unreal.fractals.app.NovaContent.Point;
import lu.unreal.fractals.app.NovaContent.Start;
import lu.unreal.fractals.engine.PreviewRequest;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.newton.CriticalPoint;
import lu.unreal.fractals.fractal.newton.NovaFormula;
import lu.unreal.fractals.fractal.newton.Root;
import lu.unreal.fractals.scene.ImageSize;
import lu.unreal.fractals.scene.Quality;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.util.List;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Both sides of a Nova fractal in the window, with c and the roots in the same picture. */
class NovaWindowTest extends WindowTest {

    private final NovaModel nova = new NovaModel(model);

    NovaWindowTest() {
        super(new ExplorerModel(FractalModules.OF_THE_APP, NovaContent.START, System::nanoTime));
    }

    private OtherSidePicture small() {
        return ((NovaControls) view.controls()).otherSide();
    }

    private RootHandles rootHandles() {
        return ((NovaControls) view.controls()).rootHandles();
    }

    private void waitForSmallPicture() throws Exception {
        Fx.waitFor("the small picture is final", () -> {
            layout();
            return small().isFinal();
        });
    }

    private double cx() {
        return model.geometry().x(nova.re());
    }

    private double cy() {
        return model.geometry().y(nova.im());
    }

    private Root root(int id) {
        return nova.roots().find(id).orElseThrow().position();
    }

    private double x(int id) {
        return model.geometry().x(root(id).re());
    }

    private double y(int id) {
        return model.geometry().y(root(id).im());
    }

    private void showPicture() {
        if (nova.isMapShown()) {
            nova.showOtherSide();
        }
        layout();
    }

    @SuppressWarnings("unchecked")
    private void chooseFractal(FractalModule module) {
        ((ComboBox<FractalModule>) find("#fractal", ComboBox.class)).setValue(module);
        layout();
    }

    private void move(double x, double y) {
        mouse(pane, MouseEvent.MOUSE_MOVED, x, y, 0, false, true);
    }

    private double handleSize(int index) {
        return rootHandles().getChildren().get(index).getBoundsInLocal().getWidth();
    }

    // The map

    @Test
    void theMapOnlyShowsC() throws Exception {
        waitForSmallPicture();
        PreviewRequest map = model.previewRequestProperty().get();
        Fx.run(() -> {
            assertFalse(rootHandles().isVisible());
            assertTrue(find("#point-handle", Node.class).isVisible());
            Viewport before = model.viewport();
            move(x(2), y(2));
            assertNull(pane.getCursor(), "a root would be here in the picture");
            drag(pane, x(2), y(2), x(2) + 30, y(2) + 20, x(2) + 60, y(2));
            assertEquals(NovaContent.START.roots(), nova.roots());
            assertNotEquals(before, model.viewport(), "the map was dragged");
            model.undo();

            double x = cx();
            double y = cy();
            drag(pane, x + 6, y, x + 60, y + 10, x + 106, y - 50);
            assertEquals(x + 100, cx(), 0.6, "it is held where it was grabbed");
            assertEquals(y - 50, cy(), 0.6);
            assertEquals(before, model.viewport());
            assertEquals(map, model.previewRequestProperty().get(), "the map stays as it is");
            assertEquals(Numbers.exact(nova.re()), text("#c-re"));
            assertEquals(nova.content().status(), text("#fractal-state"));
        });
        waitForSmallPicture();
        Fx.run(() -> {
            NovaFormula shown = (NovaFormula) small().preview().frameProperty().get().source().definition().parameters();
            assertEquals(nova.re(), shown.cRe());
            press(pane, KeyCode.Z, true, false);
            assertEquals(NovaContent.START, model.content(), "one step");
        });
    }

    @Test
    void aDoubleClickOpensThePictureOfThatPlace() throws Exception {
        Fx.run(() -> {
            doubleClick(model.geometry().x(-0.7), model.geometry().y(0.25));
            assertFalse(nova.isMapShown());
            assertEquals(-0.7, nova.re(), 0.003);
            assertEquals(0.25, nova.im(), 0.003);
            assertEquals(3, nova.roots().entries().size(), "no root was added");
            layout();
            assertTrue(rootHandles().isVisible());
            assertEquals("Parameter c", find("#section-nova-c", TitledPane.class).getText());
            press(pane, KeyCode.Z, true, false);
            assertEquals(NovaContent.START, model.content(), "one step");
            doubleClick(cx() + 5, cy());
            assertFalse(nova.isMapShown());
            assertEquals(new Point(-0.46, 0.03), nova.content().c(), "the handle keeps its point");
        });
        waitForFinalPicture();
    }

    /** There are no roots on the map that a click could miss, so it says nothing about the one selected in the list. */
    @Test
    void aDoubleClickOnTheMapKeepsTheSelectedRoot() throws Exception {
        Fx.run(() -> {
            nova.selectRoot(2);
            doubleClick(model.geometry().x(-0.7), model.geometry().y(0.25));
            assertFalse(nova.isMapShown());
            assertEquals(2, nova.selectedRoot());
            click(120, 90, 1);
            assertEquals(RootList.NONE, nova.selectedRoot(), "a click on empty space of the picture");
        });
    }

    // The picture with c and the roots

    @Test
    void rootsAndCCanBeDraggedInThePicture() throws Exception {
        Fx.run(() -> {
            showPicture();
            double x = x(1);
            double y = y(1);
            move(x, y);
            assertEquals(Cursor.OPEN_HAND, pane.getCursor());
            drag(pane, x, y, x + 30, y, x + 60, y - 20);
            assertEquals(x + 60, x(1), 0.6);
            assertEquals(1, nova.selectedRoot());
            assertEquals(new Point(-0.46, 0.03), nova.content().c());

            Root before = root(1);
            double pointX = cx();
            double pointY = cy();
            drag(pane, pointX, pointY, pointX + 50, pointY + 70, pointX + 60, pointY + 80);
            assertEquals(pointX + 60, cx(), 0.6);
            assertEquals(before, root(1));
            assertEquals(1, nova.selectedRoot(), "c is not a root");

            doubleClick(cx(), cy());
            assertFalse(nova.isMapShown(), "there is nothing to open here");
            assertEquals(3, nova.roots().entries().size());
            doubleClick(120, 90);
            assertEquals(4, nova.roots().entries().size());
            assertEquals(4, nova.selectedRoot());
            press(pane, KeyCode.DELETE);
            assertEquals(3, nova.roots().entries().size());
            assertEquals(NovaFormula.class, model.state().definition().parameters().getClass());
        });
        waitForFinalPicture();
    }

    /** The nearest is meant. Otherwise one of them could never be moved again. */
    @Test
    void whereARootAndCOverlapBothCanBeReached() throws Exception {
        Fx.run(() -> {
            showPicture();
            CanvasGeometry geometry = model.geometry();
            nova.moveTo(geometry.re(x(1) + 8), root(1).im());
            layout();
            double x = x(1);
            double y = y(1);
            move(x + 6, y);
            assertTrue(find(".handle-hint", Node.class).isVisible());
            assertEquals(handleSize(1), handleSize(0), "only one looks hovered");
            move(x + 2, y);
            assertFalse(find(".handle-hint", Node.class).isVisible());
            assertTrue(handleSize(0) > handleSize(1));
            drag(pane, x + 2, y, x + 2, y + 50, x + 2, y + 90);
            assertEquals(y + 90, y(1), 0.6);
            model.undo();
            Root before = root(1);
            drag(pane, x + 6, y, x + 6, y + 50, x + 6, y + 90);
            assertEquals(y + 90, cy(), 0.6);
            assertEquals(before, root(1));
            model.undo();

            nova.moveTo(before.re(), before.im()); // exactly the same place
            nova.selectRoot(RootList.NONE);
            layout();
            Node handles = find("#point-handle", Node.class).getParent();
            assertTrue(handles.getViewOrder() < rootHandles().getViewOrder(), "c is on top");
            drag(pane, x, y, x, y + 50, x, y + 90);
            assertEquals(before, root(1));
            assertEquals(y + 90, cy(), 0.6);
            model.undo();
            nova.selectRoot(1);
            layout();
            assertTrue(handles.getViewOrder() > rootHandles().getViewOrder(), "a root selected in the list is");
            drag(pane, x, y, x, y + 50, x, y + 90);
            assertEquals(y + 90, y(1), 0.6);
            assertEquals(new Point(before.re(), before.im()), nova.content().c());
        });
    }

    /** While one of them is dragged over the other, that must not react. */
    @Test
    void draggingOneOverTheOtherOnlyMovesTheOne() throws Exception {
        Fx.run(() -> {
            showPicture();
            double x = x(2);
            double y = y(2);
            double pointX = cx();
            double pointY = cy();
            mouse(pane, MouseEvent.MOUSE_PRESSED, x, y, 1, false, true);
            mouse(pane, MouseEvent.MOUSE_DRAGGED, pointX, pointY, 1, false, false);
            assertEquals(Cursor.CLOSED_HAND, pane.getCursor());
            assertFalse(find(".handle-hint", Node.class).isVisible());
            mouse(pane, MouseEvent.MOUSE_DRAGGED, pointX + 80, pointY, 1, false, false);
            mouse(pane, MouseEvent.MOUSE_RELEASED, pointX + 80, pointY, 1, false, false);
            assertEquals(new Point(-0.46, 0.03), nova.content().c());
            assertEquals(pointX + 80, x(2), 0.6);

            mouse(pane, MouseEvent.MOUSE_PRESSED, pointX, pointY, 1, false, true);
            mouse(pane, MouseEvent.MOUSE_DRAGGED, x(3), y(3), 1, false, false);
            assertEquals(handleSize(0), handleSize(2), "the root below does not look hovered");
            mouse(pane, MouseEvent.MOUSE_RELEASED, x(3), y(3), 1, false, false);
            assertEquals(NovaContent.START.roots().find(3), nova.roots().find(3));
        });
    }

    @Test
    void anInterruptedDragLeavesEverythingThere() throws Exception {
        Fx.run(() -> {
            showPicture();
            for (double[] start : new double[][]{{cx(), cy()}, {x(1), y(1)}}) {
                mouse(pane, MouseEvent.MOUSE_PRESSED, start[0], start[1], 1, false, true);
                mouse(pane, MouseEvent.MOUSE_DRAGGED, start[0] + 40, start[1], 1, false, false);
                NovaContent then = nova.content();
                model.endGesture();
                mouse(pane, MouseEvent.MOUSE_DRAGGED, start[0] + 90, start[1] + 50, 1, false, false);
                mouse(pane, MouseEvent.MOUSE_RELEASED, start[0] + 90, start[1] + 50, 1, false, false);
                assertEquals(then, nova.content());
            }
            assertEquals(new Viewport(1, 0, 5), model.viewport());
        });
    }

    @Test
    void nothingLooksHoveredThatIsNotUnderThePointer() throws Exception {
        Fx.run(() -> {
            showPicture();
            double x = x(1);
            double y = y(1);
            drag(pane, x, y, x + 60, y, x + 90, y);
            assertTrue(handleSize(0) > handleSize(1));
            press(pane, KeyCode.Z, true, false);
            assertEquals(handleSize(1), handleSize(0));
            assertNull(pane.getCursor());
            press(pane, KeyCode.Y, true, false);
            assertNotNull(pane.getCursor());
            nova.showOtherSide();
            assertNull(pane.getCursor(), "there are no roots on the map");
            nova.showOtherSide();
            assertNotNull(pane.getCursor());
            chooseFractal(MandelbrotModule.INSTANCE);
            assertNull(pane.getCursor());
            chooseFractal(NovaModule.INSTANCE);
            assertNotNull(pane.getCursor());
        });
    }

    /** With c, a point ends near a root but not at it. */
    @Test
    void theStatusBarSaysWhereThePointUnderThePointerEnds() throws Exception {
        Fx.run(() -> {
            nova.moveTo(0.05, 0);
            showPicture();
            move(x(1), y(1));
            assertEquals("", text("#pointer-result"), "nothing was calculated yet");
        });
        waitForFinalPicture();
        Fx.run(() -> {
            assertEquals("ends near root 1  #52B6FF", text("#pointer-result"));
            nova.showOtherSide();
            layout();
            mouse(pane, MouseEvent.MOUSE_MOVED, 5, 5, 0, false, true);
        });
        waitForFinalPicture();
        Fx.run(() -> {
            // All over the map, everywhere is a result.
            for (int x = 5; x < pane.getWidth(); x += 50) {
                for (int y = 5; y < pane.getHeight(); y += 50) {
                    move(x, y);
                    assertTrue(text("#pointer-result").matches("ends near root [123]  #[0-9A-F]{6}|never settles"),
                            x + ", " + y + ": " + text("#pointer-result"));
                }
            }
        });
    }

    // The small picture

    @Test
    void theSmallMapMovesC() throws Exception {
        Fx.run(this::showPicture);
        waitForFinalPicture();
        waitForSmallPicture();
        PreviewRequest map = Fx.call(() -> small().requested());
        Fx.run(() -> {
            CanvasGeometry geometry = new CanvasGeometry(nova.otherSide().viewport(), AspectRatio.MATCH_WINDOW,
                    small().getWidth(), small().getHeight(), 1);
            drag(small(), 30, 30, 50, 60, geometry.x(-0.66), geometry.y(0.1));
            assertEquals(-0.66, nova.re(), 0.02);
            assertEquals(0.1, nova.im(), 0.02);
            layout();
            assertEquals(map, small().requested(), "the map stays as it is");
        });
        waitForFinalPicture();
        Fx.run(() -> {
            NovaFormula shown = (NovaFormula) view.preview().frameProperty().get().source().definition().parameters();
            assertEquals(nova.re(), shown.cRe());
        });
    }

    @Test
    void aDoubleClickOnTheSmallPictureOpensItOnlyOnce() throws Exception {
        Fx.run(() -> {
            layout();
            for (int clicks = 1; clicks <= 2; clicks++) {
                mouse(small(), MouseEvent.MOUSE_PRESSED, 40, 40, clicks, false, true);
                mouse(small(), MouseEvent.MOUSE_RELEASED, 40, 40, clicks, false, true);
            }
            assertFalse(nova.isMapShown());
            model.undo();
            assertFalse(model.canUndoProperty().get());
        });
    }

    @Test
    void theWheelOnlyZoomsTheSmallMapIfThePointerWasBroughtThere() throws Exception {
        Fx.run(() -> {
            showPicture();
            Viewport map = nova.otherSide().viewport();
            wheelOverSmall();
            assertEquals(map, nova.otherSide().viewport());
            find("#sections", ScrollPane.class).setVvalue(0);
            layout();
            mouse(small(), MouseEvent.MOUSE_ENTERED, 50, 50, 0, false, true);
            mouse(small(), MouseEvent.MOUSE_MOVED, 100, 50, 0, false, true);
            wheelOverSmall();
            assertTrue(nova.otherSide().viewport().height() < map.height());
            assertEquals(new Viewport(1, 0, 5), model.viewport());
        });
    }

    private void wheelOverSmall() {
        Point2D scene = small().localToScene(100, 50);
        Event.fireEvent(small(), new ScrollEvent(ScrollEvent.SCROLL, scene.getX(), scene.getY(), 0, 0, false, false, false,
                false, false, false, 0, 40, 0, 40, ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0,
                new PickResult(view.scene().getRoot(), scene.getX(), scene.getY())));
    }

    /** The picture of c at the critical point has the values of the map at c. */
    @Test
    void bothSidesAgree() throws Exception {
        Fx.run(() -> {
            nova.setFactor(0.8, 0.1);
            model.setColorModel(model.coloring().models().getLast());
        });
        for (double[] place : new double[][]{{0.3, 0.2}, {-1, 0.4}}) {
            Fx.run(() -> {
                model.setViewport(new Viewport(place[0], place[1], 1e-6));
                nova.moveTo(place[0], place[1]);
            });
            waitForFinalPicture();
            int onTheMap = Fx.call(this::colorInTheMiddle);
            Fx.run(() -> {
                nova.showOtherSide();
                CriticalPoint start = nova.startPoint();
                model.setViewport(new Viewport(start.re(), start.im(), 1e-6));
            });
            waitForFinalPicture();
            assertEquals(onTheMap, Fx.call(this::colorInTheMiddle));
            Fx.run(nova::showOtherSide);
        }
    }

    private int colorInTheMiddle() {
        PaintedFrame frame = view.preview().frameProperty().get();
        return frame.argb()[frame.height() / 2 * frame.width() + frame.width() / 2];
    }

    // The sidebar

    @SuppressWarnings("unchecked")
    private ComboBox<Object> start() {
        return (ComboBox<Object>) find("#map-start", ComboBox.class);
    }

    private String startText() {
        return start().getConverter().toString(start().getValue());
    }

    @Test
    void theStartOfTheMapCanBeChosen() throws Exception {
        Fx.run(() -> {
            layout();
            assertEquals("Root 1: 1.00 + 0.00i  #52B6FF", startText());
            assertEquals("Root 1  #52B6FF", start().getButtonCell().getText(), "there is less space in the closed menu");
            assertEquals(4, start().getItems().size());
            assertFalse(find("#map-start-re", Node.class).getParent().isVisible());
            assertFalse(find("#map-start-hint", Node.class).isVisible());
            start().setValue(start().getItems().get(1));
            assertEquals(Start.ofRoot(2), nova.content().start());
            nova.setFactor(0.5, 0);
            assertTrue(text("#map-start-hint").startsWith("With this A, its critical point is -0."), text("#map-start-hint"));
            CriticalPoint before = nova.startPoint();
            start().setValue(start().getItems().getLast());
            assertEquals(Start.at(before.re(), before.im()), nova.content().start(), "the map stays the same at first");
            assertTrue(find("#map-start-re", Node.class).getParent().isVisible());
            field("map-start-re").requestFocus();
            field("map-start-re").setText("0.25");
            assertEquals(0.25, nova.content().start().other().re());
            assertEquals("Other value", startText());
            assertEquals("Other value", start().getButtonCell().getText());
            press(field("map-start-re"), KeyCode.Z, true, false);
            press(pane, KeyCode.Z, true, false);
            assertEquals(Start.ofRoot(2), nova.content().start());
            assertEquals("Root 2: -0.50 + 0.87i  " + ColorCodes.hex(nova.roots().colors().get(1)), startText());
            nova.setRootColor(2, 0x00A0FF);
            assertEquals("Root 2: -0.50 + 0.87i  #00A0FF", startText());
            assertEquals("Root 2  #00A0FF", start().getButtonCell().getText());
        });
        waitForFinalPicture();
    }

    @Test
    void saysWhenThereIsNoCriticalPoint() throws Exception {
        Fx.run(() -> {
            nova.moveRoot(2, 1, 0);
            assertTrue(text("#map-start-hint").contains("no critical point"));
            assertTrue(find("#map-start-hint", Node.class).isVisible());
            start().setValue(start().getItems().get(2));
            assertFalse(text("#map-start-hint").contains("no critical point"));
        });
    }

    @Test
    void theMenuFollowsTheRootsWithoutChangingAnything() throws Exception {
        Fx.run(() -> {
            nova.startAtRoot(3);
            nova.removeRoot(1);
            assertEquals("Root 2: -0.50 - 0.87i  " + ColorCodes.hex(nova.roots().colors().get(1)), startText());
            assertEquals("2", text("#root-3-number"), "the same number as in the list");
            assertEquals(Start.ofRoot(3), nova.content().start());
            nova.removeRoot(3);
            assertEquals("Root 1: -0.50 + 0.87i  " + ColorCodes.hex(nova.roots().colors().getFirst()), startText());
            nova.removeRoot(2);
            assertEquals("", startText());
            assertEquals("Add a root in the sidebar", text("#empty-hint"));
            nova.showOtherSide();
            assertEquals("Double-click to place a root", text("#empty-hint"));
            for (int i = 0; i < 5; i++) {
                model.undo();
            }
            assertEquals(NovaContent.START, model.content(), "the menu itself has added no steps");
        });
        waitForFinalPicture();
    }

    @Test
    void theInterestingValuesChangeC() throws Exception {
        Fx.run(() -> {
            layout();
            MenuButton known = find("#known-values", MenuButton.class);
            for (int i = 0; i < NovaControls.KNOWN.size(); i++) {
                known.getItems().get(i).fire();
                PointSection.Known value = NovaControls.KNOWN.get(i);
                assertEquals(new Point(value.re(), value.im()), nova.content().c());
            }
            PointSection.Known first = NovaControls.KNOWN.getFirst();
            assertEquals(NovaContent.START.c(), new Point(first.re(), first.im()), "the one of a new scene is there, too");
        });
    }

    @Test
    void theSectionsOfRootsAndTheFactorWork() throws Exception {
        Fx.run(() -> {
            layout();
            assertFalse(find("#section-nova-factor", TitledPane.class).isExpanded());
            unfold("nova-factor");
            field("factor-re").requestFocus();
            field("factor-re").setText("0.5");
            assertEquals(new Factor(0.5, 0), nova.factor());
            assertTrue(text("#attraction-hint").startsWith("With c = 0:\nSimple roots attract"));
            field("root-1-re").requestFocus();
            field("root-1-re").setText("2");
            assertEquals(new Root(2, 0), root(1));
            assertEquals(1, nova.selectedRoot());
            chooseColor("#root-1-color", "#123456");
            assertEquals(0x123456, nova.roots().entries().getFirst().rgb());
            assertTrue(text("#roots-hint").contains("no place on this map"));
            nova.showOtherSide();
            assertTrue(text("#roots-hint").startsWith("In the picture"));
            menuItem("Edit", "Delete root").fire();
            assertEquals(2, nova.roots().entries().size());
            menuItem("Edit", "Add root").fire();
            assertEquals(3, nova.roots().entries().size());
        });
        waitForFinalPicture();
    }

    // Together with the other fractals

    @Test
    void newtonAndNovaPassTheirRootsOn() throws Exception {
        Fx.run(() -> {
            layout();
            showPicture();
            drag(pane, x(1), y(1), x(1) + 30, y(1), x(1) + 60, y(1));
            nova.setRootColor(2, 0x123456);
            Root moved = root(1);
            chooseFractal(NewtonModule.INSTANCE);
            assertEquals(moved, newton.roots().positions().getFirst());
            assertEquals(Numbers.exact(moved.re()), text("#root-1-re"));
            assertEquals("Factor A", find("#section-factor", TitledPane.class).getText());
            assertNull(view.scene().lookup("#section-nova-roots"));
            newton.setFactor(0.9, 0);
            chooseFractal(NovaModule.INSTANCE);
            assertEquals(new Factor(0.9, 0), nova.factor());
            assertEquals(0x123456, nova.roots().find(2).orElseThrow().rgb());
            press(pane, KeyCode.Z, true, false);
            assertEquals(NewtonModule.INSTANCE, model.module());
            press(pane, KeyCode.Z, true, false);
            assertEquals(Factor.ONE, newton.factor());
            press(pane, KeyCode.Z, true, false);
            assertEquals(NovaModule.INSTANCE, model.module());
            assertEquals(Factor.ONE, nova.factor());
            assertEquals(moved, root(1));
        });
        waitForFinalPicture();
    }

    /** The mouse and the keys of a fractal that is not shown must not reach it, although both have roots with the same ids. */
    @Test
    void hiddenControlsDoNothing() throws Exception {
        Fx.run(() -> {
            showPicture();
            chooseFractal(NewtonModule.INSTANCE);
            chooseFractal(NovaModule.INSTANCE);
            showPicture();
            NewtonContent hidden = newton.content();
            drag(pane, x(2), y(2), x(2) + 40, y(2), x(2) + 60, y(2));
            assertEquals(2, nova.selectedRoot());
            press(pane, KeyCode.DELETE);
            assertEquals(hidden, newton.content());
            chooseFractal(NewtonModule.INSTANCE);
            assertEquals(2, newton.roots().entries().size());
            NovaContent hiddenNova = nova.content();
            doubleClick(100, 100);
            press(pane, KeyCode.DELETE);
            doubleClick(cx(), cy());
            assertEquals(hiddenNova, nova.content());
            assertEquals(NewtonModule.INSTANCE, model.module());
        });
    }

    @Test
    void theButtonsChangeTheSideAndTheHelpNamesIt() throws Exception {
        Fx.run(() -> {
            layout();
            assertEquals("Map of c", find("#side-nova-map", ToggleButton.class).getText());
            find("#side-nova", ToggleButton.class).fire();
            assertFalse(nova.isMapShown());
            assertFalse(find("#side-nova-map", ToggleButton.class).isSelected());
            menuItem("Help", "Mouse and keyboard").fire();
            assertTrue(dialogs.calls.getLast().contains("Open the picture of a point on the map"), dialogs.calls.toString());
            assertTrue(dialogs.calls.getLast().contains("Move a root"), dialogs.calls.toString());
        });
    }

    @Test
    void theSmallPictureRestsWhileItCannotBeSeen() throws Exception {
        waitForSmallPicture();
        OtherSidePicture hidden = Fx.call(this::small);
        Fx.run(() -> {
            find("#section-nova-c", TitledPane.class).setExpanded(false);
            layout();
            assertNull(hidden.requested());
            find("#section-nova-c", TitledPane.class).setExpanded(true);
            layout();
            assertNotNull(hidden.requested());
            chooseFractal(NewtonModule.INSTANCE);
            newton.moveRoot(1, 2, 0);
            layout();
            assertNull(hidden.requested());
            chooseFractal(NovaModule.INSTANCE);
            assertSame(hidden, small());
        });
        waitForSmallPicture();
        waitForFinalPicture();
    }

    @Test
    void bothSidesCanBeRendered() throws Exception {
        for (String name : List.of("map", "picture")) {
            Fx.run(() -> {
                model.setOutputSize(new ImageSize(60, 40));
                model.setFinalQuality(new Quality(300, 1));
                view.exports().start(new ExportModel.Request(new RenderFolders.Choice(renderFolder, name, "", null),
                        model.state().renderSettings(OptionalInt.empty()), model.state().coloringWithParts()));
            });
            Fx.waitFor("the image is finished", () -> !view.exports().isBusy());
            assertTrue(Files.exists(renderFolder.resolve(name + "/images/by-root.png")), name);
            Fx.run(nova::showOtherSide);
        }
        StoredRenders renders = new StoredRenders(new Background(Runnable::run, Runnable::run), FractalModules.OF_THE_APP);
        renders.search(renderFolder);
        StoredRenders.Entry picture = renders.entries().stream().filter(entry -> entry.name().equals("picture"))
                .findFirst().orElseThrow();
        assertTrue(renders.describe(picture).contains("3 roots, A = 1, c = -0.46 + 0.03i"), renders.describe(picture));
        Fx.run(() -> {
            assertTrue(nova.isMapShown());
            dialogs.answer = UnsavedChanges.DISCARD;
            assertTrue(view.document().openRender(picture.render().settings(), picture.coloring()));
            assertFalse(nova.isMapShown());
        });
        waitForFinalPicture();
    }
}

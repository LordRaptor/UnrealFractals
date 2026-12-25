package lu.unreal.fractals.app;

import javafx.event.Event;
import javafx.geometry.Point2D;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TitledPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.input.ScrollEvent;
import lu.unreal.fractals.engine.PreviewRequest;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.newton.NewtonFormula;
import lu.unreal.fractals.fractal.newton.NewtonMapFormula;
import lu.unreal.fractals.fractal.newton.Root;
import lu.unreal.fractals.scene.ImageSize;
import lu.unreal.fractals.scene.Quality;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.util.List;
import java.util.OptionalInt;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The map of a root in the window, and how it is linked with the Newton fractal. */
class NewtonWindowTest extends WindowTest {

    private OtherSidePicture small() {
        return ((NewtonControls) view.controls()).otherSide();
    }

    private void waitForSmallPicture() throws Exception {
        Fx.waitFor("the small picture is final", () -> {
            layout();
            return small().isFinal();
        });
    }

    private Root root(int id) {
        return newton.roots().find(id).orElseThrow().position();
    }

    private double x(int id) {
        return model.geometry().x(root(id).re());
    }

    private double y(int id) {
        return model.geometry().y(root(id).im());
    }

    private void showMap() {
        find("#side-newton-map", ToggleButton.class).fire();
        layout();
        assertTrue(newton.isMapShown());
    }

    private void assertMapOf(int id) {
        layout(); // handles come and go there
        assertEquals(id, newton.content().varied());
        for (RootEntry root : newton.roots().entries()) {
            Node handle = handles().getChildren().get(newton.content().number(root.id()) - 1);
            assertEquals(root.id() == id, has(handle, "selected"), "handle of root " + root.id());
            Node row = find("#root-" + root.id() + "-number", Node.class).getParent();
            assertEquals(root.id() == id, has(row, "selected"), "row of root " + root.id());
        }
    }

    @SuppressWarnings("unchecked")
    private void chooseFractal(FractalModule module) {
        ((ComboBox<FractalModule>) find("#fractal", ComboBox.class)).setValue(module);
        layout();
    }

    private TitledPane section(String id) {
        return find("#section-" + id, TitledPane.class);
    }

    // The Newton fractal

    /** Everything else there is tested by the older tests, which do not know the map. */
    @Test
    void theNewtonFractalOnlyGetsASwitchAndAFoldedSection() throws Exception {
        Fx.run(() -> {
            layout();
            assertTrue(find("#side-newton", ToggleButton.class).isSelected());
            assertEquals("Newton fractal", find("#side-newton", ToggleButton.class).getText());
            assertEquals("Map of a root", find("#side-newton-map", ToggleButton.class).getText());
            assertFalse(section("newton-picture").isVisible());
            assertFalse(section("newton-picture").isManaged());
            assertFalse(section("newton-map").isExpanded());
            assertEquals("Map of root 1", section("newton-map").getText());
            assertTrue(section("newton-map").getBoundsInParent().getMinY() > section("factor").getBoundsInParent().getMinY());
            assertNull(small().requested(), "nothing is calculated for it");
            assertNull(small().preview());
            assertFalse(find("#fractal-state", Node.class).isVisible());
            menuItem("Help", "Mouse and keyboard").fire();
            assertTrue(dialogs.calls.getLast().contains("Add a root"), dialogs.calls.toString());
            assertFalse(dialogs.calls.getLast().contains("Open the Newton fractal"), dialogs.calls.toString());
        });
    }

    @Test
    void theSmallMapFollowsTheSelectedRootAndMovesIt() throws Exception {
        Fx.run(() -> {
            unfold("newton-map");
            newton.selectRoot(2);
            assertEquals("Map of root 2", section("newton-map").getText());
            layout();
        });
        waitForSmallPicture();
        PreviewRequest map = Fx.call(() -> small().requested());
        Fx.run(() -> {
            assertEquals(newton.otherSide().definition(), small().preview().frameProperty().get().source().definition());
            find("#sections", ScrollPane.class).setVvalue(0.5);
            layout();
            CanvasGeometry geometry = new CanvasGeometry(newton.otherSide().viewport(), AspectRatio.MATCH_WINDOW,
                    small().getWidth(), small().getHeight(), 1);
            drag(small(), 30, 30, 50, 60, geometry.x(0.5), geometry.y(1.5));
            assertEquals(0.5, root(2).re(), 0.05);
            assertEquals(1.5, root(2).im(), 0.05);
            layout();
            assertEquals(map, small().requested(), "the map stays as it is");
        });
        waitForFinalPicture();
        Fx.run(() -> {
            NewtonFormula shown = (NewtonFormula) view.preview().frameProperty().get().source().definition().parameters();
            assertEquals(root(2), shown.roots().get(1));
            press(pane, KeyCode.Z, true, false);
            assertEquals(NewtonContent.START, model.content(), "one step");
            layout();
            PreviewRequest before = small().requested();
            newton.selectRoot(3);
            layout();
            assertNotEquals(before, small().requested(), "only the selection has changed");
            mouse(small(), MouseEvent.MOUSE_PRESSED, 40, 40, 1, false, true);
            mouse(small(), MouseEvent.MOUSE_RELEASED, 40, 40, 1, false, true);
            assertTrue(newton.isMapShown());
            layout();
            assertMapOf(3);
        });
    }

    @Test
    void theWheelOnlyZoomsTheSmallMapIfThePointerWasBroughtThere() throws Exception {
        Fx.run(() -> {
            unfold("newton-map");
            Viewport map = newton.otherSide().viewport();
            wheelOverSmall();
            assertEquals(map, newton.otherSide().viewport());
            find("#sections", ScrollPane.class).setVvalue(0);
            layout();
            mouse(small(), MouseEvent.MOUSE_ENTERED, 50, 50, 0, false, true);
            mouse(small(), MouseEvent.MOUSE_MOVED, 100, 50, 0, false, true);
            wheelOverSmall();
            assertTrue(newton.otherSide().viewport().height() < map.height());
            assertEquals(new Viewport(0, 0, 4), model.viewport());
        });
    }

    /** What is saved is the map of the root that it was when it was zoomed. */
    @Test
    void aZoomedSmallMapStaysThatOfItsRoot() throws Exception {
        Fx.run(() -> {
            unfold("newton-map");
            newton.selectRoot(3);
            layout();
            mouse(small(), MouseEvent.MOUSE_ENTERED, 50, 50, 0, false, true);
            mouse(small(), MouseEvent.MOUSE_MOVED, 100, 50, 0, false, true);
            wheelOverSmall();
            Viewport zoomed = newton.otherSide().viewport();
            assertNotEquals(new Viewport(-0.5, 0, 6), zoomed);
            chooseFractal(NovaModule.INSTANCE);
            chooseFractal(NewtonModule.INSTANCE);
            assertEquals("Map of root 3", section("newton-map").getText());
            dialogs.file = renderFolder.resolve("scene.json");
            assertTrue(view.document().save());
            view.document().newScene();
            assertEquals("Map of root 1", section("newton-map").getText());
            view.document().open();
            assertEquals("Map of root 3", section("newton-map").getText());
            assertEquals(zoomed, newton.otherSide().viewport());
        });
        waitForFinalPicture();
    }

    private void wheelOverSmall() {
        Point2D scene = small().localToScene(100, 50);
        Event.fireEvent(small(), new ScrollEvent(ScrollEvent.SCROLL, scene.getX(), scene.getY(), 0, 0, false, false, false,
                false, false, false, 0, 40, 0, 40, ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0,
                new PickResult(view.scene().getRoot(), scene.getX(), scene.getY())));
    }

    // The mouse on the map

    @Test
    void draggingTheRootOfTheMapOnlyChangesTheSmallPicture() throws Exception {
        Fx.run(() -> {
            layout();
            showMap();
            assertMapOf(1);
        });
        waitForFinalPicture();
        waitForSmallPicture();
        PreviewRequest map = model.previewRequestProperty().get();
        Fx.run(() -> {
            NewtonContent before = newton.content();
            double x = x(1);
            double y = y(1);
            drag(pane, x + 6, y, x + 60, y + 10, x + 106, y - 50);
            assertEquals(x + 100, x(1), 0.6, "it is held where it was grabbed");
            assertEquals(y - 50, y(1), 0.6);
            assertEquals(map, model.previewRequestProperty().get());
            assertEquals(newton.content().status(), text("#fractal-state"));
            press(pane, KeyCode.Z, true, false);
            assertEquals(before, newton.content(), "one step");
            press(pane, KeyCode.Y, true, false);
        });
        waitForSmallPicture();
        Fx.run(() -> {
            NewtonFormula shown = (NewtonFormula) small().preview().frameProperty().get().source().definition().parameters();
            assertEquals(newton.roots().positions(), shown.roots());
        });
    }

    @Test
    void anotherRootCanBeDraggedWithoutChoosingIt() throws Exception {
        Fx.run(() -> {
            layout();
            showMap();
            NewtonContent before = newton.content();
            double x = x(2);
            double y = y(2);
            mouse(pane, MouseEvent.MOUSE_PRESSED, x, y, 1, false, true);
            assertMapOf(1);
            assertEquals(Cursor.CLOSED_HAND, pane.getCursor());
            mouse(pane, MouseEvent.MOUSE_DRAGGED, x + 1, y, 1, false, true);
            assertEquals(before, newton.content(), "not quite steady");
            mouse(pane, MouseEvent.MOUSE_DRAGGED, x + 50, y, 1, false, false);
            mouse(pane, MouseEvent.MOUSE_RELEASED, x + 50, y, 1, false, false);
            assertEquals(x + 50, x(2), 0.6);
            assertMapOf(1);
            model.undo();
            assertEquals(before, newton.content(), "one step");

            click(x, y, 1);
            assertMapOf(2);
            assertEquals(before.roots(), newton.roots());
            click(120, 90, 1);
            assertMapOf(2);
            press(pane, KeyCode.Z, true, false);
            assertMapOf(1);
        });
        waitForFinalPicture();
    }

    @Test
    void aDoubleClickOpensTheNewtonFractalOfThatPlace() throws Exception {
        Fx.run(() -> {
            layout();
            newton.selectRoot(2);
            showMap();
            NewtonContent map = newton.content();
            Viewport view = model.viewport();
            doubleClick(model.geometry().x(-1.5), model.geometry().y(-1.25));
            assertFalse(newton.isMapShown());
            assertEquals(-1.5, root(2).re(), 0.01);
            assertEquals(-1.25, root(2).im(), 0.01);
            assertEquals(3, newton.roots().entries().size(), "no root was added");
            assertEquals(2, newton.selectedRoot());
            press(pane, KeyCode.Z, true, false);
            assertEquals(map, newton.content(), "one step");
            assertEquals(view, model.viewport());

            doubleClick(x(2) + 5, y(2));
            assertFalse(newton.isMapShown());
            assertEquals(map.roots(), newton.roots(), "the handle keeps its place");
            model.undo();
            doubleClick(x(3), y(3));
            assertFalse(newton.isMapShown());
            assertEquals(map.roots(), newton.roots(), "never two at the same place by accident");
            assertEquals(3, newton.selectedRoot());
        });
        waitForFinalPicture();
    }

    /** With the next click, everything is as ever there. */
    @Test
    void aDoubleClickAddsARootOnlyInTheNewtonFractal() throws Exception {
        Fx.run(() -> {
            layout();
            showMap();
            doubleClick(120, 90);
            assertEquals(3, newton.roots().entries().size());
            click(60, 60, 1);
            assertEquals(RootList.NONE, newton.selectedRoot(), "a click on empty space");
            doubleClick(200, 200);
            assertEquals(4, newton.roots().entries().size());
            assertEquals(4, newton.selectedRoot());
        });
    }

    @Test
    void anInterruptedDragLeavesTheRootThere() throws Exception {
        Fx.run(() -> {
            layout();
            showMap();
            for (int id : List.of(1, 2)) {
                double x = x(id);
                double y = y(id);
                mouse(pane, MouseEvent.MOUSE_PRESSED, x, y, 1, false, true);
                mouse(pane, MouseEvent.MOUSE_DRAGGED, x + 40, y, 1, false, false);
                NewtonContent then = newton.content();
                model.endGesture();
                mouse(pane, MouseEvent.MOUSE_DRAGGED, x + 90, y + 50, 1, false, false);
                mouse(pane, MouseEvent.MOUSE_RELEASED, x + 90, y + 50, 1, false, false);
                assertEquals(then, newton.content());
                assertMapOf(1);
            }
            assertEquals(new Viewport(-0.5, 0, 6), model.viewport());
        });
    }

    @Test
    void nothingLooksHoveredThatIsNotUnderThePointer() throws Exception {
        Fx.run(() -> {
            layout();
            showMap();
            mouse(pane, MouseEvent.MOUSE_MOVED, x(2), y(2), 0, false, true);
            assertEquals(Cursor.OPEN_HAND, pane.getCursor());
            newton.showOtherSide();
            assertNull(pane.getCursor(), "the view is another one");
            newton.showOtherSide();
            assertNotNull(pane.getCursor());
            newton.removeRoot(2);
            assertNull(pane.getCursor());
        });
    }

    @Test
    void aDoubleClickOnTheSmallPictureOpensItOnlyOnce() throws Exception {
        Fx.run(() -> {
            layout();
            showMap();
            for (int clicks = 1; clicks <= 2; clicks++) {
                mouse(small(), MouseEvent.MOUSE_PRESSED, 40, 40, clicks, false, true);
                mouse(small(), MouseEvent.MOUSE_RELEASED, 40, 40, clicks, false, true);
                layout();
                assertFalse(newton.isMapShown());
                find("#section-newton-map", TitledPane.class).setExpanded(true); // now this is under the pointer
                layout();
            }
        });
    }

    // The sidebar

    @Test
    void theListChoosesTheRootOfTheMap() throws Exception {
        Fx.run(() -> {
            layout();
            showMap();
            Node number = find("#root-3-number", Node.class);
            mouse(number, MouseEvent.MOUSE_PRESSED, 2, 2, 1, false, true);
            assertMapOf(3);
            mouse(find("#root-2-number", Node.class).getParent(), MouseEvent.MOUSE_PRESSED, 1, 1, 1, false, true);
            assertMapOf(2);
            assertTrue(text("#fractal-state").startsWith("Root 2 = -0.5 + 0.866025"), text("#fractal-state"));
        });
        waitForFinalPicture();
    }

    /** So a root can be typed while watching what that does to the map of another one. */
    @Test
    void theFieldsInTheListDoNotChooseTheRootOfTheMap() throws Exception {
        Fx.run(() -> {
            layout();
            showMap();
            NewtonContent before = newton.content();
            for (String field : List.of("root-2-re", "root-2-im", "root-3-re")) {
                mouse(field(field), MouseEvent.MOUSE_PRESSED, 5, 5, 1, false, true);
                field(field).requestFocus();
                assertMapOf(1);
            }
            assertEquals(before, newton.content());
            field("root-2-im").requestFocus();
            field("root-2-im").setText("2.95");
            assertEquals(2.95, root(2).im());
            assertMapOf(1);
            press(field("root-2-im"), KeyCode.ENTER);
            model.undo();
            pane.requestFocus();
            field("root-3-re").requestFocus();
            assertTrue(model.canRedoProperty().get(), "the focus alone, for example of the window, changes nothing");
            newton.showOtherSide();
            field("root-2-re").requestFocus();
            assertEquals(2, newton.selectedRoot(), "as ever in the Newton fractal");
        });
        waitForFinalPicture();
    }

    @SuppressWarnings("unchecked")
    private ComboBox<Object> mapOf() {
        return (ComboBox<Object>) find("#map-of", ComboBox.class);
    }

    @Test
    void aMenuSaysAndChoosesWhichRootItIs() throws Exception {
        Fx.run(() -> {
            layout();
            newton.selectRoot(2);
            showMap();
            String color = ColorCodes.hex(newton.roots().colors().get(1));
            assertEquals("Root 2  " + color, mapOf().getButtonCell().getText());
            assertEquals("Root 2: -0.50 + 0.87i  " + color, mapOf().getConverter().toString(mapOf().getValue()));
            assertEquals(3, mapOf().getItems().size());
            assertTrue(mapOf().isFocusTraversable());
            mapOf().setValue(mapOf().getItems().get(2));
            assertMapOf(3);
            NewtonContent chosen = newton.content();
            newton.removeRoot(1);
            assertEquals("Root 2  " + ColorCodes.hex(newton.roots().colors().get(1)), mapOf().getButtonCell().getText());
            assertMapOf(3);
            press(pane, KeyCode.Z, true, false);
            assertEquals(chosen, newton.content(), "the menu itself has added no steps");
            press(pane, KeyCode.Z, true, false);
            assertMapOf(2);
            for (int id = 1; id <= 3; id++) {
                newton.removeRoot(id);
            }
            assertNull(mapOf().getValue());
        });
        waitForFinalPicture();
    }

    // The status bar

    private String resultAt(double re, double im) {
        mouse(pane, MouseEvent.MOUSE_MOVED, model.geometry().x(re), model.geometry().y(im), 0, false, true);
        return text("#pointer-result");
    }

    private String nameOf(int id) {
        return "root " + newton.content().number(id) + "  " + ColorCodes.hex(newton.roots().find(id).orElseThrow().rgb());
    }

    @Test
    void theStatusBarSaysWhereThePointUnderThePointerEnds() throws Exception {
        Fx.run(() -> {
            mouse(pane, MouseEvent.MOUSE_EXITED, 5, 5, 0, false, true); // the real one can happen to be over the window
            assertEquals("", text("#pointer-result"));
            assertEquals("ends at " + nameOf(1), resultAt(1.2, 0.1));
            assertEquals("ends at " + nameOf(2), resultAt(-0.6, 0.9));
            newton.setRootColor(2, 0x123456);
            assertEquals("ends at root 2  #123456", text("#pointer-result"));
            newton.removeRoot(1);
            assertEquals("ends at root 1  #123456", text("#pointer-result"), "the picture still has the old numbers");
            assertEquals("", resultAt(1.2, 0.1), "that root is gone");
            model.undo();
            mouse(pane, MouseEvent.MOUSE_EXITED, 5, 5, 0, false, true);
            assertEquals("", text("#pointer-result"));
            newton.moveRoot(1, -1, 0);
            newton.moveRoot(2, 1, 0);
            newton.moveRoot(3, 0, 2.95);
            newton.selectRoot(3);
            showMap();
            assertEquals("", resultAt(0, 0), "there is only the picture of the other side");
            model.setPreviewQuality(new Quality(300, 2));
        });
        waitForFinalPicture();
        Fx.run(() -> {
            assertEquals("never settles", resultAt(0, 2.95));
            assertEquals("ends at " + nameOf(3), resultAt(0, 0.1));
            assertEquals("ends at " + nameOf(1), resultAt(-1.5, 0.1));
            newton.removeRoot(1);
        });
        waitForFinalPicture();
        Fx.run(() -> assertEquals("not defined", resultAt(0, 0.1)));
    }

    /** Beside each other, everything has its place, whatever is under the pointer. */
    @Test
    void nothingInTheStatusBarJumpsOrIsCutOff() throws Exception {
        for (FractalModule module : FractalModules.OF_THE_APP.all()) {
            for (int side = 0; side < 2; side++) {
                boolean turn = side == 1;
                Fx.run(() -> {
                    chooseFractal(module);
                    if (turn) {
                        model.showOtherSide(model.content());
                    }
                    if (model.content() instanceof RootsContent) {
                        for (int i = 0; i < 9; i++) {
                            menuItem("Edit", "Add root").fire();
                        }
                    }
                });
                waitForFinalPicture();
                Fx.run(() -> {
                    mouse(pane, MouseEvent.MOUSE_EXITED, 5, 5, 0, false, true);
                    layout();
                    List<Double> places = places();
                    for (int i = 0; i < 40; i++) {
                        mouse(pane, MouseEvent.MOUSE_MOVED, 20 + i * 23, 10 + i * 19, 0, false, true);
                        layout();
                        assertEquals(places, places(), module.displayName() + ": " + text("#pointer-result"));
                    }
                    model.refuse(ExplorerModel.Limit.PRECISION);
                    layout();
                    assertEquals(places.subList(0, 4), places().subList(0, 4));
                    for (Node label : find(".status-bar", Node.class).lookupAll(".label")) {
                        if (label.isVisible()) {
                            assertTrue(((Label) label).getWidth() >= label.prefWidth(-1) - 0.5, label.getId());
                            assertTrue(label.getBoundsInParent().getMaxX() <= view.scene().getWidth(), label.getId());
                        }
                    }
                });
            }
        }
    }

    private List<Double> places() {
        return Stream.of("cursor-position", "pointer-result", "fractal-state", "zoom-factor", "render-state")
                .map(id -> find("#" + id, Node.class).getLayoutX()).toList();
    }

    /** Otherwise the map would change at once, although only a color or another root was meant. */
    @Test
    void theButtonsInTheListDoNot() throws Exception {
        Fx.run(() -> {
            layout();
            newton.addRoot(new Root(1, 2));
            newton.selectRoot(1);
            showMap();
            for (String button : List.of("#root-2-color", "#root-3-delete")) {
                mouse(find(button, Node.class), MouseEvent.MOUSE_PRESSED, 2, 2, 1, false, true);
                find(button, Node.class).requestFocus();
                assertMapOf(1);
                pane.requestFocus();
            }
            chooseColor("#root-2-color", "#123456");
            assertEquals(0x123456, newton.roots().entries().get(1).rgb());
            assertMapOf(1);
            find("#root-3-delete", Button.class).requestFocus();
            find("#root-3-delete", Button.class).fire();
            layout();
            assertEquals(3, newton.roots().entries().size());
            assertMapOf(1);
        });
        Fx.run(() -> {
            layout();
            assertMapOf(1); // the focus went on to another control in the meantime
            find("#add-root", Button.class).fire();
            layout();
            assertMapOf(1);
            find("#root-1-delete", Button.class).requestFocus();
            find("#root-1-delete", Button.class).fire();
            layout();
        });
        Fx.run(() -> {
            layout();
            assertMapOf(2);
        });
    }

    @Test
    void saysWhatToDoWithFewerThanThreeRoots() throws Exception {
        Fx.run(() -> {
            layout();
            unfold("newton-map");
            showMap();
            assertFalse(find("#empty-hint", Node.class).isVisible());
            assertTrue(text("#roots-hint").startsWith("Every point of the picture is a position of the selected root."));
            press(pane, KeyCode.DELETE);
            assertEquals(2, newton.roots().entries().size());
            assertTrue(find("#empty-hint", Node.class).isVisible());
            assertEquals("The map of a root needs at least 3 roots. Double-click to add one", text("#empty-hint"));
            assertEquals("The map of a root needs at least 3 roots.", text("#roots-hint"));
            newton.showOtherSide();
            assertFalse(find("#empty-hint", Node.class).isVisible());
            assertEquals("The map of a root needs at least 3 roots.", text("#newton-map-hint"));
            newton.showOtherSide();
            newton.removeRoot(2);
            newton.removeRoot(3);
            layout();
            drag(small(), 20, 20, 60, 60);
            assertTrue(newton.roots().isEmpty());
            assertTrue(newton.isMapShown());
            for (int i = 0; i < 3; i++) {
                doubleClick(100 + 200 * i, 100);
                assertTrue(newton.isMapShown());
                assertEquals(i + 1, newton.roots().entries().size());
                assertEquals(100 + 200 * i, model.geometry().x(newton.roots().positions().getLast().re()), 0.6);
                layout();
                assertMapOf(4);
            }
            assertFalse(find("#empty-hint", Node.class).isVisible());
        });
        waitForFinalPicture();
        waitForSmallPicture();
    }

    @Test
    void onlyTheSmallPictureThatCanBeSeenIsCalculated() throws Exception {
        OtherSidePicture ofPicture = Fx.call(() -> {
            layout();
            return small();
        });
        Fx.run(this::showMap);
        waitForSmallPicture();
        OtherSidePicture ofMap = Fx.call(this::small);
        Fx.run(() -> {
            assertTrue(section("newton-picture").isVisible());
            assertEquals("Newton fractal of this position", section("newton-picture").getText());
            assertFalse(section("newton-map").isVisible());
            assertNotNull(ofMap.requested());
            assertNull(ofPicture.requested());
            section("newton-picture").setExpanded(false);
            layout();
            assertNull(ofMap.requested());
            section("newton-picture").setExpanded(true);
            newton.showOtherSide();
            unfold("newton-map");
            assertNull(ofMap.requested());
            assertNotNull(ofPicture.requested());
            chooseFractal(NovaModule.INSTANCE);
            assertNull(ofPicture.requested());
            chooseFractal(NewtonModule.INSTANCE);
            assertNotNull(ofPicture.requested());
        });
        waitForSmallPicture();
        waitForFinalPicture();
    }

    @Test
    void theHelpOfTheMapNamesTheLink() throws Exception {
        Fx.run(() -> {
            layout();
            showMap();
            menuItem("Help", "Mouse and keyboard").fire();
            assertTrue(dialogs.calls.getLast().contains("Open the Newton fractal of a point"), dialogs.calls.toString());
            assertFalse(dialogs.calls.getLast().contains("Add a root"), dialogs.calls.toString());
        });
    }

    // Both sides

    /** The Newton fractal at the average of the roots has the color of the map at the root. */
    @Test
    void bothSidesAgree() throws Exception {
        for (double[] place : new double[][]{{2.05, 0}, {0.3, 0.2}, {-1, 1.4}}) {
            Fx.run(() -> {
                layout();
                if (!newton.isMapShown()) {
                    showMap();
                }
                model.setPreviewQuality(new Quality(300, 1));
                newton.moveTo(place[0], place[1]);
                model.setViewport(new Viewport(place[0], place[1], 1e-6));
            });
            waitForFinalPicture();
            waitForSmallPicture();
            int onTheMap = Fx.call(() -> middle(view.preview().frameProperty().get()));
            Fx.run(() -> {
                Viewport whole = newton.pictureViewport();
                newton.showOtherSide();
                model.setPreviewQuality(new Quality(300, 1));
                model.setViewport(new Viewport(whole.centerRe(), whole.centerIm(), 1e-6));
            });
            waitForFinalPicture();
            assertEquals(onTheMap, Fx.call(() -> middle(view.preview().frameProperty().get())), place[0] + ", " + place[1]);
        }
    }

    private static int middle(PaintedFrame frame) {
        return frame.argb()[frame.height() / 2 * frame.width() + frame.width() / 2];
    }

    @Test
    void theMapCanBeRendered() throws Exception {
        Fx.run(() -> {
            layout();
            newton.selectRoot(2);
            showMap();
            model.setOutputSize(new ImageSize(60, 40));
            model.setFinalQuality(new Quality(300, 1));
            view.exports().start(new ExportModel.Request(new RenderFolders.Choice(renderFolder, "map", "", null),
                    model.state().renderSettings(OptionalInt.empty()), model.state().coloringWithParts()));
        });
        Fx.waitFor("the image is finished", () -> !view.exports().isBusy());
        assertTrue(Files.exists(renderFolder.resolve("map/images/by-root.png")));
        StoredRenders renders = new StoredRenders(new Background(Runnable::run, Runnable::run), FractalModules.OF_THE_APP);
        renders.search(renderFolder);
        StoredRenders.Entry entry = renders.entries().getFirst();
        assertTrue(renders.describe(entry).contains("Map of root 2, 3 roots, A = 1"), renders.describe(entry));
        assertEquals(NewtonMapFormula.class, entry.render().settings().definition().parameters().getClass());
    }

    @Test
    void novaAndTheMapPassTheirRootsOn() throws Exception {
        Fx.run(() -> {
            layout();
            newton.selectRoot(2);
            showMap();
            drag(pane, x(2), y(2), x(2) + 30, y(2), x(2) + 60, y(2));
            Root moved = root(2);
            chooseFractal(NovaModule.INSTANCE);
            assertEquals(Numbers.exact(moved.re()), text("#root-2-re"));
            chooseFractal(NewtonModule.INSTANCE);
            assertMapOf(2);
            press(pane, KeyCode.Z, true, false);
            press(pane, KeyCode.Z, true, false);
            assertEquals(NewtonModule.INSTANCE, model.module());
            layout();
            assertMapOf(2);
            press(pane, KeyCode.Z, true, false);
            assertEquals(NewtonContent.START.roots(), newton.roots());
        });
        waitForFinalPicture();
    }
}

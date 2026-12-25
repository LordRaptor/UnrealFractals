package lu.unreal.fractals.app;

import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Labeled;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TitledPane;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseEvent;
import javafx.scene.text.Text;
import javafx.stage.WindowEvent;
import lu.unreal.fractals.app.RootPattern.Kind;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.newton.Root;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The panel "Arrange roots" in the window. {@link RootArrangingTest} covers the rules behind it. */
class RootArrangePanelTest extends WindowTest {

    private final NovaModel nova = new NovaModel(model);

    private void openPanel() {
        find("#arrange-roots", Button.class).fire();
        layout();
        assertOpen(true);
    }

    private void assertOpen(boolean open) {
        assertEquals(open, model.trialProperty().get());
        assertEquals(open, find("#arrange-panel", Node.class).isVisible());
        assertEquals(!open, find("#arrange-roots", Node.class).isVisible());
    }

    @SuppressWarnings("unchecked")
    private void choose(Kind kind) {
        ((ComboBox<Kind>) find("#arrange-pattern", ComboBox.class)).setValue(kind);
        layout();
    }

    @SuppressWarnings("unchecked")
    private void choose(FractalModule module) {
        ((ComboBox<FractalModule>) find("#fractal", ComboBox.class)).setValue(module);
        layout();
    }

    private void fire(String button) {
        find("#" + button, Button.class).fire();
        layout();
    }

    private void set(String field, String text) {
        field(field).requestFocus();
        field(field).setText(text);
    }

    private boolean isChosen(String button) {
        return ((Toggle) find("#" + button, Node.class)).isSelected();
    }

    private int count() {
        return newton.roots().entries().size();
    }

    @Test
    void theResultIsLiveInTheListAndTheHandles() throws Exception {
        Fx.run(() -> {
            assertOpen(false);
            openPanel();
            assertEquals("all 3", text("#arrange-all"));
            assertTrue(isChosen("arrange-all"));
            assertTrue(field("arrange-count").isDisabled());
            set("arrange-radius", "1.5");
            set("arrange-first-angle", "90");
            layout();
            assertEquals("0", text("#root-1-re"));
            assertEquals("1.5", text("#root-1-im"));
            Node handle = handles().getChildren().getFirst();
            assertEquals(model.geometry().x(0), handle.getLayoutX(), 1e-6);
            assertEquals(model.geometry().y(1.5), handle.getLayoutY(), 1e-6);
            fire("arrange-apply");
            assertOpen(false);
            assertSame(pane, view.scene().getFocusOwner());
            press(pane, KeyCode.Z, true, false);
            assertEquals(new Root(1, 0), newton.roots().positions().getFirst());
            assertFalse(model.canUndoProperty().get());
        });
        waitForFinalPicture();
    }

    @Test
    void addsNewRootsAsManyAsTyped() throws Exception {
        Fx.run(() -> {
            openPanel();
            find("#arrange-new", RadioButton.class).fire();
            assertEquals(9, count());
            set("arrange-count", "2");
            assertEquals(5, count());
            assertEquals("all 3", text("#arrange-all"), "which would be moved");
            set("arrange-count", "62");
            assertTrue(has(field("arrange-count"), "invalid"));
            assertEquals("There can be at most 64 roots", text("#message"));
            assertEquals(5, count());
            for (String refused : List.of("0", "-1", "1.5", "x", "")) {
                set("arrange-count", refused);
                assertTrue(has(field("arrange-count"), "invalid"), refused);
            }
            fire("arrange-apply");
            assertEquals(5, count(), "the last valid result");
            assertEquals("", text("#message"));
        });
    }

    @Test
    void everyPatternHasItsOwnFields() throws Exception {
        Fx.run(() -> {
            openPanel();
            for (Kind kind : Kind.values()) {
                choose(kind);
                for (RootPattern.Field field : RootPattern.Field.values()) {
                    String id = "#arrange-" + field.name().toLowerCase(Locale.ROOT).replace('_', '-');
                    boolean expected = kind.fields().contains(field) || field.name().startsWith("CENTER");
                    assertEquals(expected, view.scene().getRoot().lookup(id) != null, kind + " " + id);
                }
                assertEquals(RootArrangement.START.withPattern(RootPattern.of(kind)).places(newton.roots()),
                        newton.roots().positions());
            }
        });
    }

    @Test
    void aRefusedValueIsMarkedAndExplained() throws Exception {
        Fx.run(() -> {
            openPanel();
            set("arrange-radius", "2");
            set("arrange-radius", "2e9");
            assertTrue(has(field("arrange-radius"), "invalid"));
            assertEquals("That is outside the range that can be used", text("#message"));
            assertEquals(new Root(2, 0), newton.roots().positions().getFirst());
            field("arrange-center-re").requestFocus();
            assertEquals("2", field("arrange-radius").getText());
            assertEquals("", text("#message"));
        });
    }

    /** Next to the edge of the range there is space for a small circle, but not for a line. */
    @Test
    void aRefusedPatternIsNotChosen() throws Exception {
        Fx.run(() -> {
            openPanel();
            set("arrange-radius", "0.5");
            set("arrange-center-re", "999999999.5");
            choose(Kind.LINE);
            assertEquals(Kind.CIRCLE, find("#arrange-pattern", ComboBox.class).getValue());
            assertNull(view.scene().getRoot().lookup("#arrange-length"));
            assertEquals("That is outside the range that can be used", text("#message"));
            assertTrue(model.trialProperty().get());
        });
    }

    @Test
    void escapeCancelsWhereverTheFocusIs() throws Exception {
        Fx.run(() -> {
            SceneState before = model.state();
            for (String focused : List.of("#arrange-radius", "#arrange-pattern", "#arrange-all", "#arrange-apply", ".preview",
                    "#root-1-re")) {
                openPanel();
                Node node = find(focused, Node.class);
                node.requestFocus();
                press(node, KeyCode.ESCAPE);
                layout();
                assertOpen(false);
                assertEquals(before, model.state(), focused);
                assertFalse(model.canUndoProperty().get());
                if (focused.startsWith("#arrange")) {
                    assertSame(pane, view.scene().getFocusOwner(), focused);
                }
            }
        });
    }

    @Test
    void escapeFirstEndsWhateverElseIsGoingOn() throws Exception {
        Fx.run(() -> {
            unfold("viewport");
            openPanel();
            set("height", "x");
            press(field("height"), KeyCode.ESCAPE);
            assertEquals("4", field("height").getText());
            assertOpen(true);
            press(field("height"), KeyCode.ESCAPE);
            assertOpen(false);

            openPanel();
            pane.requestFocus();
            mouse(pane, MouseEvent.MOUSE_PRESSED, 100, 100, 1, false, true);
            mouse(pane, MouseEvent.MOUSE_DRAGGED, 200, 200, 1, false, false);
            press(pane, KeyCode.ESCAPE);
            assertFalse(pane.lookup(".zoom-target").isVisible());
            assertOpen(true);
            press(pane, KeyCode.ESCAPE);
            assertOpen(false);
        });
    }

    @Test
    void escapeOnlyClosesAMenuWhileItIsOpen() throws Exception {
        Fx.run(() -> {
            Menu file = find(".menu-bar", MenuBar.class).getMenus().getFirst();
            ContextMenu ofField = new ContextMenu(new MenuItem("Copy"));
            openPanel();
            NumberField radius = field("arrange-radius");
            for (int i = 0; i < 2; i++) {
                file.show();
                assertTrue(file.isShowing());
                press(pane, KeyCode.ESCAPE);
                assertFalse(file.isShowing());
                assertOpen(true);
                ofField.show(radius, 300, 300);
                hold(radius, KeyCode.ESCAPE, false, false);
                assertFalse(ofField.isShowing());
                hold(radius, KeyCode.ESCAPE, false, false);
                assertOpen(true); // the key was not released yet
                press(radius, KeyCode.A); // releases something else
                hold(radius, KeyCode.ESCAPE, false, false);
                assertOpen(true);
                release(radius, KeyCode.ESCAPE);
            }
            // Closed in another way, a menu has nothing to do with the next Escape.
            file.show();
            file.hide();
            press(pane, KeyCode.ESCAPE);
            assertOpen(false);
        });
    }

    /** It is only text, and appears by itself. */
    @Test
    void escapeCancelsWhileATooltipIsShown() throws Exception {
        Fx.run(() -> {
            openPanel();
            Button cancel = find("#arrange-cancel", Button.class);
            cancel.getTooltip().show(cancel, 300, 300);
            assertTrue(cancel.getTooltip().isShowing());
            press(pane, KeyCode.ESCAPE);
            assertOpen(false);
            cancel.getTooltip().hide();
        });
    }

    /** Otherwise the next undo would cancel something that cannot be seen. */
    @Test
    void foldingTheSectionAppliesTheTrial() throws Exception {
        Fx.run(() -> {
            openPanel();
            set("arrange-radius", "1.5");
            find("#section-roots", TitledPane.class).setExpanded(false);
            layout();
            assertOpen(false);
            scroll(300, 100, 0, 40);
            press(pane, KeyCode.Z, true, false);
            assertEquals(Viewport.DEFAULT, model.viewport());
            assertEquals(new Root(1.5, 0), newton.roots().positions().getFirst());
            press(pane, KeyCode.Z, true, false);
            assertEquals(new Root(1, 0), newton.roots().positions().getFirst());
            assertFalse(model.canUndoProperty().get());
        });
    }

    /** As with any menu that is open. */
    @Test
    void escapeOnlyClosesTheListOfPatternsWhileItIsOpen() throws Exception {
        Fx.run(() -> {
            openPanel();
            ComboBox<?> patterns = find("#arrange-pattern", ComboBox.class);
            patterns.requestFocus();
            patterns.show();
            press(patterns, KeyCode.ESCAPE);
            assertFalse(patterns.isShowing());
            assertOpen(true);
        });
    }

    @Test
    void undoCancelsAfterWhatWasTyped() throws Exception {
        Fx.run(() -> {
            SceneState before = model.state();
            openPanel();
            NumberField radius = field("arrange-radius");
            radius.requestFocus();
            radius.selectAll();
            type(radius, "3");
            press(radius, KeyCode.Z, true, false);
            assertOpen(true);
            assertFalse(radius.getText().equals("3"));
            press(radius, KeyCode.ENTER);
            press(view.scene().getFocusOwner(), KeyCode.Z, true, false);
            assertOpen(false);
            assertEquals(before, model.state());
        });
    }

    @Test
    void lookingAroundGoesOnAndSurvivesCancel() throws Exception {
        Fx.run(() -> {
            openPanel();
            scroll(300, 100, 0, 40);
            drag(pane, 100, 100, 200, 200);
            Viewport seen = model.viewport();
            assertFalse(seen.equals(Viewport.DEFAULT));
            assertOpen(true);
            fire("arrange-cancel");
            assertEquals(seen, model.viewport());
            assertEquals(new Root(-0.5, Math.sqrt(0.75)), newton.roots().positions().get(1));
        });
    }

    @Test
    void draggingAnArrangedRootAppliesTheRest() throws Exception {
        Fx.run(() -> {
            openPanel();
            set("arrange-radius", "1.5");
            List<Root> arranged = newton.roots().positions();
            double x = model.geometry().x(1.5);
            double y = model.geometry().y(0);
            drag(pane, x, y, x - 60, y - 60);
            layout();
            assertOpen(false);
            assertEquals(arranged.subList(1, 3), newton.roots().positions().subList(1, 3));
            assertFalse(arranged.getFirst().equals(newton.roots().positions().getFirst()));
            model.undo();
            assertEquals(arranged, newton.roots().positions());
            model.undo();
            assertFalse(model.canUndoProperty().get());
        });
    }

    /** What the row does with the root must not depend on the panel closing in the middle of it. */
    @Test
    void typingAPositionAppliesTheTrialAndGoesOn() throws Exception {
        Fx.run(() -> {
            openPanel();
            NumberField re = field("root-1-re");
            re.requestFocus();
            assertOpen(true);
            re.selectAll();
            type(re, "2.5");
            assertOpen(false);
            assertSame(re, view.scene().getFocusOwner());
            assertEquals("2.5", re.getText());
            assertEquals(new Root(2.5, 0), newton.roots().positions().getFirst());
        });
    }

    @Test
    void exportingAndClosingUseWhatIsSeen() throws Exception {
        Fx.run(() -> {
            openPanel();
            set("arrange-radius", "1.5");
            fire("export-image");
            assertOpen(false);
            assertEquals(new Root(1.5, 0), newton.roots().positions().getFirst());
            model.undo();
            openPanel();
            stage.fireEvent(new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST));
            assertOpen(false);
            assertEquals(List.of("unsaved your Newton scene"), dialogs.calls);
            assertEquals(new Root(1.5, 0), newton.roots().positions().getFirst());
        });
    }

    @Test
    void remembersWhatWasLastUsed() throws Exception {
        Fx.run(() -> {
            openPanel();
            find("#arrange-new", RadioButton.class).fire();
            choose(Kind.GRID);
            set("arrange-count", "4");
            set("arrange-columns", "2");
            fire("arrange-apply");
            model.load(model.state());
            openPanel();
            assertEquals(Kind.GRID, find("#arrange-pattern", ComboBox.class).getValue());
            assertEquals("2", text("#arrange-columns"));
            assertEquals("4", text("#arrange-count"));
            assertTrue(isChosen("arrange-all"), "new ones would be exactly on the last ones");
            assertEquals(7, count());
            assertEquals(1, newton.roots().highestMultiplicity());
        });
    }

    /** A pattern can grow with the number of roots. */
    @Test
    void whatDoesNotFitAnyMoreStartsAgain() throws Exception {
        Fx.run(() -> {
            openPanel();
            choose(Kind.GRID);
            set("arrange-columns", "1");
            set("arrange-distance", "9e8");
            fire("arrange-apply");
            newton.addRandomRoots(5, new Random(1));
            openPanel();
            assertEquals("0.5", text("#arrange-distance"));
            assertEquals(Kind.GRID, find("#arrange-pattern", ComboBox.class).getValue());
        });
    }

    @Test
    void withoutRootsOnlyNewOnesArePossibleAndWithoutSpaceOnlyTheOthers() throws Exception {
        Fx.run(() -> {
            List.of(1, 2, 3).forEach(newton::removeRoot);
            openPanel();
            assertTrue(find("#arrange-all", Node.class).isDisabled());
            assertTrue(isChosen("arrange-new"));
            assertEquals(6, count());
            set("arrange-count", "64");
            assertEquals(64, count());
            fire("arrange-apply");
            openPanel();
            assertTrue(find("#arrange-new", Node.class).isDisabled());
            assertTrue(isChosen("arrange-all"));
            assertEquals("all 64", text("#arrange-all"));
        });
    }

    @Test
    void newtonAndNovaDoNotShareATrial() throws Exception {
        Fx.run(() -> {
            openPanel();
            set("arrange-radius", "1.5");
            choose(NovaModule.INSTANCE);
            assertOpen(false);
            assertEquals(new Root(1.5, 0), nova.roots().positions().getFirst());
            assertTrue(nova.isMapShown());
            openPanel();
            set("arrange-radius", "2");
            assertEquals(new Root(2, 0), nova.roots().positions().getFirst());
            assertEquals(new Root(1.5, 0), newton.roots().positions().getFirst());
            find("#side-nova", ToggleButton.class).fire();
            layout();
            assertOpen(false);
            assertFalse(nova.isMapShown());
            openPanel();
            fire("arrange-cancel");
            assertEquals(new Root(2, 0), nova.roots().positions().getFirst());
        });
    }

    @Test
    void worksOnTheMapOfARoot() throws Exception {
        Fx.run(() -> {
            newton.showOtherSide();
            layout();
            openPanel();
            set("arrange-radius", "1.5");
            assertTrue(newton.isMapShown());
            fire("arrange-cancel");
            assertEquals(new Root(1, 0), newton.roots().positions().getFirst());
            openPanel();
            fire("arrange-apply");
            assertTrue(newton.isMapShown());
        });
    }

    private void assertPanelIsInView() {
        ScrollPane sections = find("#sections", ScrollPane.class);
        Bounds visible = sections.localToScene(sections.getLayoutBounds());
        Node panel = find("#arrange-panel", Node.class);
        Bounds place = panel.localToScene(panel.getLayoutBounds());
        assertTrue(place.getMinY() >= visible.getMinY() - 1 && place.getMaxY() <= visible.getMaxY() + 1,
                place + " is not in " + visible);
    }

    @Test
    void theButtonsStayInViewWhileTheListGrows() throws Exception {
        Fx.run(() -> {
            openPanel();
            assertPanelIsInView();
            find("#arrange-new", RadioButton.class).fire();
            layout();
            assertPanelIsInView();
            choose(Kind.SPIRAL);
            assertPanelIsInView();
        });
    }

    /** At the normal width of the sidebar, and also below a long list. */
    @Test
    void allOfThePanelCanBeSeen() throws Exception {
        Fx.run(() -> {
            newton.addRandomRoots(61, new Random(1));
            layout();
            openPanel();
            Node panel = find("#arrange-panel", Node.class);
            for (Kind kind : Kind.values()) {
                choose(kind);
                assertPanelIsInView();
                Bounds place = panel.localToScene(panel.getLayoutBounds());
                for (Node control : panel.lookupAll("*")) {
                    assertTrue(control.localToScene(control.getLayoutBounds()).getMaxX() <= place.getMaxX() + 0.5,
                            control + " sticks out");
                }
                assertTrue(field("arrange-count").getWidth() >= 34);
                for (Node text : panel.lookupAll(".text")) {
                    if (text instanceof Text shown && text.getParent() instanceof Labeled label && label.getText() != null) {
                        assertEquals(label.getText(), shown.getText(), "not cut off");
                    }
                }
            }
        });
    }
}

package lu.unreal.fractals.app;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseEvent;
import javafx.scene.paint.Color;
import javafx.stage.Window;
import lu.unreal.fractals.app.DiscFractal.Disc;
import lu.unreal.fractals.app.Dialogs.UnsavedChanges;
import lu.unreal.fractals.coloring.ColorModel;
import lu.unreal.fractals.coloring.ColorSetting;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.newton.Root;
import lu.unreal.fractals.scene.ImageSize;
import lu.unreal.fractals.scene.Quality;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Two fractals with nothing in common in one window. {@link WindowTest} also fails if anything goes wrong in a listener, such as
 * a control of one fractal that sees the content of the other.
 */
class SwitchingFractalsTest extends WindowTest {

    SwitchingFractalsTest() {
        super(new ExplorerModel(DiscModule.WITH_NEWTON, NewtonContent.START, System::nanoTime));
    }

    @SuppressWarnings("unchecked")
    private void choose(FractalModule module) {
        ((ComboBox<FractalModule>) find("#fractal", ComboBox.class)).setValue(module);
        layout();
    }

    private void chooseDisc() {
        choose(DiscModule.INSTANCE);
    }

    private void chooseNewton() {
        choose(NewtonModule.INSTANCE);
    }

    @Test
    void theSwitchIsOnlyThereForAFractalWithTwoSides() throws Exception {
        Fx.run(() -> {
            layout();
            assertTrue(lookup("#side-switch").isVisible());
            chooseDisc();
            assertFalse(lookup("#side-switch").isVisible());
            assertNull(lookup("#side-newton"));
            chooseNewton();
            assertTrue(lookup("#side-switch").isVisible());
        });
    }

    private Disc disc() {
        return ((DiscModule.Content) model.content()).disc();
    }

    private Node lookup(String selector) {
        return view.scene().lookup(selector);
    }

    private List<String> editItems() {
        return find(".menu-bar", MenuBar.class).getMenus().get(1).getItems().stream().map(MenuItem::getText)
                .filter(Objects::nonNull).toList();
    }

    @Test
    void theWindowHasTheControlsOfTheFractalThatIsShown() throws Exception {
        Fx.run(() -> {
            layout();
            assertEquals("Newton", ((FractalModule) find("#fractal", ComboBox.class).getValue()).displayName());
            Node roots = find("#section-roots", Node.class);
            assertNull(lookup("#radius"));
            chooseDisc();
            assertEquals("2", text("#radius"));
            assertNotNull(lookup("#disc-handle"));
            for (String ofNewton : List.of("#section-roots", "#section-factor", "#section-polynomial", ".root-handle")) {
                assertNull(lookup(ofNewton), ofNewton);
            }
            assertEquals(List.of("Undo", "Redo", "Double the radius"), editItems());
            assertEquals(List.of(DiscFractal.TWO_COLORS), find("#color-model", ComboBox.class).getItems());
            assertEquals(DiscFractal.TWO_COLORS, find("#color-model", ComboBox.class).getValue());
            assertNotNull(lookup("#two-colors-inside"));
            assertNull(lookup("#by-root-strength"));
            assertEquals("Zoom 1x", text("#zoom-factor"));
        });
        waitForFinalPicture();
        Fx.run(() -> {
            assertEquals(Color.RED, pane.snapshot(null, null).getPixelReader()
                    .getColor((int) model.geometry().x(1), (int) model.geometry().y(1)));
            chooseNewton();
            assertNotNull(lookup("#section-roots"));
            assertNotNull(lookup("#section-polynomial"));
            assertEquals(3, handles().getChildren().size());
            assertNull(lookup("#radius"));
            assertNull(lookup("#disc-handle"));
            assertEquals(List.of("Undo", "Redo", "Add root", "Delete root"), editItems());
            assertEquals(4, find("#color-model", ComboBox.class).getItems().size());
        });
        waitForFinalPicture();
        assertNull(Fx.call(() -> view.preview().failureProperty().get()));
    }

    @Test
    void everyFractalStaysAsItWasLeft() throws Exception {
        SceneState[] left = new SceneState[2];
        Fx.run(() -> {
            layout();
            newton.moveRoot(1, 2, 0);
            model.setViewport(new Viewport(0.5, 0, 1));
            model.setPreviewQuality(new Quality(222, 2));
            model.setFinalQuality(new Quality(3333, 3));
            model.setOutputSize(new ImageSize(700, 500));
            model.setColorModel(model.coloring().models().getLast());
            find("#grayscale-waveSpeed", NumberField.class).setText("3");
            left[0] = model.state();

            chooseDisc();
            assertEquals(new Disc(0, 0, 2), disc());
            assertEquals(DiscFractal.START_VIEWPORT, model.viewport());
            assertEquals(new Quality(100, 1), model.state().previewQuality());
            assertEquals(new Quality(500, 2), model.state().finalQuality());
            assertEquals(new ImageSize(700, 500), model.state().outputSize());
            field("radius").setText("3");
            chooseColor("#two-colors-inside", "#00FF00");
            model.setPreviewQuality(new Quality(50, 1));
            model.setOutputSize(new ImageSize(80, 60));
            left[1] = model.state();

            chooseNewton();
            assertEquals(left[0], model.state());
            assertEquals("3", text("#grayscale-waveSpeed"));
            assertEquals("222", text("#iteration-limit"));
            chooseDisc();
            assertEquals(left[1], model.state());
            assertEquals("3", text("#radius"));
        });
    }

    @Test
    void undoCoversChangingTheFractal() throws Exception {
        Fx.run(() -> {
            layout();
            newton.moveRoot(1, 2, 0);
            model.setPreviewQuality(new Quality(222, 1));
            chooseDisc();
            field("radius").setText("3");
            press(field("radius"), KeyCode.ENTER);
            chooseNewton();
            newton.selectRoot(1);
            newton.setFactor(0.9, 0);

            press(pane, KeyCode.Z, true, false);
            assertEquals(1, newton.factor().re());
            press(pane, KeyCode.Z, true, false);
            assertEquals(3, disc().radius());
            assertEquals(0, model.selectedPart());
            assertEquals("Disc", ((FractalModule) find("#fractal", ComboBox.class).getValue()).displayName());
            assertNotNull(lookup("#radius"));
            press(pane, KeyCode.Z, true, false);
            assertEquals(2, disc().radius());
            press(pane, KeyCode.Z, true, false);
            assertEquals(new Root(2, 0), newton.roots().positions().getFirst());
            assertEquals(222, model.state().previewQuality().iterationLimit());
            press(pane, KeyCode.Z, true, false);
            assertEquals(NewtonContent.START, model.content());
            assertFalse(model.canUndoProperty().get());
            for (int i = 0; i < 5; i++) {
                press(pane, KeyCode.Y, true, false);
            }
            assertFalse(model.canRedoProperty().get());
            assertEquals(0.9, newton.factor().re());
            chooseDisc();
            assertEquals(3, disc().radius());
        });
        waitForFinalPicture();
    }

    /** The mouse and the keyboard only reach what is shown, however often the fractal was changed. */
    @Test
    void theMouseAndTheKeyboardAreMeantForTheFractalThatIsShown() throws Exception {
        Fx.run(() -> {
            layout();
            newton.selectRoot(1);
            chooseDisc();
            chooseNewton();
            chooseDisc();
            FractalContent roots = model.stateOf(NewtonModule.INSTANCE).design().content();

            double rootX = model.geometry().x(1);
            double rootY = model.geometry().y(0);
            mouse(pane, MouseEvent.MOUSE_MOVED, rootX, rootY, 0, false, true);
            assertNull(pane.getCursor());
            doubleClick(rootX + 100, rootY + 90);
            drag(pane, rootX, rootY, rootX + 30, rootY, rootX + 60, rootY);
            assertFalse(DiscFractal.START_VIEWPORT.equals(model.viewport()), "the picture was dragged");
            assertEquals(new Disc(0, 0, 2), disc());
            press(pane, KeyCode.DELETE);
            assertEquals(0, disc().radius());
            assertEquals("Type a radius", text("#empty-hint"));
            assertSame(roots, model.stateOf(NewtonModule.INSTANCE).design().content());
            press(pane, KeyCode.HOME);
            assertEquals(DiscFractal.START_VIEWPORT, model.viewport());

            chooseNewton();
            assertEquals("", text("#empty-hint"));
            double discX = model.geometry().x(0);
            double discY = model.geometry().y(0);
            Viewport before = model.viewport();
            drag(pane, discX, discY, discX + 30, discY, discX + 60, discY);
            assertFalse(before.equals(model.viewport()), "there is no disc here any more");
            assertEquals(0, model.stateOf(DiscModule.INSTANCE).design().content() instanceof DiscModule.Content content
                    ? content.disc().radius() : -1);
        });
    }

    /** What a control still wants to do after its fractal is gone must not bring that back. */
    @Test
    void nothingChangesAFractalThatIsNotShown() throws Exception {
        Fx.run(() -> {
            layout();
            ColorModel byRoot = model.coloring().model();
            chooseDisc();
            SceneState before = model.state();
            newton.setFactor(0.5, 0);
            newton.removeRoot(1);
            newton.addRandomRoots(3, new Random(1));
            assertFalse(model.setColorSetting(byRoot, (ColorSetting) byRoot.settings().getLast(), 0x123456));
            assertEquals(before, model.state());
            assertEquals(NewtonContent.START, newton.content());
        });
    }

    @Test
    void aDragEndsWhenAnotherFractalIsChosen() throws Exception {
        Fx.run(() -> {
            layout();
            double x = model.geometry().x(1);
            double y = model.geometry().y(0);
            mouse(pane, MouseEvent.MOUSE_PRESSED, x, y, 1, false, true);
            mouse(pane, MouseEvent.MOUSE_DRAGGED, x + 30, y, 1, false, false);
            chooseDisc();
            assertFalse(model.gestureProperty().get());
            assertNull(pane.getCursor());
            mouse(pane, MouseEvent.MOUSE_DRAGGED, x + 60, y, 1, false, false);
            mouse(pane, MouseEvent.MOUSE_RELEASED, x + 60, y, 1, false, false);
            assertEquals(new Disc(0, 0, 2), disc());
            assertEquals(DiscFractal.START_VIEWPORT, model.viewport());
        });
    }

    /** The section with the focus and the popup of its color is taken away while they are in use. */
    @Test
    void undoFromAControlThatDisappears() throws Exception {
        Fx.run(() -> {
            layout();
            chooseDisc();
            chooseNewton();
            ColorButton color = find("#root-1-color", ColorButton.class);
            color.fire();
            assertTrue(color.popup().isShowing());
            press(color.popup().getScene().getRoot().lookup("#color-hex"), KeyCode.Z, true, false);
            assertEquals(DiscModule.INSTANCE, model.module());
            assertFalse(color.popup().isShowing());
            press(pane, KeyCode.Y, true, false);
            layout();

            field("factor-re").requestFocus();
            type(field("factor-re"), "x");
            press(field("factor-re"), KeyCode.ESCAPE);
            press(field("factor-re"), KeyCode.Z, true, false);
            assertEquals(DiscModule.INSTANCE, model.module());
            assertSame(pane, view.scene().getFocusOwner());
        });
    }

    @Test
    void aNewSceneKeepsTheFractal() throws Exception {
        Fx.run(() -> {
            layout();
            chooseDisc();
            field("radius").setText("3");
            dialogs.answer = UnsavedChanges.DISCARD;
            press(pane, KeyCode.N, true, false);
            assertEquals(new Disc(0, 0, 2), disc());
            assertEquals(1, dialogs.calls.size());
        });
    }

    /** The question comes when something can get lost, and then shows what it is about. */
    @Test
    void asksAboutUnsavedChangesOfEveryFractal(@TempDir Path folder) throws Exception {
        Fx.run(() -> {
            layout();
            chooseDisc();
            assertTrue(view.document().mayLeave());
            chooseNewton();
            newton.moveRoot(1, 2, 0);
            chooseDisc();
            model.zoomAt(1, 1, 2);
            assertEquals("*Untitled - Unreal Fractals", stage.getTitle());
            assertEquals(List.of(), dialogs.calls);
            press(pane, KeyCode.N, true, false);
            assertEquals(List.of(), dialogs.calls, "the roots are still there");

            assertFalse(view.document().mayLeave());
            assertEquals(List.of("unsaved your Newton scene"), dialogs.calls);
            assertEquals(NewtonModule.INSTANCE, model.module());

            chooseDisc();
            field("radius").setText("3");
            dialogs.answer = UnsavedChanges.DISCARD;
            assertTrue(view.document().mayLeave());
            assertEquals(List.of("unsaved [Disc: not saved yet, Newton: not saved yet]"),
                    dialogs.calls.subList(1, dialogs.calls.size()));

            chooseDisc();
            dialogs.answer = UnsavedChanges.SAVE;
            dialogs.file = folder.resolve("disc.json");
            assertTrue(view.document().save());
            assertEquals("disc.json - Unreal Fractals", stage.getTitle());
            dialogs.file = folder.resolve("newton.json");
            assertTrue(view.document().mayLeave());
            assertTrue(read(folder.resolve("newton.json")).contains("\"newton\""));
            assertTrue(read(folder.resolve("disc.json")).contains("\"disc\""), "it was not replaced");
            assertEquals("disc.json - Unreal Fractals", stage.getTitle(), "shown again");
            chooseNewton();
            assertEquals("newton.json - Unreal Fractals", stage.getTitle());
        });
    }

    /** Otherwise Ctrl+S would replace a scene of one fractal with that of another. */
    @Test
    void everyFractalHasItsOwnFile(@TempDir Path folder) throws Exception {
        Fx.run(() -> {
            layout();
            dialogs.file = folder.resolve("newton.json");
            press(pane, KeyCode.S, true, false);
            chooseDisc();
            assertEquals("Unreal Fractals", stage.getTitle());
            dialogs.file = folder.resolve("disc.json");
            press(pane, KeyCode.S, true, false);
            assertEquals("disc.json - Unreal Fractals", stage.getTitle());
            chooseNewton();
            assertEquals("newton.json - Unreal Fractals", stage.getTitle());

            newton.setFactor(0.9, 0);
            chooseDisc();
            dialogs.calls.clear();
            dialogs.file = folder.resolve("newton.json");
            press(pane, KeyCode.O, true, false);
            assertEquals("unsaved newton.json (Newton)", dialogs.calls.getLast(), "opening would lose what was changed there");
            assertEquals(0.9, newton.factor().re());
            assertEquals(NewtonModule.INSTANCE, model.module());

            chooseDisc();
            dialogs.answer = UnsavedChanges.DISCARD;
            press(pane, KeyCode.O, true, false);
            assertEquals(NewtonModule.INSTANCE, model.module());
            assertEquals(1, newton.factor().re());
            model.undo();
            assertEquals(DiscModule.INSTANCE, model.module());
            assertFalse(model.canUndoProperty().get(), "the steps of the replaced scene are gone");
            model.redo();
            assertEquals(1, newton.factor().re());

            newton.setFactor(0.9, 0);
            dialogs.calls.clear();
            press(pane, KeyCode.O, true, false);
            assertEquals(2, dialogs.calls.size(), "one question and one file: " + dialogs.calls);
            chooseDisc();
            assertEquals("disc.json - Unreal Fractals", stage.getTitle());
        });
    }

    @Test
    void aFinalRenderOfAnotherFractalGoesOnAndCanBeOpened() throws Exception {
        Fx.run(() -> {
            layout();
            newton.moveRoot(1, 2, 0);
            model.setOutputSize(new ImageSize(1600, 1000));
            view.exports().start(new ExportModel.Request(new RenderFolders.Choice(renderFolder, "roots", "", null),
                    model.state().renderSettings(OptionalInt.empty()), model.state().coloringWithParts()));
            chooseDisc();
            assertTrue(view.exports().isBusy());
            field("radius").setText("3");
        });
        Fx.waitFor("the image is finished", () -> !view.exports().isBusy());
        assertTrue(Files.exists(renderFolder.resolve("roots/images/by-root.png")));
        StoredRenders renders = new StoredRenders(new Background(Runnable::run, Runnable::run), DiscModule.WITH_NEWTON);
        renders.search(renderFolder);
        StoredRenders.Entry entry = renders.entries().getFirst();
        Fx.run(() -> {
            assertEquals(4, StoredRenders.colorChoices(entry, model.state()).size(), "the colors of the disc do not fit");
            dialogs.answer = UnsavedChanges.DISCARD;
            assertTrue(view.document().openRender(entry.render().settings(), entry.coloring()));
            assertEquals(NewtonModule.INSTANCE, model.module());
            assertEquals(entry.render().settings(), model.state().renderSettings(OptionalInt.empty()));
            assertEquals(1, dialogs.calls.size(), "about the roots, because the disc is still there");
            chooseDisc();
            assertEquals(3, disc().radius());
        });
    }

    /** It can stay open while the fractal is changed next to it. */
    @Test
    void theExportDialogFollowsTheFractal() throws Exception {
        Fx.run(() -> {
            layout();
            find("#export-image", Button.class).fire();
            chooseDisc();
            ComboBox<?> colors = (ComboBox<?>) Window.getWindows().stream()
                    .map(window -> window.getScene().getRoot()).filter(root -> "export-dialog".equals(root.getId()))
                    .findFirst().orElseThrow().lookup("#export-color-model");
            assertEquals(List.of(DiscFractal.TWO_COLORS), colors.getItems());
            assertEquals(DiscFractal.TWO_COLORS, colors.getValue());
            chooseNewton();
            assertEquals(4, colors.getItems().size());
            assertEquals("by-root", model.coloring().model().id());
        });
        waitForFinalPicture();
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

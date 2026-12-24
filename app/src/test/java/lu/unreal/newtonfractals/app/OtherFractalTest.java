package lu.unreal.newtonfractals.app;

import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import lu.unreal.newtonfractals.app.DiscFractal.Disc;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.scene.ImageSize;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The whole app with a fractal that has nothing in common with Newton's, see {@link DiscModule}. */
class OtherFractalTest extends WindowTest {

    OtherFractalTest() {
        super(new ExplorerModel(DiscModule.ONLY_DISCS, DiscModule.ONLY_DISCS.start(), System::nanoTime));
    }

    private Disc disc() {
        return ((DiscModule.Content) model.content()).disc();
    }

    private Color colorAt(double re, double im) {
        return pane.snapshot(null, null).getPixelReader()
                .getColor((int) model.geometry().x(re), (int) model.geometry().y(im));
    }

    @Test
    void isShownWithItsOwnControlsAndStartingView() throws Exception {
        Fx.run(() -> {
            layout();
            assertEquals(Color.RED, colorAt(1, 1));
            assertEquals(Color.BLUE, colorAt(3, 1));
            assertEquals("2", field("radius").getText());
            assertNull(view.scene().lookup("#root-list"));
            assertNull(view.scene().lookup("#polynomial"));
            assertEquals(List.of(DiscFractal.TWO_COLORS), find("#color-model", ComboBox.class).getItems());
            Circle handle = find("#disc-handle", Circle.class);
            assertEquals(model.geometry().x(0), handle.getCenterX(), 1e-9);

            assertEquals(DiscFractal.START_VIEWPORT, model.viewport());
            assertEquals("Zoom 1x", text("#zoom-factor"));
            model.setViewport(new Viewport(0, 0, 5));
            assertEquals("Zoom 2x", text("#zoom-factor"));
            press(pane, KeyCode.HOME);
            assertEquals(DiscFractal.START_VIEWPORT, model.viewport());
        });
    }

    @Test
    void isEditedAndUndoneLikeAnyOther() throws Exception {
        Fx.run(() -> {
            layout();
            double x = model.geometry().x(0);
            double y = model.geometry().y(0);
            Object kernel = model.previewRequestProperty().get().kernel();
            drag(pane, x, y, x + 40, y, x + 80, y - 40);
            assertEquals(model.geometry().re(x + 80), disc().re(), 0.01);
            assertEquals(model.geometry().im(y - 40), disc().im(), 0.01);
            assertEquals(DiscFractal.START_VIEWPORT, model.viewport(), "the picture was not dragged");
            assertFalse(kernel == model.previewRequestProperty().get().kernel());
            NumberField radius = field("radius");
            radius.setText("3");
            assertEquals(3, disc().radius());
            radius.setText("101");
            assertEquals("The disc is too large", text("#message"));
            press(radius, KeyCode.ENTER);
            assertEquals("", text("#message"));
        });
        waitForFinalPicture();
        Fx.run(() -> {
            assertEquals(Color.RED, colorAt(disc().re() + 2.8, disc().im()));
            model.undo();
            assertEquals(2, disc().radius());
            model.undo();
            assertEquals(new Disc(0, 0, 2), disc(), "the drag was one step");
            assertFalse(model.canUndoProperty().get());
            drag(pane, 20, 20, 60, 20);
            assertEquals(new Disc(0, 0, 2), disc());
            assertFalse(model.viewport().equals(DiscFractal.START_VIEWPORT), "the picture was dragged");
        });
    }

    @Test
    void theMenuTheDeleteKeyAndTheHelpKnowWhatItCanDo() throws Exception {
        Fx.run(() -> {
            menuItem("Edit", "Double the radius").fire();
            assertEquals(4, disc().radius());
            assertFalse(find("#empty-hint", Node.class).isVisible());
            press(pane, KeyCode.DELETE);
            assertEquals(0, disc().radius());
            assertTrue(find("#empty-hint", Node.class).isVisible());
            assertEquals("Type a radius", text("#empty-hint"));
            menuItem("Help", "Mouse and keyboard").fire();
            assertTrue(dialogs.calls.getLast().contains("Drag its middle"), dialogs.calls.getLast());
            assertFalse(dialogs.calls.getLast().contains("root"), dialogs.calls.getLast());
        });
    }

    private MenuItem menuItem(String menu, String text) {
        return find(".menu-bar", MenuBar.class).getMenus().stream().filter(each -> each.getText().equals(menu))
                .flatMap(each -> each.getItems().stream()).filter(item -> text.equals(item.getText())).findFirst().orElseThrow();
    }

    @Test
    void isColoredWithoutCalculating() throws Exception {
        Object[] kernel = {null};
        Fx.run(() -> {
            kernel[0] = model.previewRequestProperty().get().kernel();
            chooseColor("#two-colors-inside", "#00FF00");
        });
        waitForFinalPicture();
        Fx.run(() -> {
            assertEquals(Color.LIME, colorAt(1, 1));
            assertSame(kernel[0], model.previewRequestProperty().get().kernel());
        });
    }

    @Test
    void isSavedAndOpened(@TempDir Path folder) throws Exception {
        Fx.run(() -> {
            field("radius").setText("1.5");
            chooseColor("#two-colors-inside", "#00FF00");
            SceneState before = model.state();
            dialogs.file = folder.resolve("disc.json");
            press(pane, KeyCode.S, true, false);
            assertTrue(readString(dialogs.file).contains("\"fractal\": \"disc\""));
            press(pane, KeyCode.N, true, false);
            assertEquals(SceneState.startingWith(DiscModule.ONLY_DISCS.start()), model.state());
            press(pane, KeyCode.O, true, false);
            assertEquals(before, model.state());
            assertFalse(model.canUndoProperty().get());

            dialogs.file = Path.of("src/test/resources/lu/unreal/newtonfractals/app/saved/start.json");
            press(pane, KeyCode.O, true, false);
            assertTrue(dialogs.calls.getLast().startsWith("The scene could not be opened"), dialogs.calls.getLast());
            assertEquals(before, model.state(), "only discs are known here");
        });
    }

    @Test
    void isExportedAndItsRenderOpened() throws Exception {
        Fx.run(() -> {
            model.setOutputSize(new ImageSize(60, 40));
            field("radius").setText("1.5");
            ExportForm form = new ExportForm(model, view.exports(), settings, new Background(Runnable::run, Runnable::run),
                    () -> "", () -> LocalDate.parse("2026-12-24"));
            form.open();
            assertEquals("disc-2026-12-24", form.folderName());
            assertTrue(form.start(), form.summary().refusal());
            field("radius").setText("0");
            assertEquals("The disc has no size.", form.summary().refusal());
            form.close();
        });
        Fx.waitFor("the image is finished", () -> !view.exports().isBusy());
        assertTrue(Files.exists(renderFolder.resolve("disc-2026-12-24/images/two-colors.png")));
        StoredRenders renders = new StoredRenders(new Background(Runnable::run, Runnable::run), DiscModule.ONLY_DISCS);
        renders.search(renderFolder);
        StoredRenders.Entry entry = renders.entries().getFirst();
        assertTrue(renders.describe(entry).contains("\nRadius 1.5\n"), renders.describe(entry));
        Fx.run(() -> {
            dialogs.answer = Dialogs.UnsavedChanges.DISCARD;
            assertTrue(view.document().openRender(entry.render().settings(), entry.coloring()));
            assertEquals(1.5, disc().radius());
            assertEquals(entry.render().settings(), model.state().renderSettings(OptionalInt.empty()));
        });
    }

    private static String readString(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

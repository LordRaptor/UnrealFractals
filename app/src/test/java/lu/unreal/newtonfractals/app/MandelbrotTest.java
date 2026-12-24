package lu.unreal.newtonfractals.app;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.MenuButton;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.input.KeyCode;
import lu.unreal.newtonfractals.coloring.ColorListSetting;
import lu.unreal.newtonfractals.coloring.ColorListSetting.ReadyMade;
import lu.unreal.newtonfractals.coloring.Setting;
import lu.unreal.newtonfractals.engine.PreviewFrame;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.mandelbrot.MandelbrotFractal;
import lu.unreal.newtonfractals.scene.Quality;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The app as it is started, with the Mandelbrot set chosen, and editing its palette. */
class MandelbrotTest extends WindowTest {

    @BeforeEach
    @SuppressWarnings("unchecked")
    void choose() throws Exception {
        Fx.run(() -> {
            layout();
            ((ComboBox<FractalModule>) find("#fractal", ComboBox.class)).setValue(MandelbrotModule.INSTANCE);
            layout();
        });
        waitForFinalPicture();
    }

    private static ColorListSetting setting() {
        Setting<?> first = MandelbrotFractal.INSTANCE.colorModels().getFirst().settings().getFirst();
        return (ColorListSetting) first;
    }

    private List<Integer> colors() {
        return model.coloring().values().get(setting());
    }

    private int shownButtons() {
        layout();
        return (int) find("#palette-colors-list", Node.class).lookupAll(".color-button").size();
    }

    private void fire(String selector) {
        find(selector, Button.class).fire();
    }

    @Test
    void showsTheWholeSetWithItsOwnLimits() throws Exception {
        Fx.run(() -> {
            assertEquals(List.of("Newton", "Mandelbrot"), model.modules().all().stream().map(FractalModule::displayName).toList());
            assertEquals(new Viewport(-0.6, 0, 2.7), model.viewport());
            assertEquals(new Quality(MandelbrotFractal.INSTANCE.previewIterationLimit(), 1), model.state().previewQuality());
            assertEquals(new Quality(MandelbrotFractal.INSTANCE.finalIterationLimit(), 2), model.state().finalQuality());
            assertNull(view.scene().lookup("#section-roots"));
            int[] argb = view.preview().frameProperty().get().argb();
            int width = view.preview().frameProperty().get().grid().width();
            int height = argb.length / width;
            assertEquals(0xFF000000, argb[height / 2 * width + width / 2], "inside");
            assertNotEquals(0xFF000000, argb[0], "outside");
            model.setViewport(new Viewport(0, 0, 9));
            press(pane, KeyCode.HOME);
            assertEquals(new Viewport(-0.6, 0, 2.7), model.viewport());
        });
    }

    @Test
    void aReadyMadePaletteFillsInItsColors() throws Exception {
        PreviewFrame values = view.preview().calculatedFrame();
        Fx.run(() -> {
            MenuButton strip = find("#palette-colors", MenuButton.class);
            assertTrue(strip.getTooltip().getText().contains("#00073C #1E5ABE #EBF5FA #FAAA28 #781E1E"));
            for (int i = 0; i < setting().readyMade().size(); i++) {
                ReadyMade readyMade = setting().readyMade().get(i);
                RadioMenuItem item = (RadioMenuItem) strip.getItems().get(i);
                item.fire();
                assertEquals(readyMade.colors(), colors());
                assertEquals(readyMade.colors().size(), shownButtons());
                assertTrue(strip.getTooltip().getText().startsWith(readyMade.name()));
                assertTrue(item.isSelected());
                item.fire();
                assertTrue(item.isSelected(), "also after a second click");
                assertEquals(1, strip.getItems().stream().filter(each -> ((RadioMenuItem) each).isSelected()).count());
            }
            chooseColor("#palette-colors-1", "#123456");
            assertEquals(0x123456, colors().getFirst());
            assertTrue(strip.getTooltip().getText().startsWith("Your own colors\n#123456 "));
            assertTrue(strip.getItems().stream().noneMatch(each -> ((RadioMenuItem) each).isSelected()));
            assertTrue(find("#palette-colors-1", ColorButton.class).getTooltip().getText().contains("#123456"));
        });
        waitForFinalPicture();
        assertSame(values, view.preview().calculatedFrame(), "only the colors changed");
    }

    @Test
    void colorsCanBeAddedAndRemoved() throws Exception {
        Fx.run(() -> {
            List<Integer> five = colors();
            fire("#palette-colors-add");
            assertEquals(five, colors().subList(0, 5));
            assertEquals(0x8CFF9A, colors().getLast(), "light between dark neighbors, with a hue that was missing");
            fire("#palette-colors-add");
            fire("#palette-colors-add");
            assertEquals(8, shownButtons());
            assertTrue(find("#palette-colors-add", Button.class).isDisabled());
            for (int i = 0; i < 6; i++) {
                fire("#palette-colors-remove");
            }
            assertEquals(five.subList(0, 2), colors());
            assertEquals(2, shownButtons());
            assertTrue(find("#palette-colors-remove", Button.class).isDisabled());

            var menu = find("#palette-colors-1", ColorButton.class).getContextMenu().getItems();
            menu.getFirst().fire();
            assertEquals(3, shownButtons());
            assertEquals(five.get(1), colors().getLast(), "added in between");
            menu.getLast().fire();
            assertEquals(five.get(1), colors().getLast());
            assertEquals(2, colors().size());
            menu.getLast().fire();
            assertEquals(2, colors().size(), "there have to be two");
            for (int i = 0; i < 11; i++) {
                press(pane, KeyCode.Z, true, false);
            }
            assertEquals(five, colors());
            assertEquals(5, shownButtons());
        });
    }

    /** The popup belongs to a button that is gone after undo. */
    @Test
    void undoWhileTheAddedColorIsBeingChosen() throws Exception {
        Fx.run(() -> {
            List<Integer> five = colors();
            fire("#palette-colors-add");
            layout();
            ColorButton sixth = find("#palette-colors-6", ColorButton.class);
            sixth.fire();
            NumberField hex = (NumberField) sixth.popup().getScene().getRoot().lookup("#color-hex");
            hex.setText("#112233");
            assertEquals(0x112233, colors().getLast());
            press(hex, KeyCode.Z, true, false);
            press(hex, KeyCode.Z, true, false);
            assertEquals(five, colors());
            assertFalse(sixth.popup().isShowing());
            assertEquals(5, shownButtons());
        });
    }

    @Test
    void theHelpIsAboutThePaletteAndNotAboutRoots() throws Exception {
        Fx.run(() -> {
            menuItem("Help", "Mouse and keyboard").fire();
            assertTrue(dialogs.calls.getLast().contains("Right-click a color of the palette"), dialogs.calls.getLast());
            assertFalse(dialogs.calls.getLast().contains("root"));
        });
    }

    @Test
    void everySettingHasAControl() throws Exception {
        Fx.run(() -> {
            for (var colorModel : model.coloring().models()) {
                model.setColorModel(colorModel);
                layout();
                for (Setting<?> setting : colorModel.settings()) {
                    assertNotNull(view.scene().lookup("#" + colorModel.id() + "-" + setting.id()), setting.id());
                }
            }
        });
        waitForFinalPicture();
        assertNull(Fx.call(() -> view.preview().failureProperty().get()));
    }
}

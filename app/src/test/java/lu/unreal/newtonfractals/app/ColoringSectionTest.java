package lu.unreal.newtonfractals.app;

import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.ComboBox;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseEvent;
import javafx.scene.paint.Color;
import lu.unreal.newtonfractals.coloring.ChoiceSetting;
import lu.unreal.newtonfractals.coloring.ColorModel;
import lu.unreal.newtonfractals.coloring.ColorSetting;
import lu.unreal.newtonfractals.coloring.FlagSetting;
import lu.unreal.newtonfractals.coloring.NumberSetting;
import lu.unreal.newtonfractals.coloring.PartColorsSetting;
import lu.unreal.newtonfractals.coloring.Setting;
import lu.unreal.newtonfractals.engine.PreviewFrame;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Choosing and adjusting color models in the window. */
class ColoringSectionTest extends WindowTest {

    private int[] shownPixels() throws Exception {
        waitForFinalPicture();
        return Fx.call(() -> view.preview().frameProperty().get().argb());
    }

    private void choose(String id) {
        @SuppressWarnings("unchecked")
        ComboBox<ColorModel> chooser = (ComboBox<ColorModel>) find("#color-model", ComboBox.class);
        chooser.setValue(model.coloring().models().stream().filter(m -> m.id().equals(id)).findFirst().orElseThrow());
        layout();
    }

    private SettingSlider slider(String id) {
        return find("#" + id + "-slider", SettingSlider.class);
    }

    private Object value(String id) {
        Setting<?> setting = model.coloring().model().settings().stream().filter(s -> s.id().equals(id)).findFirst()
                .orElseThrow();
        return model.coloring().values().get(setting);
    }

    @Test
    void anotherModelRecolorsThePictureWithoutCalculating() throws Exception {
        int[] before = shownPixels();
        PreviewFrame values = view.preview().calculatedFrame();
        for (ColorModel colorModel : model.coloring().models().reversed()) {
            Fx.run(() -> choose(colorModel.id()));
            boolean isFirst = colorModel == model.coloring().models().getFirst();
            assertEquals(isFirst, Arrays.equals(before, shownPixels()), colorModel.id());
        }
        assertSame(values, view.preview().calculatedFrame());
    }

    @Test
    void everySettingHasAControl() throws Exception {
        Fx.run(() -> {
            for (ColorModel colorModel : model.coloring().models()) {
                choose(colorModel.id());
                for (Setting<?> setting : colorModel.settings()) {
                    String id = colorModel.id() + "-" + setting.id();
                    Class<? extends Node> type = switch (setting) {
                        case NumberSetting number -> NumberField.class;
                        case ChoiceSetting choice -> ComboBox.class;
                        case FlagSetting flag -> CheckBox.class;
                        case ColorSetting color -> ColorPicker.class;
                        case PartColorsSetting parts -> null;
                    };
                    if (type == null) {
                        assertNull(view.scene().lookup("#" + id));
                    } else {
                        assertTrue(find("#" + id, type).getLayoutBounds().getWidth() > 10, id);
                    }
                    if (setting instanceof NumberSetting number && number.slider() != NumberSetting.Slider.NONE) {
                        assertTrue(slider(id).getWidth() > 40, id);
                        assertEquals(number.toPosition(number.defaultValue()), slider(id).getValue(), 1e-9);
                    }
                }
            }
        });
    }

    @Test
    void draggingASliderChangesThePictureAndIsOneStep() throws Exception {
        int[] before = shownPixels();
        PreviewFrame values = view.preview().calculatedFrame();
        Fx.run(() -> {
            layout();
            Node thumb = slider("by-root-strength").lookup(".thumb");
            double middle = thumb.getLayoutBounds().getWidth() / 2;
            mouse(thumb, MouseEvent.MOUSE_PRESSED, middle, middle, 1, false, true);
            for (int i = 1; i <= 4; i++) {
                mouse(thumb, MouseEvent.MOUSE_DRAGGED, middle - 5, middle, 1, false, false); // the thumb moves along
                layout();
            }
            mouse(thumb, MouseEvent.MOUSE_RELEASED, middle, middle, 1, false, false);
            double strength = (Double) value("strength");
            assertTrue(strength < 0.8, "" + strength);
            assertEquals(Numbers.exact(strength), text("#by-root-strength"));
            assertEquals(strength, Math.round(strength * 100) / 100.0, "rounded to the step");
        });
        assertFalse(Arrays.equals(before, shownPixels()));
        assertSame(values, view.preview().calculatedFrame());
        Fx.run(() -> {
            press(pane, KeyCode.Z, true, false);
            assertFalse(model.canUndoProperty().get());
            assertEquals(0.85, slider("by-root-strength").getValue(), 1e-9);
        });
        assertTrue(Arrays.equals(before, shownPixels()));
    }

    /** From the smallest value on, where one key press is less than the step of the number. */
    @Test
    void theKeyboardMovesASliderThroughAllValues() throws Exception {
        Fx.run(() -> {
            field("by-root-halfIterations").setText("1");
            SettingSlider slider = slider("by-root-halfIterations");
            slider.requestFocus();
            for (int i = 0; i < 100; i++) {
                slider.increment();
            }
            assertEquals(1000.0, value("halfIterations"));
            pane.requestFocus();
            model.undo();
            assertEquals(1.0, value("halfIterations"), "one step until the slider lost the focus");
        });
    }

    /** The second step starts although nothing else ended the first one. */
    @Test
    void losingTheFocusEndsTheStepOfTheKeyboard() throws Exception {
        Fx.run(() -> {
            SettingSlider slider = slider("by-root-halfIterations");
            slider.requestFocus();
            slider.increment();
            slider.increment();
            Object first = value("halfIterations");
            pane.requestFocus();
            slider.requestFocus();
            slider.increment();
            assertNotEquals(first, value("halfIterations"));
            model.undo();
            assertEquals(first, value("halfIterations"));
            model.undo();
            assertEquals(30.0, value("halfIterations"));
            assertFalse(model.canUndoProperty().get());
        });
    }

    @Test
    void allKindsOfControlsChangeTheirSetting() throws Exception {
        Fx.run(() -> {
            NumberField strength = field("by-root-strength");
            strength.setText("0.333");
            assertEquals(0.333, value("strength"));
            assertEquals(0.333, slider("by-root-strength").getValue(), 1e-9);
            strength.setText("1.5");
            assertTrue(has(strength, "invalid"));
            assertEquals(0.333, value("strength"));

            find("#by-root-shadeBy", ComboBox.class).getSelectionModel().select(2);
            assertEquals("both", ((ChoiceSetting.Option) value("shadeBy")).id());

            ColorPicker unconverged = find("#by-root-unconverged", ColorPicker.class);
            unconverged.setValue(Color.web("#123456"));
            unconverged.fireEvent(new ActionEvent()); // as after choosing one
            assertEquals(0x123456, value("unconverged"));

            choose("grayscale");
            assertEquals(0, value("unconverged"));
            find("#grayscale-inverted", CheckBox.class).fire();
            assertEquals(true, value("inverted"));

            choose("by-root");
            assertEquals("0.333", text("#by-root-strength"));
            assertEquals(Color.web("#123456"), find("#by-root-unconverged", ColorPicker.class).getValue());
            find("#reset-coloring", Button.class).fire();
            assertEquals("0.85", text("#by-root-strength"));
            assertEquals("iterations", ((ChoiceSetting.Option) value("shadeBy")).id());
            assertEquals(0, value("unconverged"));
            choose("grayscale");
            assertTrue(find("#grayscale-inverted", CheckBox.class).isSelected(), "only one model was reset");
        });
    }

    @Test
    void aRootColorAppearsWithoutCalculating() throws Exception {
        PreviewFrame values = view.preview().calculatedFrame();
        Fx.run(() -> {
            model.handlesVisibleProperty().set(false);
            model.setRootColor(1, 0xFFFFFF);
        });
        shownPixels();
        assertSame(values, view.preview().calculatedFrame());
        Fx.run(() -> {
            Color atRoot = pane.snapshot(null, null).getPixelReader()
                    .getColor((int) model.geometry().x(1), (int) model.geometry().y(0));
            assertTrue(atRoot.getSaturation() < 0.01 && atRoot.getBrightness() > 0.9, atRoot.toString());
        });
    }
}

package lu.unreal.newtonfractals.fractal.newton;

import lu.unreal.newtonfractals.coloring.ColorModel;
import lu.unreal.newtonfractals.coloring.NumberSetting;
import lu.unreal.newtonfractals.coloring.NumberSetting.Slider;
import lu.unreal.newtonfractals.coloring.Setting;
import lu.unreal.newtonfractals.coloring.SettingValues;
import lu.unreal.newtonfractals.engine.Channel;
import lu.unreal.newtonfractals.engine.TileColoring;
import lu.unreal.newtonfractals.fractal.FractalDefinition;

import java.util.List;

/**
 * The model "Smooth" of the old project. Where that divided by the iteration limit, this has a setting of its own, so that
 * the preview and the final image have the same colors.
 */
public final class SmoothModel implements ColorModel {

    public static final SmoothModel INSTANCE = new SmoothModel();

    static final NumberSetting HUE_SHIFT = PeriodicModel.HUE_SHIFT;
    static final NumberSetting SATURATION_PERIOD = new NumberSetting("saturationPeriod", "Gray after",
            "The number of iterations after which a color has turned gray. It then returns, and so on.",
            1, 65_535, 1, 500.0, Slider.LOGARITHMIC);
    static final NumberSetting BRIGHTNESS = new NumberSetting("brightness", "Brightness",
            "Above 1, the bright rings become wider", 0, 10, 0.05, 1.0, Slider.LINEAR);

    private static final int ALL_ITERATIONS = 65_535;

    private SmoothModel() {
    }

    @Override
    public String id() {
        return "classic-smooth";
    }

    @Override
    public String displayName() {
        return "Classic Smooth";
    }

    @Override
    public List<Channel> channels() {
        return PeriodicModel.INSTANCE.channels();
    }

    @Override
    public List<Setting<?>> settings() {
        return List.of(NewtonColors.ROOT_COLORS, ClassicColoring.COLORS_FROM, HUE_SHIFT, SATURATION_PERIOD, BRIGHTNESS, NewtonColors.UNCONVERGED, NewtonColors.UNDEFINED);
    }

    @Override
    public TileColoring createColoring(SettingValues values, FractalDefinition<?> definition) {
        return new ClassicColoring(values.get(HUE_SHIFT), values.get(SATURATION_PERIOD), ALL_ITERATIONS, 1,
                values.get(BRIGHTNESS), values);
    }
}

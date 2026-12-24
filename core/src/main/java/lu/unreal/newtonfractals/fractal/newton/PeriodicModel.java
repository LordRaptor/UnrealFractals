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

/** The model "Periodic" of the old project. Its constants are the defaults of the settings. */
public final class PeriodicModel implements ColorModel {

    public static final PeriodicModel INSTANCE = new PeriodicModel();

    static final NumberSetting HUE_SHIFT = new NumberSetting("hueShift", "Hue shift",
            "Turns all colors around the color circle, in degrees. Not used with the colors of the roots.", 0, 360, 1, 0.0, Slider.LINEAR);
    static final NumberSetting SATURATION_PERIOD = new NumberSetting("saturationPeriod", "Gray after",
            "The number of iterations after which a color has turned gray. It then returns, until the last iteration that counts.",
            1, 1000, 1, 64.0, Slider.LOGARITHMIC);
    static final NumberSetting MAX_ITERATIONS = new NumberSetting("maxIterations", "Last iteration",
            "The saturation stays the same after this many iterations", 0, 1000, 1, 100.0, Slider.LINEAR);
    static final NumberSetting WAVE_SPEED = new NumberSetting("waveSpeed", "Ring density",
            "How quickly bright and dark alternate with the largest distance from 0 on the way to the root", 0.01, 10, 0.01,
            1.0, Slider.LOGARITHMIC);

    private PeriodicModel() {
    }

    @Override
    public String id() {
        return "classic-periodic";
    }

    @Override
    public String displayName() {
        return "Classic Periodic";
    }

    @Override
    public List<Channel> channels() {
        return List.of(NewtonKernel.ROOT, NewtonKernel.ITERATIONS, NewtonKernel.Z_RE, NewtonKernel.Z_IM,
                NewtonKernel.MAX_ABS);
    }

    @Override
    public List<Setting<?>> settings() {
        return List.of(NewtonColors.ROOT_COLORS, ClassicColoring.COLORS_FROM, HUE_SHIFT, SATURATION_PERIOD, MAX_ITERATIONS, WAVE_SPEED, NewtonColors.UNCONVERGED,
                NewtonColors.UNDEFINED);
    }

    @Override
    public TileColoring createColoring(SettingValues values, FractalDefinition<?> definition) {
        return new ClassicColoring(values.get(HUE_SHIFT), values.get(SATURATION_PERIOD),
                (int) Math.round(values.get(MAX_ITERATIONS)), values.get(WAVE_SPEED), 1, values);
    }
}

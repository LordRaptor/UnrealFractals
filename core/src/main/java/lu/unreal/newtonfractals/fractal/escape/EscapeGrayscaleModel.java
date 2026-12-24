package lu.unreal.newtonfractals.fractal.escape;

import lu.unreal.newtonfractals.coloring.ColorModel;
import lu.unreal.newtonfractals.coloring.FlagSetting;
import lu.unreal.newtonfractals.coloring.Setting;
import lu.unreal.newtonfractals.coloring.SettingValues;
import lu.unreal.newtonfractals.engine.Channel;
import lu.unreal.newtonfractals.engine.TileColoring;
import lu.unreal.newtonfractals.fractal.FractalDefinition;

import java.util.List;

/** Rings from black to white and back. The grayscale of Newton fractals has them for the distance, this one for the iterations. */
public final class EscapeGrayscaleModel implements ColorModel {

    public static final EscapeGrayscaleModel INSTANCE = new EscapeGrayscaleModel();

    static final FlagSetting INVERTED = new FlagSetting("inverted", "Inverted", "Exchanges bright and dark", false);

    private EscapeGrayscaleModel() {
    }

    @Override
    public String id() {
        return "grayscale";
    }

    @Override
    public String displayName() {
        return "Grayscale";
    }

    @Override
    public List<Channel> channels() {
        return EscapeTime.CHANNELS;
    }

    @Override
    public List<Setting<?>> settings() {
        return List.of(EscapeColoring.LENGTH, EscapeColoring.GROWTH, EscapeColoring.SHIFT, INVERTED, EscapeColoring.INSIDE);
    }

    @Override
    public TileColoring createColoring(SettingValues values, FractalDefinition<?> definition) {
        int[] grays = new int[EscapeColoring.STEPS];
        double sign = values.get(INVERTED) ? 1 : -1;
        for (int i = 0; i < grays.length; i++) {
            double wave = (1 + sign * Math.cos(2 * Math.PI * i / grays.length)) / 2;
            grays[i] = 0xFF000000 | (int) Math.round(255 * wave) * 0x010101;
        }
        return new EscapeColoring(values, grays);
    }
}

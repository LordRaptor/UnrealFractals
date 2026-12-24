package lu.unreal.newtonfractals.fractal.escape;

import lu.unreal.newtonfractals.coloring.ColorListSetting;
import lu.unreal.newtonfractals.coloring.ColorListSetting.ReadyMade;
import lu.unreal.newtonfractals.coloring.ColorModel;
import lu.unreal.newtonfractals.coloring.Gradient;
import lu.unreal.newtonfractals.coloring.Setting;
import lu.unreal.newtonfractals.coloring.SettingValues;
import lu.unreal.newtonfractals.engine.Channel;
import lu.unreal.newtonfractals.engine.TileColoring;
import lu.unreal.newtonfractals.fractal.FractalDefinition;

import java.util.List;

/** A few colors that blend into each other and repeat, the further the more iterations a point needed to escape. */
public final class PaletteModel implements ColorModel {

    public static final PaletteModel INSTANCE = new PaletteModel();

    /**
     * In all of them, brightness rises and falls only once (the rainbow is about even), so that a repetition looks like one ring.
     */
    private static final List<ReadyMade> READY_MADE = List.of(
            new ReadyMade("Night and fire", List.of(0x00073C, 0x1E5ABE, 0xEBF5FA, 0xFAAA28, 0x781E1E)),
            new ReadyMade("Blue and yellow (color-blind safe)", List.of(0x001E50, 0x2F7FD6, 0xF2F2F2, 0xFFD23C, 0x5A4600)),
            new ReadyMade("Black and white", List.of(0x080808, 0xF8F8F8)),
            new ReadyMade("Ice", List.of(0x03121F, 0x0B5F86, 0x7FD6E8, 0xFFFFFF, 0x5B8FB9)),
            new ReadyMade("Forest", List.of(0x0A1F14, 0x1F7A4C, 0xDDF0A8, 0xE8B04A, 0x6B3A1A)),
            new ReadyMade("Neon", List.of(0x14002E, 0x6A1FD0, 0xFF4FA3, 0xFFE9B0, 0x18B8B0)),
            new ReadyMade("Rainbow", List.of(0xD7263D, 0xF9A03F, 0xF5E663, 0x3FB56B, 0x2D9CDB, 0x7B4BC4)));

    static final ColorListSetting COLORS = new ColorListSetting("colors", "Palette",
            "The colors from few to many iterations. After the last one, the first one follows again.", 2, 8, READY_MADE);

    private PaletteModel() {
    }

    @Override
    public String id() {
        return "palette";
    }

    @Override
    public String displayName() {
        return "Palette";
    }

    @Override
    public List<Channel> channels() {
        return EscapeTime.CHANNELS;
    }

    @Override
    public List<Setting<?>> settings() {
        return List.of(COLORS, EscapeColoring.LENGTH, EscapeColoring.GROWTH, EscapeColoring.SHIFT, EscapeColoring.INSIDE);
    }

    @Override
    public TileColoring createColoring(SettingValues values, FractalDefinition<?> definition) {
        return new EscapeColoring(values, Gradient.repeating(values.get(COLORS), EscapeColoring.STEPS));
    }
}

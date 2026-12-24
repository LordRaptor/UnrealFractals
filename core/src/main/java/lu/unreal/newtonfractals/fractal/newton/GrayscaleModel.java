package lu.unreal.newtonfractals.fractal.newton;

import lu.unreal.newtonfractals.coloring.ColorModel;
import lu.unreal.newtonfractals.coloring.FlagSetting;
import lu.unreal.newtonfractals.coloring.NumberSetting;
import lu.unreal.newtonfractals.coloring.Setting;
import lu.unreal.newtonfractals.coloring.SettingValues;
import lu.unreal.newtonfractals.engine.Channel;
import lu.unreal.newtonfractals.engine.TileColoring;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.fractal.FractalDefinition;

import java.util.List;

/** The rings of the classic models in shades of gray. The old project had this as "Gray" and, with a speed of 2.5, "GrayLarge". */
public final class GrayscaleModel implements ColorModel {

    public static final GrayscaleModel INSTANCE = new GrayscaleModel();

    static final NumberSetting WAVE_SPEED = PeriodicModel.WAVE_SPEED;
    static final FlagSetting INVERTED = new FlagSetting("inverted", "Inverted", "Exchanges bright and dark", false);

    private GrayscaleModel() {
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
        return List.of(NewtonKernel.ROOT, NewtonKernel.MAX_ABS);
    }

    @Override
    public List<Setting<?>> settings() {
        return List.of(WAVE_SPEED, INVERTED, NewtonColors.UNCONVERGED, NewtonColors.UNDEFINED);
    }

    @Override
    public TileColoring createColoring(SettingValues values, FractalDefinition<?> definition) {
        return new Grayscale(values);
    }

    private static final class Grayscale implements TileColoring {

        private final double waveFrequency;
        /** By {@link OrbitWave#index}. */
        private final int[] colors;
        private final int unconverged;
        private final int undefined;

        Grayscale(SettingValues values) {
            waveFrequency = OrbitWave.frequency(values.get(WAVE_SPEED));
            boolean inverted = values.get(INVERTED);
            float[] grays = OrbitWave.table(wave -> 255 * (inverted ? 1 - wave : wave));
            colors = new int[grays.length];
            for (int i = 0; i < colors.length; i++) {
                colors[i] = NewtonColors.OPAQUE | Math.round(grays[i]) * 0x010101;
            }
            unconverged = NewtonColors.unconverged(values);
            undefined = NewtonColors.undefined(values);
        }

        @Override
        public void color(TileData data, int[] argb) {
            final byte[] roots = data.bytes(NewtonKernel.ROOT);
            final float[] maxAbs = data.floats(NewtonKernel.MAX_ABS);
            final int[] colors = this.colors;
            for (int i = 0; i < roots.length; i++) {
                int root = roots[i];
                argb[i] = root < 0 ? root == NewtonKernel.UNDEFINED ? undefined : unconverged
                        : colors[OrbitWave.index(maxAbs[i], waveFrequency)];
            }
        }
    }
}

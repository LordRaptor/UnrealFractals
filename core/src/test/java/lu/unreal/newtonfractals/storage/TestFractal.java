package lu.unreal.newtonfractals.storage;

import com.google.gson.JsonObject;
import lu.unreal.newtonfractals.coloring.ColorModel;
import lu.unreal.newtonfractals.coloring.Coloring;
import lu.unreal.newtonfractals.coloring.Setting;
import lu.unreal.newtonfractals.coloring.SettingValues;
import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.engine.Channel;
import lu.unreal.newtonfractals.engine.ChannelType;
import lu.unreal.newtonfractals.engine.TileColoring;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileKernel;
import lu.unreal.newtonfractals.engine.TileRegion;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.Fractal;
import lu.unreal.newtonfractals.fractal.FractalDefinition;
import lu.unreal.newtonfractals.json.FileFormatException;
import lu.unreal.newtonfractals.json.JsonFields;
import lu.unreal.newtonfractals.scene.ImageSize;
import lu.unreal.newtonfractals.scene.Quality;

import java.util.List;
import java.util.OptionalInt;
import java.util.function.Consumer;

/**
 * A quick fractal with a channel of every type, which shows that storage and export do not depend on Newton. Its parameter
 * changes the values.
 *
 * @param beforeTile  can hold up, observe or break single tiles
 * @param colorModels by default {@link #NOISE} and {@link #STRIPES}
 */
public record TestFractal(int kernelVersion, Consumer<TileRegion> beforeTile, List<ColorModel> colorModels) implements Fractal<Integer> {

    public static final Channel BYTE = new Channel("b", ChannelType.BYTE);
    public static final Channel SHORT = new Channel("s", ChannelType.SHORT);
    public static final Channel INT = new Channel("i", ChannelType.INT);
    public static final Channel FLOAT = new Channel("f", ChannelType.FLOAT);
    public static final Channel DOUBLE = new Channel("d", ChannelType.DOUBLE);
    public static final List<Channel> CHANNELS = List.of(BYTE, SHORT, INT, FLOAT, DOUBLE);

    /** Every sample has an unrelated color, which shows any sample in a wrong place. */
    public static final ColorModel NOISE = new Model("noise", List.of(INT),
            (data, argb) -> {
                int[] values = data.ints(INT);
                for (int i = 0; i < values.length; i++) {
                    argb[i] = 0xFF000000 | values[i];
                }
            });
    /** Reads other channels. */
    public static final ColorModel STRIPES = new Model("stripes", List.of(BYTE, DOUBLE),
            (data, argb) -> {
                byte[] bytes = data.bytes(BYTE);
                double[] doubles = data.doubles(DOUBLE);
                for (int i = 0; i < bytes.length; i++) {
                    argb[i] = 0xFF000000 | (bytes[i] & 0xFF) << 16 | ((int) (doubles[i] * 100) & 0xFF);
                }
            });

    /** The parameter for a picture that is quick to compress. */
    public static final int PLAIN = 0;

    public TestFractal() {
        this(1, region -> { });
    }

    public TestFractal(int kernelVersion, Consumer<TileRegion> beforeTile) {
        this(kernelVersion, beforeTile, List.of(NOISE, STRIPES));
    }

    public RenderSettings settings(int width, int height, int supersampling) {
        return new RenderSettings(new FractalDefinition<>(this, 7), new Viewport(0.3, -0.2, 4), new Quality(50, supersampling),
                new ImageSize(width, height), OptionalInt.empty());
    }

    public Coloring coloring() {
        return Coloring.defaults(colorModels());
    }

    @Override
    public String id() {
        return "test";
    }

    @Override
    public JsonObject writeParameters(Integer seed) {
        JsonObject json = new JsonObject();
        json.addProperty("seed", seed);
        return json;
    }

    @Override
    public Integer readParameters(JsonFields json) throws FileFormatException {
        return json.integer("seed", 0, 1000);
    }

    @Override
    public TileKernel createKernel(Integer seed, int iterationLimit) {
        return new Kernel(seed != PLAIN, seed * 1000 + iterationLimit, beforeTile);
    }

    private record Kernel(boolean noisy, int seed, Consumer<TileRegion> beforeTile) implements TileKernel {

        @Override
        public List<Channel> channels() {
            return CHANNELS;
        }

        @Override
        public boolean compute(TileRegion region, TileData out, Cancellation cancel) {
            beforeTile.accept(region);
            byte[] bytes = out.bytes(BYTE);
            short[] shorts = out.shorts(SHORT);
            int[] ints = out.ints(INT);
            float[] floats = out.floats(FLOAT);
            double[] doubles = out.doubles(DOUBLE);
            for (int row = 0; row < region.height(); row++) {
                if (cancel.isCancelled()) {
                    return false;
                }
                int y = region.y() + row;
                for (int column = 0; column < region.width(); column++) {
                    int x = region.x() + column;
                    int index = row * region.width() + column;
                    bytes[index] = (byte) (x / 9 + y / 5);
                    shorts[index] = (short) (x * y);
                    ints[index] = (noisy ? noise(x, y) : x / 9 << 8 | y / 5) & 0xFFFFFF;
                    floats[index] = (float) region.grid().re(x);
                    doubles[index] = region.grid().im(y);
                }
            }
            return true;
        }

        private int noise(int x, int y) {
            int hash = (x * 0x9E3779B1 + y + seed) * 0x85EBCA6B;
            return (hash ^ hash >>> 15) * 0xC2B2AE35 >>> 7;
        }
    }

    public record Model(String id, List<Channel> channels, TileColoring coloring) implements ColorModel {

        @Override
        public String displayName() {
            return id;
        }

        @Override
        public List<Setting<?>> settings() {
            return List.of();
        }

        @Override
        public TileColoring createColoring(SettingValues values, FractalDefinition<?> definition) {
            return coloring;
        }
    }
}

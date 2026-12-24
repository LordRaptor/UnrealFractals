package lu.unreal.newtonfractals.app;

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
import lu.unreal.newtonfractals.json.JsonFields;
import lu.unreal.newtonfractals.scene.ImageSize;
import lu.unreal.newtonfractals.scene.Quality;
import lu.unreal.newtonfractals.storage.RenderSettings;

import java.util.List;
import java.util.OptionalInt;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/** Calculates a tile only when the test permits it, so that a render stays in progress for as long as needed. */
final class GatedFractal implements Fractal<Integer> {

    static final int TILES = 6;
    private static final Channel VALUE = new Channel("value", ChannelType.BYTE);
    private static final List<ColorModel> MODELS = List.of(new Model("first", 0xFF336699), new Model("second", 0xFF996633));

    /** One permit for each tile that may be finished. */
    final Semaphore permits = new Semaphore(0);

    /** An image of 3x2 tiles. */
    RenderSettings settings() {
        return new RenderSettings(new FractalDefinition<>(this, 0), Viewport.DEFAULT, new Quality(1, 1),
                new ImageSize(3 * 512, 2 * 512), OptionalInt.empty());
    }

    Coloring coloring() {
        return Coloring.defaults(MODELS);
    }

    void openForever() {
        permits.release(1_000_000);
    }

    @Override
    public String id() {
        return "gated";
    }

    @Override
    public int kernelVersion() {
        return 1;
    }

    @Override
    public JsonObject writeParameters(Integer parameters) {
        return new JsonObject();
    }

    @Override
    public Integer readParameters(JsonFields json) {
        return 0;
    }

    @Override
    public List<ColorModel> colorModels() {
        return MODELS;
    }

    @Override
    public TileKernel createKernel(Integer parameters, int iterationLimit) {
        return new TileKernel() {
            @Override
            public List<Channel> channels() {
                return List.of(VALUE);
            }

            @Override
            public boolean compute(TileRegion region, TileData out, Cancellation cancel) {
                try {
                    while (!permits.tryAcquire(5, TimeUnit.MILLISECONDS)) {
                        if (cancel.isCancelled()) {
                            return false;
                        }
                    }
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
                return true;
            }
        };
    }

    private record Model(String id, int argb) implements ColorModel {

        @Override
        public String displayName() {
            return id;
        }

        @Override
        public List<Channel> channels() {
            return List.of(VALUE);
        }

        @Override
        public List<Setting<?>> settings() {
            return List.of();
        }

        @Override
        public TileColoring createColoring(SettingValues values, FractalDefinition<?> definition) {
            return (data, colors) -> java.util.Arrays.fill(colors, argb);
        }
    }
}

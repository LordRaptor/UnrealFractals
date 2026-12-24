package lu.unreal.newtonfractals.app;

import com.google.gson.JsonObject;
import lu.unreal.newtonfractals.app.DiscFractal.Disc;
import lu.unreal.newtonfractals.coloring.ColorModel;
import lu.unreal.newtonfractals.coloring.ColorSetting;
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

import java.util.List;

/** Not a fractal at all, but as different from Newton's as possible: a disc without roots, with a color model of its own. */
final class DiscFractal implements Fractal<Disc> {

    record Disc(double re, double im, double radius) {
    }

    static final DiscFractal INSTANCE = new DiscFractal();
    static final Viewport START_VIEWPORT = new Viewport(1, 0, 10);
    static final ColorSetting INSIDE = new ColorSetting("inside", "Inside", "The color of the disc", 0xFF0000);
    static final ColorModel TWO_COLORS = new TwoColors();

    private static final Channel IS_INSIDE = new Channel("inside", ChannelType.BYTE);

    private DiscFractal() {
    }

    @Override
    public String id() {
        return "disc";
    }

    @Override
    public int kernelVersion() {
        return 1;
    }

    @Override
    public JsonObject writeParameters(Disc disc) {
        JsonObject json = new JsonObject();
        json.addProperty("re", disc.re());
        json.addProperty("im", disc.im());
        json.addProperty("radius", disc.radius());
        return json;
    }

    @Override
    public Disc readParameters(JsonFields json) throws FileFormatException {
        return new Disc(json.number("re", -100, 100), json.number("im", -100, 100), json.number("radius", 0, 100));
    }

    @Override
    public TileKernel createKernel(Disc disc, int iterationLimit) {
        return new TileKernel() {
            @Override
            public List<Channel> channels() {
                return List.of(IS_INSIDE);
            }

            @Override
            public boolean compute(TileRegion region, TileData out, Cancellation cancel) {
                byte[] inside = out.bytes(IS_INSIDE);
                for (int i = 0; i < inside.length; i++) {
                    double re = region.grid().re(region.x() + i % region.width());
                    double im = region.grid().im(region.y() + i / region.width());
                    inside[i] = (byte) (Math.hypot(re - disc.re(), im - disc.im()) < disc.radius() ? 1 : 0);
                }
                return true;
            }
        };
    }

    @Override
    public List<ColorModel> colorModels() {
        return List.of(TWO_COLORS);
    }

    @Override
    public Viewport startViewport() {
        return START_VIEWPORT;
    }

    private static final class TwoColors implements ColorModel {

        @Override
        public String id() {
            return "two-colors";
        }

        @Override
        public String displayName() {
            return "Two colors";
        }

        @Override
        public List<Channel> channels() {
            return List.of(IS_INSIDE);
        }

        @Override
        public List<Setting<?>> settings() {
            return List.of(INSIDE);
        }

        @Override
        public TileColoring createColoring(SettingValues values, FractalDefinition<?> definition) {
            int inside = 0xFF000000 | values.get(INSIDE);
            return (data, colors) -> {
                byte[] isInside = data.bytes(IS_INSIDE);
                for (int i = 0; i < isInside.length; i++) {
                    colors[i] = isInside[i] == 1 ? inside : 0xFF0000FF;
                }
            };
        }
    }
}

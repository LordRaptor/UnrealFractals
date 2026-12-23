package lu.unreal.newtonfractals.scene;

import com.google.gson.JsonObject;
import lu.unreal.newtonfractals.engine.Downsampler;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.ColoringSettings;
import lu.unreal.newtonfractals.fractal.Fractal;
import lu.unreal.newtonfractals.fractal.FractalDefinition;
import lu.unreal.newtonfractals.json.FileFormatException;
import lu.unreal.newtonfractals.json.JsonFields;

import java.util.List;

/**
 * The parts that descriptions of pictures are made of, as JSON. Scene files consist of them, and so can other files that
 * say how something was calculated. Numbers are read back exactly.
 */
public final class DescriptionJson {

    private static final String FRACTAL = "fractal";
    private static final String PARAMETERS = "parameters";

    private DescriptionJson() {
    }

    /** Adds the fields {@code fractal} and {@code parameters}. */
    public static void addDefinition(JsonObject json, FractalDefinition<?> definition) {
        json.addProperty(FRACTAL, definition.fractal().id());
        json.add(PARAMETERS, definition.writeParameters());
    }

    /** @param known the fractals that may appear */
    public static FractalDefinition<?> readDefinition(JsonFields json, List<? extends Fractal<?>> known)
            throws FileFormatException {
        String id = json.string(FRACTAL);
        for (Fractal<?> fractal : known) {
            if (fractal.id().equals(id)) {
                return readParameters(fractal, json.object(PARAMETERS));
            }
        }
        throw new FileFormatException("This version of the app does not know the fractal \"" + id + "\"");
    }

    private static <P> FractalDefinition<P> readParameters(Fractal<P> fractal, JsonFields json) throws FileFormatException {
        return new FractalDefinition<>(fractal, fractal.readParameters(json));
    }

    public static JsonObject write(Viewport viewport) {
        JsonObject json = new JsonObject();
        json.addProperty("centerRe", viewport.centerRe());
        json.addProperty("centerIm", viewport.centerIm());
        json.addProperty("height", viewport.height());
        return json;
    }

    public static Viewport readViewport(JsonFields json) throws FileFormatException {
        double max = FractalScene.MAX_VIEWPORT_VALUE;
        return new Viewport(json.number("centerRe", -max, max), json.number("centerIm", -max, max),
                json.number("height", FractalScene.MIN_VIEWPORT_HEIGHT, max));
    }

    public static JsonObject write(Quality quality) {
        JsonObject json = new JsonObject();
        json.addProperty("iterationLimit", quality.iterationLimit());
        json.addProperty("supersampling", quality.supersampling());
        return json;
    }

    public static Quality readQuality(JsonFields json) throws FileFormatException {
        return new Quality(json.integer("iterationLimit", 1, Fractal.MAX_ITERATION_LIMIT),
                json.integer("supersampling", 1, Downsampler.MAX_SAMPLES_PER_SIDE));
    }

    public static JsonObject write(ImageSize size) {
        JsonObject json = new JsonObject();
        json.addProperty("width", size.width());
        json.addProperty("height", size.height());
        return json;
    }

    public static ImageSize readSize(JsonFields json) throws FileFormatException {
        return new ImageSize(json.integer("width", 1, ImageSize.MAX_SIDE), json.integer("height", 1, ImageSize.MAX_SIDE));
    }

    public static JsonObject write(ColoringSettings coloring) {
        JsonObject json = new JsonObject();
        json.addProperty("model", coloring.model());
        json.add("settings", coloring.settings());
        return json;
    }

    /** Only the color model itself can tell whether its settings make sense. */
    public static ColoringSettings readColoring(JsonFields json) throws FileFormatException {
        return new ColoringSettings(json.string("model"), json.object("settings").toJson());
    }
}

package lu.unreal.newtonfractals.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.Fractal;
import lu.unreal.newtonfractals.fractal.FractalDefinition;
import lu.unreal.newtonfractals.json.FileFormatException;
import lu.unreal.newtonfractals.json.JsonFields;
import lu.unreal.newtonfractals.scene.DescriptionJson;
import lu.unreal.newtonfractals.scene.ImageSize;
import lu.unreal.newtonfractals.scene.Quality;
import lu.unreal.newtonfractals.storage.StorageException.Problem;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.OptionalInt;
import java.util.TreeSet;

/** The content of {@code render.json}, and the hash of the settings that every tile carries as well. */
final class RenderCodec {

    static final String FORMAT = "fractal-explorer-render";
    static final int VERSION = 1;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private RenderCodec() {
    }

    static String write(RenderSettings settings) {
        JsonObject json = new JsonObject();
        json.addProperty("format", FORMAT);
        json.addProperty("version", VERSION);
        calculation(settings).asMap().forEach(json::add);
        settings.dpi().ifPresent(dpi -> json.addProperty("dpi", dpi));
        json.addProperty("settingsHash", HexFormat.of().formatHex(hash(settings)));
        return GSON.toJson(json) + "\n";
    }

    /** Everything that affects calculated values. */
    private static JsonObject calculation(RenderSettings settings) {
        JsonObject json = new JsonObject();
        DescriptionJson.addDefinition(json, settings.definition());
        json.addProperty("kernelVersion", settings.definition().fractal().kernelVersion());
        json.add("viewport", DescriptionJson.write(settings.viewport()));
        json.add("quality", DescriptionJson.write(settings.quality()));
        json.add("size", DescriptionJson.write(settings.size()));
        json.addProperty("tileSize", TileCodec.TILE_SIZE);
        return json;
    }

    static RenderSettings read(String text, List<? extends Fractal<?>> known) throws StorageException {
        try {
            JsonFields json = JsonFields.parse(text);
            if (!json.has("format") || !json.string("format").equals(FORMAT)) {
                throw new StorageException(Problem.NOT_A_RENDER, "This is not a render of the Fractal Explorer");
            }
            int version = json.integer("version", 1, Integer.MAX_VALUE);
            if (version > VERSION) {
                throw new StorageException(Problem.NEWER_FORMAT, "The render was saved by a newer version of the app (format "
                        + version + ", this version knows " + VERSION + ")");
            }
            checkKernelVersion(json, known); // first, because it can be the reason for unknown parameters
            FractalDefinition<?> definition = DescriptionJson.readDefinition(json, known);
            Viewport viewport = DescriptionJson.readViewport(json.object("viewport"));
            Quality quality = DescriptionJson.readQuality(json.object("quality"));
            ImageSize size = DescriptionJson.readSize(json.object("size"));
            json.integer("tileSize", TileCodec.TILE_SIZE, TileCodec.TILE_SIZE);
            OptionalInt dpi = json.has("dpi") ? OptionalInt.of(json.integer("dpi", 1, RenderSettings.MAX_DPI))
                    : OptionalInt.empty();
            RenderSettings settings = new RenderSettings(definition, viewport, quality, size, dpi);
            if (!json.string("settingsHash").equals(HexFormat.of().formatHex(hash(settings)))) {
                throw new StorageException(Problem.SETTINGS_CHANGED, "The settings of the render were changed after it was "
                        + "started, so its tiles do not fit them. Start a new render in another folder instead");
            }
            return settings;
        } catch (FileFormatException | IllegalArgumentException e) {
            throw new StorageException(Problem.UNREADABLE, "The render cannot be read: " + e.getMessage(), e);
        }
    }

    private static void checkKernelVersion(JsonFields json, List<? extends Fractal<?>> known)
            throws FileFormatException, StorageException {
        String id = json.string("fractal");
        int version = json.integer("kernelVersion", Integer.MIN_VALUE, Integer.MAX_VALUE);
        for (Fractal<?> fractal : known) {
            if (fractal.id().equals(id) && fractal.kernelVersion() != version) {
                throw new StorageException(Problem.OTHER_KERNEL_VERSION, "The render was calculated by another version of the "
                        + "app, whose results differ (calculation version " + version + ", this app has "
                        + fractal.kernelVersion() + "). It has to be started again in another folder");
            }
        }
    }

    /**
     * SHA-256 over an unambiguous form of the calculation settings, which depends neither on the order of the fields nor on
     * how numbers are written. Changing it makes existing renders unusable.
     */
    static byte[] hash(RenderSettings settings) {
        StringBuilder text = new StringBuilder();
        appendCanonical(calculation(settings), text);
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.toString().getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError("Every Java platform has SHA-256", e);
        }
    }

    static void appendCanonical(JsonElement value, StringBuilder out) {
        switch (value) {
            case JsonObject object -> {
                out.append('{');
                for (String name : new TreeSet<>(object.keySet())) {
                    appendText(name, out);
                    appendCanonical(object.get(name), out);
                }
                out.append('}');
            }
            case JsonArray array -> {
                out.append('[');
                array.forEach(element -> appendCanonical(element, out));
                out.append(']');
            }
            case JsonPrimitive number when number.isNumber() -> {
                String text = number.getAsString();
                BigDecimal exact = new BigDecimal(text);
                // A BigDecimal has no negative zero, but a calculation can tell the difference.
                out.append(exact.signum() == 0 && text.startsWith("-") ? "-0" : exact.stripTrailingZeros()).append(';');
            }
            case JsonPrimitive primitive when primitive.isString() -> appendText(primitive.getAsString(), out);
            default -> out.append(value).append(';'); // true, false or null
        }
    }

    /** The length keeps neighbouring texts apart. */
    private static void appendText(String text, StringBuilder out) {
        out.append('"').append(text.length()).append(':').append(text);
    }
}

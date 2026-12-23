package lu.unreal.newtonfractals.coloring;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import lu.unreal.newtonfractals.json.FileFormatException;
import lu.unreal.newtonfractals.json.JsonFields;

import java.util.Objects;

/** A color as 0xRRGGBB, stored as text such as {@code #4a8fd6}. */
public record ColorSetting(String id, String label, String description, Integer defaultValue) implements Setting<Integer> {

    public ColorSetting {
        Objects.requireNonNull(id);
        Objects.requireNonNull(label);
        Objects.requireNonNull(description);
        if (!isColor(defaultValue)) {
            throw new IllegalArgumentException("Default is not a color for " + id + ": " + defaultValue);
        }
    }

    static boolean isColor(int rgb) {
        return rgb >>> 24 == 0;
    }

    static String toText(int rgb) {
        return String.format("#%06x", rgb);
    }

    static int parse(String text) throws FileFormatException {
        if (!text.matches("#[0-9a-fA-F]{6}")) {
            throw new FileFormatException("\"" + text + "\" is not a color such as \"#4a8fd6\"");
        }
        return Integer.parseInt(text.substring(1), 16);
    }

    @Override
    public boolean allows(Integer value) {
        return isColor(value);
    }

    @Override
    public JsonElement toJson(Integer value) {
        return new JsonPrimitive(toText(value));
    }

    @Override
    public Integer read(JsonFields json) throws FileFormatException {
        return parse(json.string(id));
    }
}

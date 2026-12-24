package lu.unreal.newtonfractals.json;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Reads the fields of a JSON object that may be damaged or written by hand. Every problem becomes a
 * {@link FileFormatException} that names the field. Fields that nobody asks for are ignored.
 */
public final class JsonFields {

    private final JsonObject object;
    /** Where this object is in the file, such as {@code parameters.}; empty for the outermost one. */
    private final String path;

    private JsonFields(JsonObject object, String path) {
        this.object = object;
        this.path = path;
    }

    /** Reads a text that must consist of exactly one JSON object. */
    public static JsonFields parse(String text) throws FileFormatException {
        try (JsonReader reader = new JsonReader(new StringReader(text))) {
            reader.setStrictness(Strictness.STRICT);
            JsonElement content = JsonParser.parseReader(reader);
            if (reader.peek() == JsonToken.END_DOCUMENT && content.isJsonObject()) {
                return of(content.getAsJsonObject());
            }
        } catch (JsonParseException | IOException e) {
            // reported below; the details would not help a user
        }
        throw new FileFormatException("The file is damaged or not a JSON file");
    }

    public static JsonFields of(JsonObject object) {
        return new JsonFields(object, "");
    }

    public boolean has(String name) {
        return object.has(name);
    }

    /** The names of all fields. */
    public Set<String> names() {
        return Set.copyOf(object.keySet());
    }

    public JsonFields object(String name) throws FileFormatException {
        return toObject(get(name), path + name);
    }

    public List<JsonFields> objects(String name) throws FileFormatException {
        JsonArray array = array(name);
        List<JsonFields> objects = new ArrayList<>();
        for (int i = 0; i < array.size(); i++) {
            objects.add(toObject(array.get(i), path + name + "[" + i + "]"));
        }
        return objects;
    }

    public String string(String name) throws FileFormatException {
        return toText(get(name), path + name);
    }

    public List<String> strings(String name) throws FileFormatException {
        JsonArray array = array(name);
        List<String> strings = new ArrayList<>();
        for (int i = 0; i < array.size(); i++) {
            strings.add(toText(array.get(i), path + name + "[" + i + "]"));
        }
        return strings;
    }

    public boolean flag(String name) throws FileFormatException {
        if (get(name) instanceof JsonPrimitive value && value.isBoolean()) {
            return value.getAsBoolean();
        }
        throw new FileFormatException("\"" + path + name + "\" must be true or false");
    }

    /** A finite number within these limits. */
    public double number(String name, double min, double max) throws FileFormatException {
        if (get(name) instanceof JsonPrimitive value && value.isNumber()) {
            double number = value.getAsDouble();
            if (number >= min && number <= max && Double.isFinite(number)) {
                return number;
            }
        }
        throw new FileFormatException("\"" + path + name + "\" must be a number from " + min + " to " + max);
    }

    public int integer(String name, int min, int max) throws FileFormatException {
        if (get(name) instanceof JsonPrimitive value && value.isNumber()) {
            double number = value.getAsDouble();
            if (number >= min && number <= max && number == Math.rint(number)) {
                return (int) number;
            }
        }
        throw new FileFormatException("\"" + path + name + "\" must be a whole number from " + min + " to " + max);
    }

    /** For a value that was read but does not make sense. The message continues after the name of the field. */
    public FileFormatException problem(String name, String message) {
        return new FileFormatException("\"" + path + name + "\" " + message);
    }

    private JsonElement get(String name) throws FileFormatException {
        JsonElement value = object.get(name);
        if (value == null) {
            throw new FileFormatException("\"" + path + name + "\" is missing");
        }
        return value;
    }

    private JsonArray array(String name) throws FileFormatException {
        if (get(name) instanceof JsonArray array) {
            return array;
        }
        throw new FileFormatException("\"" + path + name + "\" must be a list");
    }

    private static JsonFields toObject(JsonElement value, String path) throws FileFormatException {
        if (value instanceof JsonObject object) {
            return new JsonFields(object, path + ".");
        }
        throw new FileFormatException("\"" + path + "\" must be a group of fields");
    }

    private static String toText(JsonElement value, String path) throws FileFormatException {
        if (value instanceof JsonPrimitive primitive && primitive.isString()) {
            return primitive.getAsString();
        }
        throw new FileFormatException("\"" + path + "\" must be a text");
    }
}

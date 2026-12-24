package lu.unreal.newtonfractals.coloring;

import com.google.gson.JsonElement;
import lu.unreal.newtonfractals.json.FileFormatException;
import lu.unreal.newtonfractals.json.JsonFields;

/**
 * Describes one value of a color model that can be adjusted: enough to show a control for it, to check it, and to store it.
 *
 * @param <T> type of the value: immutable, with a useful {@code equals}
 */
public sealed interface Setting<T> permits NumberSetting, ChoiceSetting, FlagSetting, ColorSetting, ColorListSetting,
        PartColorsSetting {

    /** Identifies the setting within its model, also in files. Never changes. */
    String id();

    /** For the user; short enough for the space next to a control. */
    String label();

    /** Explains the setting in a sentence or two. */
    String description();

    T defaultValue();

    boolean allows(T value);

    JsonElement toJson(T value);

    /** Reads the field that has the {@link #id} of this setting. */
    T read(JsonFields json) throws FileFormatException;
}

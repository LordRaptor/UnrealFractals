package lu.unreal.newtonfractals.coloring;

import com.google.gson.JsonObject;
import lu.unreal.newtonfractals.json.FileFormatException;
import lu.unreal.newtonfractals.json.JsonFields;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A valid value for every setting of a color model. Immutable. */
public final class SettingValues {

    private final List<Setting<?>> settings;
    /** By the id of the setting. Only values that are not the default. */
    private final Map<String, Object> changed;

    private SettingValues(List<Setting<?>> settings, Map<String, Object> changed) {
        this.settings = settings;
        this.changed = changed;
    }

    public static SettingValues defaults(ColorModel model) {
        return new SettingValues(List.copyOf(model.settings()), Map.of());
    }

    @SuppressWarnings("unchecked") // with() only accepts a value of the right type
    public <T> T get(Setting<T> setting) {
        check(setting);
        Object value = changed.get(setting.id());
        return value == null ? setting.defaultValue() : (T) value;
    }

    public <T> SettingValues with(Setting<T> setting, T value) {
        check(setting);
        if (!setting.allows(value)) {
            throw new IllegalArgumentException("Not allowed for " + setting.id() + ": " + value);
        }
        Map<String, Object> values = new HashMap<>(changed);
        if (value.equals(setting.defaultValue())) {
            values.remove(setting.id());
        } else {
            values.put(setting.id(), value);
        }
        return new SettingValues(settings, values);
    }

    private void check(Setting<?> setting) {
        if (!settings.contains(setting)) {
            throw new IllegalArgumentException("The model has no setting " + setting.id());
        }
    }

    /** Contains all settings, also those with their default value, so that later defaults do not change the picture. */
    JsonObject toJson() {
        JsonObject json = new JsonObject();
        settings.forEach(setting -> add(json, setting));
        return json;
    }

    private <T> void add(JsonObject json, Setting<T> setting) {
        json.add(setting.id(), setting.toJson(get(setting)));
    }

    /** Missing settings have their default value. */
    static SettingValues read(ColorModel model, JsonFields json) throws FileFormatException {
        SettingValues values = defaults(model);
        for (Setting<?> setting : model.settings()) {
            if (json.has(setting.id())) {
                values = values.withValueFrom(json, setting);
            }
        }
        return values;
    }

    private <T> SettingValues withValueFrom(JsonFields json, Setting<T> setting) throws FileFormatException {
        return with(setting, setting.read(json));
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof SettingValues that && settings.equals(that.settings) && changed.equals(that.changed);
    }

    @Override
    public int hashCode() {
        return changed.hashCode();
    }

    @Override
    public String toString() {
        return changed.toString();
    }
}

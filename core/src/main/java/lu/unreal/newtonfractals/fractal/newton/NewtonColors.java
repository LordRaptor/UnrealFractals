package lu.unreal.newtonfractals.fractal.newton;

import lu.unreal.newtonfractals.coloring.ColorSetting;
import lu.unreal.newtonfractals.coloring.PartColorsSetting;
import lu.unreal.newtonfractals.coloring.SettingValues;

/** What all color models have in common: samples that did not reach a root have a fixed color. */
final class NewtonColors {

    static final int OPAQUE = 0xFF000000;

    static final PartColorsSetting ROOT_COLORS = new PartColorsSetting("rootColors", "Root colors",
            "The color of each root");
    static final ColorSetting UNCONVERGED = new ColorSetting("unconverged", "Not converged",
            "Where no root was reached within the iteration limit", 0x000000);
    static final ColorSetting UNDEFINED = new ColorSetting("undefined", "Undefined",
            "Where the calculation cannot continue, because the derivative is 0", 0x000000);

    private NewtonColors() {
    }

    static int unconverged(SettingValues values) {
        return OPAQUE | values.get(UNCONVERGED);
    }

    static int undefined(SettingValues values) {
        return OPAQUE | values.get(UNDEFINED);
    }
}

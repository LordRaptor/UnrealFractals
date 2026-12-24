package lu.unreal.newtonfractals.coloring;

import lu.unreal.newtonfractals.engine.Channel;
import lu.unreal.newtonfractals.engine.TileColoring;
import lu.unreal.newtonfractals.fractal.FractalDefinition;

import java.util.List;

/**
 * One way to turn calculated values into colors. A fractal lists its models in
 * {@link lu.unreal.newtonfractals.fractal.Fractal#colorModels}. That is all it takes to add one: files, the export and the
 * controls in the sidebar follow from {@link #settings}.
 *
 * <p>Colors must depend on nothing but the values of the sample, the settings, and the parameters of the fractal that the
 * values were calculated with. Then tiles fit together, and the preview has the same colors as the final image. In
 * particular, a model never sees the picture as a whole, and the iteration limit in use is not known.
 *
 * <p>Implementations have no state, and there is one instance of each.
 */
public interface ColorModel {

    /** Identifies the model in files. Never changes. */
    String id();

    /** For the user. */
    String displayName();

    /** The channels that {@link #createColoring} reads. */
    List<Channel> channels();

    /** What can be adjusted, in the order in which it is shown. */
    List<Setting<?>> settings();

    /**
     * @param values     exactly the {@link #settings} of this model
     * @param definition what is colored. Its fractal is one that lists this model, so the type of the parameters is known
     */
    TileColoring createColoring(SettingValues values, FractalDefinition<?> definition);
}

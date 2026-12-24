package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.coloring.Coloring;
import lu.unreal.newtonfractals.engine.TileColoring;

import java.util.List;

/**
 * The colors of the scene: the color model with its settings, and the colors of the roots.
 *
 * @param coloring without colors for the roots
 */
record SceneColoring(Coloring coloring, RootList roots) implements PictureColoring {

    /**
     * Finds the color of each root by its identity, because roots may have been added, removed or reordered since the
     * picture was calculated. Roots that no longer exist keep their last color. The positions, A and the rest are those of
     * the picture, not those of the scene now.
     */
    @Override
    public TileColoring forPicture(PictureSource source) {
        List<Integer> colors = source.roots().entries().stream()
                .map(entry -> roots.find(entry.id()).orElse(entry).rgb()).toList();
        return coloring.withPartColors(colors).createColoring(source.definition());
    }

    /** Whether all pictures look the same with both. Moving a root does not change any color. */
    boolean looksLike(SceneColoring other) {
        return coloring.equals(other.coloring) && roots.colorsById().equals(other.roots.colorsById());
    }
}

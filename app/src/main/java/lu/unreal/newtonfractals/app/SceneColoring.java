package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.coloring.Coloring;
import lu.unreal.newtonfractals.engine.TileColoring;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The colors of the scene: the color model with its settings, and the colors of the parts.
 *
 * @param coloring without colors for the parts
 * @param parts    colors as 0xRRGGBB by the id of the part
 */
record SceneColoring(Coloring coloring, Map<Integer, Integer> parts) implements PictureColoring {

    SceneColoring(Coloring coloring, List<? extends ColoredPart> parts) {
        this(coloring, parts.stream().collect(Collectors.toUnmodifiableMap(ColoredPart::id, ColoredPart::rgb)));
    }

    /**
     * Finds the color of each part by its identity, because parts may have been added, removed or reordered since the
     * picture was calculated. Parts that no longer exist keep their last color. The parameters are those of the picture, not
     * those of the scene now.
     */
    @Override
    public TileColoring forPicture(PictureSource source) {
        List<Integer> colors = source.parts().stream().map(part -> parts.getOrDefault(part.id(), part.rgb())).toList();
        return coloring.withPartColors(colors).createColoring(source.definition());
    }

    @Override
    public boolean fits(PictureSource source) {
        return coloring.models().equals(source.definition().fractal().colorModels());
    }
}

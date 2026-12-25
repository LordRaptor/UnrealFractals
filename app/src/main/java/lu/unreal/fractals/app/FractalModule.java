package lu.unreal.fractals.app;

import lu.unreal.fractals.fractal.Fractal;
import lu.unreal.fractals.fractal.FractalDefinition;

import java.util.List;

/**
 * Everything the app has to know about one kind of fractal. What it calculates and how it is colored is described by its
 * {@link Fractal}; this adds what the user edits, and the controls for it.
 */
interface FractalModule {

    double WORTH_KEEPING_ZOOM = 10;

    /** For the user, to choose the fractal. */
    String displayName();

    /** What its contents can be calculated as, one for each side. Scenes and renders of these can be opened. */
    List<Fractal<?>> fractals();

    /** For the user, to choose between the {@link #fractals}. Empty if there is only one. */
    default List<String> sideNames() {
        return List.of();
    }

    /** For a new scene. */
    FractalContent start();

    /**
     * The content of a scene or a render.
     *
     * @param definition of one of the {@link #fractals}
     * @param partColors a color for each part, or an empty list for the default colors
     */
    FractalContent read(FractalDefinition<?> definition, List<Integer> partColors);

    /**
     * Whether a scene that was never saved is worth a question before it is lost, although only the view, the quality or the
     * size of the image was changed. Other changes always are.
     *
     * @param before as it was at the start
     */
    default boolean isViewWorthKeeping(SceneState before, SceneState now) {
        return false;
    }

    /**
     * For {@link #isViewWorthKeeping} of a fractal in which finding a place is work, on either side: a zoom of 10, or another
     * iteration limit. A first look around is not worth a question.
     */
    default boolean wasAPlaceFound(SceneState before, SceneState now) {
        return fractals().stream().anyMatch(side -> wasAPlaceFoundOn(side, before, now));
    }

    /** The same for only one of the sides. */
    static boolean wasAPlaceFoundOn(Fractal<?> fractal, SceneState sceneBefore, SceneState sceneNow) {
        SceneState.Side before = sceneBefore.side(fractal);
        SceneState.Side now = sceneNow.side(fractal);
        boolean zoomed = !now.viewport().equals(before.viewport())
                && now.viewport().height() * WORTH_KEEPING_ZOOM <= fractal.startViewport().height();
        return zoomed || now.previewQuality().iterationLimit() != before.previewQuality().iterationLimit()
                || now.finalQuality().iterationLimit() != before.finalQuality().iterationLimit();
    }

    /**
     * Called once per window, when a content of this module is shown for the first time. The controls are kept while another
     * fractal is shown. They may go on following the model, but must read the content from {@link ExplorerModel#stateOf},
     * because that of {@link ExplorerModel#content} can then be of another module.
     */
    FractalControls createControls(ExplorerModel model, UserSettings settings);
}

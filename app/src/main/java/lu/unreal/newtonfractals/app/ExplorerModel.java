package lu.unreal.newtonfractals.app;

import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Rectangle2D;
import lu.unreal.newtonfractals.coloring.ColorModel;
import lu.unreal.newtonfractals.coloring.Coloring;
import lu.unreal.newtonfractals.coloring.Setting;
import lu.unreal.newtonfractals.engine.PreviewRequest;
import lu.unreal.newtonfractals.engine.TileKernel;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.newton.NewtonFormula;
import lu.unreal.newtonfractals.fractal.newton.NewtonFractal;
import lu.unreal.newtonfractals.fractal.newton.NewtonParameters;
import lu.unreal.newtonfractals.fractal.newton.Root;
import lu.unreal.newtonfractals.scene.FractalScene;
import lu.unreal.newtonfractals.scene.FrameShape;
import lu.unreal.newtonfractals.scene.ImageSize;
import lu.unreal.newtonfractals.scene.Quality;

import java.time.Duration;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.random.RandomGenerator;

/**
 * Everything the user can change, and the rules for changing it. The views show these properties and call these methods;
 * they never keep a state of their own.
 *
 * <p>The scene is one immutable {@link SceneState}. Changes to its {@link Design} can be undone. By default each is a step
 * of its own; see {@link #beginGesture} and {@link #edit} for changes that belong together.
 *
 * <p>Needs no window. Use it on one thread only, which is the JavaFX thread in the app.
 */
final class ExplorerModel {

    /** Turning the wheel again after a longer pause is a new step for undo. */
    static final Duration WHEEL_PAUSE = Duration.ofMillis(700);
    private static final Object WHEEL = "wheel";

    /** Distance between a new root and the others, on the canvas. */
    private static final double FREE_SPACE = 40;
    /** After this many random places without enough distance to the others, there is probably no space. */
    private static final int MAX_TRIES = 200;

    /** Why something could not be changed as asked, or is shown less precisely than it should be. */
    enum Limit {
        NONE, PRECISION, RANGE, ROOTS
    }

    private final LongSupplier nanoTime;
    private final ReadOnlyObjectWrapper<SceneState> state;
    private final ReadOnlyObjectWrapper<CanvasGeometry> geometry;
    private final ReadOnlyObjectWrapper<Limit> limit = new ReadOnlyObjectWrapper<>(Limit.NONE);
    private final ReadOnlyObjectWrapper<PreviewRequest> previewRequest = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyObjectWrapper<SceneColoring> sceneColoring = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyIntegerWrapper selectedRoot = new ReadOnlyIntegerWrapper(RootList.NONE);
    private final BooleanProperty handlesVisible = new SimpleBooleanProperty(true);
    private boolean exportFrameShown;

    private History<Design> history;
    private final ReadOnlyBooleanWrapper canUndo = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper canRedo = new ReadOnlyBooleanWrapper();
    /** The drag in progress, or null. */
    private Object gesture;
    private final ReadOnlyBooleanWrapper gestureActive = new ReadOnlyBooleanWrapper();
    /** The field whose input is being applied, or null. */
    private Object editor;
    private long lastWheelTime;

    // What the kernel was made for. Moving the viewport does not need a new one.
    private NewtonFormula formula;
    private int iterationLimit;
    private List<Integer> rootIds;
    private TileKernel kernel;

    ExplorerModel() {
        this(SceneState.START_ROOTS);
    }

    ExplorerModel(List<Root> roots) {
        this(roots, System::nanoTime);
    }

    ExplorerModel(List<Root> roots, LongSupplier nanoTime) {
        this.nanoTime = nanoTime;
        SceneState start = SceneState.startingWith(roots);
        state = new ReadOnlyObjectWrapper<>(start);
        geometry = new ReadOnlyObjectWrapper<>(
                new CanvasGeometry(start.design().viewport(), start.aspectRatio(), 1200, 800, 1));
        history = new History<>(start.design());
        show(start);
    }

    // What the views show

    ReadOnlyObjectProperty<SceneState> stateProperty() {
        return state.getReadOnlyProperty();
    }

    SceneState state() {
        return state.get();
    }

    RootList roots() {
        return state().design().roots();
    }

    Factor factor() {
        return state().design().factor();
    }

    /** The viewport together with its place on the screen. */
    ReadOnlyObjectProperty<CanvasGeometry> geometryProperty() {
        return geometry.getReadOnlyProperty();
    }

    CanvasGeometry geometry() {
        return geometry.get();
    }

    Viewport viewport() {
        return state().design().viewport();
    }

    ReadOnlyObjectProperty<Limit> limitProperty() {
        return limit.getReadOnlyProperty();
    }

    /** What the preview should calculate now. Does not change with the colors. */
    ReadOnlyObjectProperty<PreviewRequest> previewRequestProperty() {
        return previewRequest.getReadOnlyProperty();
    }

    /** How the preview should color what it calculates. Changes only if that makes a difference. */
    ReadOnlyObjectProperty<SceneColoring> sceneColoringProperty() {
        return sceneColoring.getReadOnlyProperty();
    }

    SceneColoring sceneColoring() {
        return sceneColoring.get();
    }

    /** The color model and the settings of all models. */
    Coloring coloring() {
        return state().design().coloring();
    }

    /** The id of the selected root, or {@link RootList#NONE}. */
    ReadOnlyIntegerProperty selectedRootProperty() {
        return selectedRoot.getReadOnlyProperty();
    }

    int selectedRoot() {
        return selectedRoot.get();
    }

    /** Whether the roots are marked in the preview. Not part of the scene. */
    BooleanProperty handlesVisibleProperty() {
        return handlesVisible;
    }

    ReadOnlyBooleanProperty canUndoProperty() {
        return canUndo.getReadOnlyProperty();
    }

    ReadOnlyBooleanProperty canRedoProperty() {
        return canRedo.getReadOnlyProperty();
    }

    // Undo and redo

    /**
     * Whether a drag is in progress. It can also end without the mouse button being released, so whoever keeps a state for
     * a drag has to give it up when this becomes false.
     */
    ReadOnlyBooleanProperty gestureProperty() {
        return gestureActive.getReadOnlyProperty();
    }

    /** Everything until {@link #endGesture} is one step for undo. Call it when a drag begins. */
    void beginGesture() {
        endGesture(); // in case the end of the last one was lost
        finishStep();
        gesture = new Object();
        gestureActive.set(true);
    }

    /** Does nothing if there is no gesture. */
    void endGesture() {
        if (gesture != null) {
            gesture = null;
            finishStep();
            gestureActive.set(false);
        }
    }

    /**
     * Applies input from a field. While the same field keeps changing the scene, this is one step for undo, until
     * {@link #finishStep}.
     */
    boolean edit(Object field, BooleanSupplier change) {
        editor = field;
        try {
            return change.getAsBoolean();
        } finally {
            editor = null;
        }
    }

    /** The next change is a new step for undo. Has no effect during a drag. */
    void finishStep() {
        if (gesture == null) {
            history.finishStep();
            historyChanged();
        }
    }

    /** Input in a field has ended and shows the value in the model again, so a refused one is no longer a problem. */
    void finishInput() {
        finishStep();
        updateLimit();
    }

    /** Does nothing during a drag, which would continue with what was just undone. */
    void undo() {
        if (gesture == null && history.undo()) {
            show(state().withDesign(history.current()));
        }
    }

    void redo() {
        if (gesture == null && history.redo()) {
            show(state().withDesign(history.current()));
        }
    }

    // Scenes

    /** Replaces the whole scene. This cannot be undone. */
    void load(SceneState scene) {
        endGesture();
        selectedRoot.set(RootList.NONE);
        history = new History<>(scene.design());
        show(scene);
    }

    // Roots and A

    void selectRoot(int id) {
        selectedRoot.set(roots().find(id).isPresent() ? id : RootList.NONE);
    }

    /**
     * Adds and selects a root.
     *
     * @return whether that was possible; the {@link #limitProperty} says why not
     */
    boolean addRoot(Root position) {
        if (roots().isFull()) {
            return refuse(Limit.ROOTS);
        }
        if (!NewtonFormula.isAllowed(position.re(), position.im())) {
            return refuse(Limit.RANGE);
        }
        changeDesign(state().design().withRoots(roots().add(position)));
        selectRoot(roots().entries().getLast().id());
        return true;
    }

    /** Adds a root in the middle of the view, or near it if there are others. */
    boolean addRootInView() {
        CanvasGeometry now = geometry();
        double x = now.width() / 2;
        double y = now.height() / 2;
        for (int i = 1; i < 1000 && !isFree(x, y, roots()); i++) { // along a spiral
            double distance = 0.5 * FREE_SPACE * Math.sqrt(i);
            x = now.width() / 2 + distance * Math.cos(i * 2.4);
            y = now.height() / 2 + distance * Math.sin(i * 2.4);
        }
        return addRoot(now.point(x, y));
    }

    /**
     * Adds roots at random places in the frame, not close to others as long as there is space. This is one step for undo.
     *
     * @return whether any could be added; the {@link #limitProperty} says why not all
     */
    boolean addRandomRoots(int count, RandomGenerator random) {
        Rectangle2D frame = geometry().frame();
        RootList longer = roots();
        for (int i = 0; i < count && !longer.isFull(); i++) {
            Root position = randomPosition(frame, random);
            for (int tries = 1; tries < MAX_TRIES && !isFree(position, longer); tries++) {
                position = randomPosition(frame, random);
            }
            if (!NewtonFormula.isAllowed(position.re(), position.im())) {
                return refuse(Limit.RANGE);
            }
            longer = longer.add(position);
        }
        int added = longer.entries().size() - roots().entries().size();
        changeDesign(state().design().withRoots(longer));
        if (added < count) {
            refuse(Limit.ROOTS);
        }
        return added > 0;
    }

    private Root randomPosition(Rectangle2D frame, RandomGenerator random) {
        return geometry().point(frame.getMinX() + random.nextDouble() * frame.getWidth(),
                frame.getMinY() + random.nextDouble() * frame.getHeight());
    }

    private boolean isFree(Root position, RootList others) {
        return isFree(geometry().x(position.re()), geometry().y(position.im()), others);
    }

    private boolean isFree(double x, double y, RootList others) {
        return others.positions().stream()
                .allMatch(root -> Math.hypot(geometry().x(root.re()) - x, geometry().y(root.im()) - y) >= FREE_SPACE);
    }

    boolean moveRoot(int id, double re, double im) {
        if (roots().find(id).isEmpty()) {
            return false;
        }
        if (!NewtonFormula.isAllowed(re, im)) {
            return refuse(Limit.RANGE);
        }
        changeDesign(state().design().withRoots(roots().change(id, entry -> entry.withPosition(new Root(re, im)))));
        return true;
    }

    /** @param rgb 0xRRGGBB */
    void setRootColor(int id, int rgb) {
        changeDesign(state().design().withRoots(roots().change(id, entry -> entry.withColor(rgb))));
    }

    void removeRoot(int id) {
        changeDesign(state().design().withRoots(roots().remove(id)));
    }

    boolean setFactor(double re, double im) {
        if (!NewtonFormula.isAllowed(re, im)) {
            return refuse(Limit.RANGE);
        }
        changeDesign(state().design().withFactor(new Factor(re, im)));
        return true;
    }

    // Colors

    /** Uses another color model with the settings it had before. */
    void setColorModel(ColorModel colorModel) {
        changeDesign(state().design().withColoring(coloring().withModel(colorModel)));
    }

    /** @return whether the value is allowed */
    <T> boolean setColorSetting(ColorModel colorModel, Setting<T> setting, T value) {
        if (!setting.allows(value)) {
            return false;
        }
        changeDesign(state().design().withColoring(coloring().with(colorModel, setting, value)));
        return true;
    }

    /** Resets the settings of the color model in use. The colors of the roots stay. */
    void resetColorSettings() {
        changeDesign(state().design().withColoring(coloring().withDefaults(coloring().model())));
    }

    // Viewport

    /**
     * Magnifies by the factor (below 1 zooms out) while the point at this place on the canvas stays there. Meant for the
     * mouse wheel: calls without a longer pause in between are one step for undo.
     */
    boolean zoomAt(double x, double y, double factor) {
        Viewport old = viewport();
        double height = old.height() / factor;
        if (!(height >= FractalScene.MIN_VIEWPORT_HEIGHT && height <= FractalScene.MAX_VIEWPORT_VALUE)) {
            return refuse(Limit.RANGE);
        }
        long now = nanoTime.getAsLong();
        if (now - lastWheelTime > WHEEL_PAUSE.toNanos()) {
            finishStep();
        }
        lastWheelTime = now;
        return edit(WHEEL, () -> setViewport(old.zoomAt(geometry().re(x), geometry().im(y), factor)));
    }

    /** Moves the picture by a distance on the canvas. */
    boolean pan(double dx, double dy) {
        double units = geometry().unitsPerPixel() * geometry().scale();
        return setViewport(viewport().pan(-dx * units, dy * units));
    }

    /** Zooms to the rectangle between two opposite corners on the canvas. Ignores a rectangle without any size. */
    boolean zoomToRectangle(double x1, double y1, double x2, double y2) {
        return (x1 != x2 || y1 != y2) && setViewport(geometry().zoomTo(x1, y1, x2, y2));
    }

    void resetViewport() {
        setViewport(Viewport.DEFAULT);
    }

    /**
     * Shows this part of the plane, unless it is beyond a limit. The {@link #limitProperty} then says which.
     *
     * @return whether the viewport was accepted
     */
    boolean setViewport(Viewport viewport) {
        if (!FractalScene.isInRange(viewport)) {
            return refuse(Limit.RANGE);
        }
        // A larger window or more samples can leave the current viewport beyond the limit. Moving around and zooming out
        // must still work then.
        boolean deeper = viewport.height() < viewport().height();
        if (!isPrecise(geometry().withViewport(viewport)) && (deeper || isPrecise(geometry()))) {
            return refuse(Limit.PRECISION);
        }
        changeDesign(state().design().withViewport(viewport));
        return true;
    }

    /** Tells the model the size of the canvas. Keeps the center and height of the viewport. */
    void setCanvas(double width, double height, double scale) {
        geometry.set(geometry().withCanvas(width, height, scale));
        updateRequest();
    }

    /** Shows the frame of the final image, whatever shape the scene has. Not part of the scene. */
    void showExportFrame(boolean shown) {
        exportFrameShown = shown;
        show(state());
    }

    /** Width divided by height of the view, without the frame of the final image. */
    double viewRatio() {
        return state().aspectRatio().orWindow(geometry().width() / geometry().height());
    }

    private AspectRatio shownAspectRatio(SceneState scene) {
        return exportFrameShown ? AspectRatio.of(scene.outputSize().width(), scene.outputSize().height())
                : scene.aspectRatio();
    }

    // Settings that undo does not cover

    /** Keeps the center and height of the viewport. */
    void setFrameShape(FrameShape shape) {
        show(state().withFrameShape(shape));
    }

    boolean setEpsilon(double epsilon) {
        if (!(epsilon >= NewtonParameters.MIN_EPSILON && epsilon <= NewtonParameters.MAX_EPSILON)) {
            return false;
        }
        show(state().withEpsilon(epsilon));
        return true;
    }

    void setPreviewQuality(Quality quality) {
        show(state().withPreviewQuality(quality));
    }

    void setPreviewAtFinalQuality(boolean value) {
        show(state().withPreviewAtFinalQuality(value));
    }

    void setFinalQuality(Quality quality) {
        show(state().withFinalQuality(quality));
    }

    void setOutputSize(ImageSize size) {
        show(state().withOutputSize(size));
    }

    private boolean refuse(Limit reason) {
        limit.set(reason);
        return false;
    }

    private boolean isPrecise(CanvasGeometry candidate) {
        return candidate.isPrecise(state().shownQuality().supersampling());
    }

    private void changeDesign(Design design) {
        history.change(design, gesture != null ? gesture : editor);
        show(state().withDesign(history.current()));
    }

    private void show(SceneState next) {
        updateKernel(next);
        state.set(next);
        geometry.set(geometry().withViewport(next.design().viewport()).withAspectRatio(shownAspectRatio(next)));
        SceneColoring newColoring = next.sceneColoring();
        if (sceneColoring() == null || !newColoring.looksLike(sceneColoring())) {
            sceneColoring.set(newColoring);
        }
        selectRoot(selectedRoot());
        historyChanged();
        updateRequest();
    }

    private void historyChanged() {
        canUndo.set(history.canUndo());
        canRedo.set(history.canRedo());
    }

    private void updateKernel(SceneState next) {
        NewtonFormula newFormula = next.formula();
        int newLimit = next.shownQuality().iterationLimit();
        // The same positions can belong to other roots after opening a scene. A kernel always stands for the same roots.
        List<Integer> newIds = next.design().roots().ids();
        if (newIds.equals(rootIds) && newLimit == iterationLimit && newFormula.equals(formula)) {
            return;
        }
        formula = newFormula;
        iterationLimit = newLimit;
        kernel = NewtonFractal.INSTANCE.createKernel(newFormula, newLimit);
        rootIds = newIds;
    }

    private void updateLimit() {
        limit.set(isPrecise(geometry()) ? Limit.NONE : Limit.PRECISION);
    }

    private void updateRequest() {
        CanvasGeometry current = geometry();
        updateLimit();
        previewRequest.set(new PreviewRequest(kernel, current.canvasViewport(), current.pixelWidth(),
                current.pixelHeight(), state().shownQuality().supersampling(), iterationLimit));
    }
}

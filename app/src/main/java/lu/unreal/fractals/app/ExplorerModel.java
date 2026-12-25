package lu.unreal.fractals.app;

import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import lu.unreal.fractals.coloring.ColorModel;
import lu.unreal.fractals.coloring.Coloring;
import lu.unreal.fractals.coloring.Setting;
import lu.unreal.fractals.coloring.SettingValues;
import lu.unreal.fractals.engine.PreviewRequest;
import lu.unreal.fractals.engine.TileKernel;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.FractalDefinition;
import lu.unreal.fractals.scene.FractalScene;
import lu.unreal.fractals.scene.FrameShape;
import lu.unreal.fractals.scene.ImageSize;
import lu.unreal.fractals.scene.Quality;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Everything the user can change, and the rules for changing it. The views show these properties and call these methods;
 * they never keep a state of their own.
 *
 * <p>The scene is one immutable {@link SceneState}. Changes to its {@link Design} can be undone. By default each is a step
 * of its own; see {@link #beginGesture} and {@link #edit} for changes that belong together.
 *
 * <p>Nothing here knows a certain fractal. What is special about one is in its {@link FractalModule}, which changes the
 * scene with {@link #changeContent}.
 *
 * <p>Needs no window. Use it on one thread only, which is the JavaFX thread in the app.
 */
final class ExplorerModel {

    /** Turning the wheel again after a longer pause is a new step for undo. */
    static final Duration WHEEL_PAUSE = Duration.ofMillis(700);
    private static final Object WHEEL = "wheel";

    /**
     * Why something could not be changed as asked, or is shown less precisely than it should be.
     *
     * @param message for the user
     */
    record Limit(String message) {

        static final Limit NONE = new Limit("");
        static final Limit PRECISION =
                new Limit("Zoom limit reached: the numbers are not precise enough");
        static final Limit RANGE = new Limit("That is outside the range that can be used");
    }

    /**
     * What undo goes back to.
     *
     * @param passed what was last passed from one fractal to another, see {@link FractalContent#shared}, or null. If this were not
     *               undone together with the design, a fractal could seem to have only a copy of what is its own
     */
    private record Step(Design design, Object passed) {
    }

    private final FractalModules modules;
    private final LongSupplier nanoTime;
    private final ReadOnlyObjectWrapper<SceneState> state;
    private final ReadOnlyObjectWrapper<CanvasGeometry> geometry;
    private final ReadOnlyObjectWrapper<Limit> limit = new ReadOnlyObjectWrapper<>(Limit.NONE);
    private final ReadOnlyObjectWrapper<PreviewRequest> previewRequest = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyObjectWrapper<SceneColoring> sceneColoring = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyIntegerWrapper selectedPart = new ReadOnlyIntegerWrapper(ColoredPart.NONE);
    private final ReadOnlyIntegerWrapper loadCount = new ReadOnlyIntegerWrapper();
    private final BooleanProperty handlesVisible = new SimpleBooleanProperty(true);
    private boolean exportFrameShown;

    /** How each fractal was when it was last shown, also the one shown now. Those that were never shown are missing. */
    private final Map<FractalModule, SceneState> remembered = new HashMap<>();
    private final History<Step> history;
    /** Whether a fractal has something that must not be replaced by what comes along from another one. */
    private Predicate<FractalModule> ownWork = remembered::containsKey;
    /** Whether another fractal is shown than in the current step, see {@link #visit}. Never during a trial. */
    private boolean visiting;
    private final ReadOnlyBooleanWrapper canUndo = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper canRedo = new ReadOnlyBooleanWrapper();
    /**
     * What is shown instead of the content in the history until it is applied or cancelled, or null. It differs from that in more
     * than the view.
     */
    private FractalContent trial;
    private final ReadOnlyBooleanWrapper trialActive = new ReadOnlyBooleanWrapper();
    /** The drag in progress, or null. */
    private Object gesture;
    private final ReadOnlyBooleanWrapper gestureActive = new ReadOnlyBooleanWrapper();
    /** The field whose input is being applied, or null. */
    private Object editor;
    private long lastWheelTime;

    // What the kernel was made for. Moving the viewport does not need a new one.
    private FractalDefinition<?> definition;
    private int iterationLimit;
    private List<Integer> partIds;
    private TileKernel kernel;

    ExplorerModel() {
        this(FractalModules.OF_THE_APP, FractalModules.OF_THE_APP.start(), System::nanoTime);
    }

    /** @param content what to start with, of one of the modules */
    ExplorerModel(FractalModules modules, FractalContent content, LongSupplier nanoTime) {
        this.modules = modules;
        this.nanoTime = nanoTime;
        SceneState start = SceneState.startingWith(content);
        state = new ReadOnlyObjectWrapper<>(start);
        geometry = new ReadOnlyObjectWrapper<>(
                new CanvasGeometry(start.design().viewport(), start.aspectRatio(), 1200, 800, 1));
        history = new History<>(new Step(start.design(), null));
        show(start);
    }

    FractalModules modules() {
        return modules;
    }

    // What the views show

    ReadOnlyObjectProperty<SceneState> stateProperty() {
        return state.getReadOnlyProperty();
    }

    SceneState state() {
        return state.get();
    }

    /** The kind of fractal being shown. */
    FractalModule module() {
        return modules.of(state().definition());
    }

    /**
     * The scene of any fractal: as it is now, or as it was when another one was chosen. Controls of a fractal read this,
     * because they stay connected to this model while another fractal is shown.
     */
    SceneState stateOf(FractalModule module) {
        SceneState last = remembered.get(module);
        return last != null ? last : SceneState.startingWith(module.start());
    }

    /** The fractals that were shown until now, in the order of the chooser. */
    List<FractalModule> shownModules() {
        return modules.all().stream().filter(remembered::containsKey).toList();
    }

    /** The fractal with its parameters. Only its module knows more about it. */
    FractalContent content() {
        return state().design().content();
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

    /** What this fractal looks like from the start, which is also what a zoom of 1 stands for. */
    Viewport startViewport() {
        return state().definition().fractal().startViewport();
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

    /** The settings of any color model: those of this fractal, or of another one that has this model. */
    SettingValues colorSettings(ColorModel colorModel) {
        return Stream.concat(Stream.of(state()), remembered.values().stream()).map(scene -> scene.design().coloring())
                .filter(coloring -> coloring.models().contains(colorModel)).findFirst()
                .map(coloring -> coloring.values(colorModel)).orElseGet(() -> SettingValues.defaults(colorModel));
    }

    /** The color model and the settings of all models. */
    Coloring coloring() {
        return state().design().coloring();
    }

    /** The id of the selected part of the content, or {@link ColoredPart#NONE}. Not part of the scene. */
    ReadOnlyIntegerProperty selectedPartProperty() {
        return selectedPart.getReadOnlyProperty();
    }

    int selectedPart() {
        return selectedPart.get();
    }

    /** Whether the handles are shown in the preview. Not part of the scene. */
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

    // Trials

    /** Whether the content being shown is only a trial. Its end can have any reason, see {@link #tryContent}. */
    ReadOnlyBooleanProperty trialProperty() {
        return trialActive.getReadOnlyProperty();
    }

    /** What {@link #cancelTrial} goes back to. The same as {@link #content} if there is no trial. */
    FractalContent contentWithoutTrial() {
        return trial == null ? content() : history.current().design().content();
    }

    /**
     * Shows a content without making it a step for undo, instead of the one from an earlier call. What only changes the view or
     * the coloring can go on, and stays after {@link #cancelTrial}. Everything else that changes the content or the fractal
     * applies the trial first, here in this class. Whoever needs the scene for something else calls {@link #applyTrial}.
     *
     * @param content is shown with the present view. As with {@link #changeContent}, nothing happens while another fractal is shown
     */
    void tryContent(FractalContent content) {
        if (modules.of(content.definition()).equals(module())) {
            endVisit();
            trial = content.withViewOf(content());
            show(state().withDesign(shownDesign()));
            trialActive.set(true);
        }
    }

    /** Makes the trial a step for undo, unless it changed nothing. Does nothing if there is none. */
    void applyTrial() {
        if (trial != null) {
            Step applied = new Step(shownDesign(), history.current().passed());
            trial = null;
            history.change(applied, null);
            historyChanged();
            updateLimit(); // what was refused is not wanted any more
            trialActive.set(false);
        }
    }

    /** Goes back to the content from before the trial. Does nothing if there is none. */
    void cancelTrial() {
        if (trial != null) {
            endGesture(); // it can have begun with something that is gone now
            trial = null;
            show(state().withDesign(shownDesign()));
            trialActive.set(false);
        }
    }

    /** That of the current step, with the content of the trial if there is one. */
    private Design shownDesign() {
        Design design = history.current().design();
        return trial == null ? design : design.withContent(trial);
    }

    /** Does nothing during a drag, which would continue with what was just undone. During a trial, only that is cancelled. */
    void undo() {
        if (gesture == null && trial != null) {
            cancelTrial();
            return;
        }
        FractalModule before = moduleOf(history.current());
        if (gesture == null && history.undo()) {
            if (!isOf(before, history.current())) {
                // It can have taken something over from the fractal that comes back, which is also undone.
                history.findLast(step -> isOf(before, step))
                        .ifPresent(step -> remembered.put(before, stateOf(before).withDesign(step.design())));
            }
            showCurrentDesign();
        }
    }

    /** Does nothing during a trial, which is not the state that would continue. */
    void redo() {
        if (gesture == null && trial == null && history.redo()) {
            showCurrentDesign();
        }
    }

    /** If it is of another fractal than the one shown, everything that undo does not cover is as it was left there. */
    private void showCurrentDesign() {
        visiting = false;
        Design design = history.current().design();
        show(stateOf(moduleOf(history.current())).withDesign(design));
    }

    private FractalModule moduleOf(Step step) {
        return modules.of(step.design().content().definition());
    }

    private boolean isOf(FractalModule module, Step step) {
        return moduleOf(step).equals(module);
    }

    // Scenes

    /**
     * Replaces the whole scene of one fractal, and shows it. This cannot be undone, and the older steps of this fractal are
     * forgotten, because they belong to another scene. Those of other fractals stay. Nothing in this scene was passed on by another
     * fractal, so from now on none is taken for a copy, not even after undo.
     */
    void load(SceneState scene) {
        endGesture();
        applyTrial();
        selectedPart.set(ColoredPart.NONE);
        FractalModule module = modules.of(scene.definition());
        history.replace(new Step(scene.design(), null), step -> isOf(module, step));
        history.updateAll(step -> new Step(step.design(), null));
        visiting = false;
        loadCount.set(loadCount.get() + 1);
        show(scene);
    }

    /** Changes with every {@link #load}, even if the new scene is equal to the old one. Undo and redo do not change it. */
    ReadOnlyIntegerProperty loadCountProperty() {
        return loadCount.getReadOnlyProperty();
    }

    // The fractal

    /** @param ownWork whether a fractal has something that must not be replaced by what comes along from another one */
    void setOwnWork(Predicate<FractalModule> ownWork) {
        this.ownWork = ownWork;
    }

    /**
     * Shows another fractal as it was left. What the one shown now shares goes along, see {@link FractalContent#shared}, but only
     * if it replaces nothing of its own: what the other fractal has is still what was last passed between them, or it has no work
     * at all. This can be undone.
     *
     * @param start what it begins with if it was not shown yet. Only then it takes over the size and the shape of the image
     */
    void chooseFractal(FractalModule module, SceneState start) {
        if (module.equals(module())) {
            return;
        }
        endGesture();
        endVisit();
        SceneState next = remembered.containsKey(module) ? remembered.get(module)
                : start.withFrameShape(state().frameShape()).withOutputSize(state().outputSize());
        FractalContent target = next.design().content();
        Object passed = history.current().passed();
        if (content().shared() != null && target.shared() != null) {
            boolean isContinued = target.shared().equals(passed);
            if (isContinued || !ownWork.test(module)) {
                next = next.withDesign(next.design().withContent(target.takeOver(content(), isContinued)));
                passed = content().shared();
            }
        }
        applyTrial();
        history.change(new Step(next.design(), passed), null);
        show(next);
    }

    /**
     * Shows a fractal exactly as it was left, for a question about it. This is no step: undo and redo go on from where they were,
     * whatever is shown. Only a change that is made here makes it one, before that of the change.
     */
    void visit(FractalModule module) {
        endGesture();
        applyTrial();
        if (!module.equals(module())) {
            visiting = !isOf(module, history.current());
            show(stateOf(module));
        }
    }

    /** From now on, the fractal being shown is what undo and redo are about. */
    private void endVisit() {
        if (visiting) {
            visiting = false;
            history.change(new Step(state().design(), history.current().passed()), null);
            historyChanged();
        }
    }

    /**
     * For the module of the fractal, whose rules it has to follow. Does nothing while another fractal is shown, so that no
     * control that is not visible any more can bring this one back.
     */
    void changeContent(FractalContent content) {
        if (modules.of(content.definition()).equals(module())) {
            changeDesign(state().design().withContent(content));
        }
    }

    /**
     * Shows the other side of a fractal, as it was left. Together with the change of the content, this is one step for undo.
     *
     * @param content has two sides, and does not need to be the one being shown. As with {@link #changeContent}, it is for
     *                the module, and nothing happens while another fractal is shown
     */
    void showOtherSide(FractalContent content) {
        if (!modules.of(content.definition()).equals(module())) {
            return;
        }
        endGesture();
        applyTrial();
        changeDesign(new Design(content.linkedTo(selectedPart()).turned(viewport()), content.otherSide().viewport(), coloring()));
    }

    /** @param id of a part of the content; usually selects nothing if there is no such part, see {@link FractalContent#selectable} */
    void selectPart(int id) {
        selectedPart.set(content().selectable(id));
    }

    // Colors

    /** Uses another color model with the settings it had before. */
    void setColorModel(ColorModel colorModel) {
        changeDesign(state().design().withColoring(coloring().withModel(colorModel)));
    }

    /** @return whether the value is allowed, and the color model is one of the fractal being shown */
    <T> boolean setColorSetting(ColorModel colorModel, Setting<T> setting, T value) {
        if (!setting.allows(value) || !coloring().models().contains(colorModel)) {
            return false;
        }
        changeDesign(state().design().withColoring(coloring().with(colorModel, setting, value)));
        return true;
    }

    /** Resets the settings of the color model in use. The colors of the parts stay. */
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
        return turnWheel(WHEEL, () -> setViewport(old.zoomAt(geometry().re(x), geometry().im(y), factor)));
    }

    /** Applies a turn of the wheel. Without a longer pause in between, those over the same place are one step for undo. */
    boolean turnWheel(Object place, BooleanSupplier change) {
        long now = nanoTime.getAsLong();
        if (now - lastWheelTime > WHEEL_PAUSE.toNanos()) {
            finishStep();
        }
        lastWheelTime = now;
        return edit(place, change);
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
        setViewport(startViewport());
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

    /** Tells the user why a change was not made, until the next one. Returns false. */
    boolean refuse(Limit reason) {
        limit.set(reason);
        return false;
    }

    private boolean isPrecise(CanvasGeometry candidate) {
        return candidate.isPrecise(state().shownQuality().supersampling());
    }

    private void changeDesign(Design design) {
        if (visiting && design.equals(state().design())) {
            return;
        }
        endVisit();
        if (trial != null && !design.content().differsOnlyInView(trial)) {
            applyTrial();
        }
        Design step = design;
        if (trial != null) {
            trial = design.content();
            step = design.withContent(contentWithoutTrial().withViewOf(trial));
        }
        history.change(new Step(step, history.current().passed()), gesture != null ? gesture : editor);
        show(state().withDesign(shownDesign()));
    }

    private void show(SceneState next) {
        FractalModule module = modules.of(next.definition());
        if (!module.equals(module())) {
            selectedPart.set(ColoredPart.NONE); // the parts of another fractal can have the same ids
        }
        updateKernel(next);
        remembered.put(module, next);
        state.set(next);
        geometry.set(geometry().withViewport(next.design().viewport()).withAspectRatio(shownAspectRatio(next)));
        SceneColoring newColoring = next.sceneColoring();
        if (!newColoring.equals(sceneColoring())) {
            sceneColoring.set(newColoring);
        }
        selectPart(selectedPart()); // it may be gone
        historyChanged();
        updateRequest();
    }

    private void historyChanged() {
        canUndo.set(trial != null || history.canUndo());
        canRedo.set(trial == null && history.canRedo());
    }

    private void updateKernel(SceneState next) {
        FractalDefinition<?> newDefinition = next.definition();
        int newLimit = next.shownQuality().iterationLimit();
        // The same parameters can belong to other parts after opening a scene. A kernel always stands for the same parts.
        List<Integer> newIds = next.design().content().parts().stream().<Integer>map(ColoredPart::id).toList();
        if (newIds.equals(partIds) && newLimit == iterationLimit && newDefinition.equals(definition)) {
            return;
        }
        definition = newDefinition;
        iterationLimit = newLimit;
        kernel = newDefinition.createKernel(newLimit);
        partIds = newIds;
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

package lu.unreal.newtonfractals.app;

import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import lu.unreal.newtonfractals.coloring.Coloring;
import lu.unreal.newtonfractals.json.FileFormatException;
import lu.unreal.newtonfractals.scene.SceneCodec;
import lu.unreal.newtonfractals.storage.RenderSettings;

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The scene as a file: new, open, save, and the question about unsaved changes. A file contains one fractal, and every fractal
 * has a file of its own here. Otherwise saving would replace a scene of one fractal with that of another.
 */
final class SceneDocument {

    static final String APP_NAME = "Fractal Explorer";
    private static final String UNTITLED = "Untitled";

    private final SceneCodec codec;
    private final ExplorerModel model;
    private final Dialogs dialogs;
    private final UserSettings settings;
    private final ReadOnlyStringWrapper title = new ReadOnlyStringWrapper(APP_NAME);
    /** For every fractal that was shown until now. */
    private final Map<FractalModule, Saved> savedOfAll = new HashMap<>();

    /**
     * @param file  null if the scene was neither opened nor saved yet
     * @param scene as it is in the file, or as it was at the start
     */
    private record Saved(Path file, SceneState scene) {
    }

    SceneDocument(ExplorerModel model, Dialogs dialogs, UserSettings settings) {
        this.model = model;
        this.dialogs = dialogs;
        this.settings = settings;
        codec = new SceneCodec(model.modules().fractals());
        model.stateProperty().subscribe(state -> {
            savedOfAll.computeIfAbsent(model.module(), module -> new Saved(null, state));
            updateTitle();
        });
    }

    private Saved saved() {
        return savedOfAll.get(model.module());
    }

    /** For the window: the name of the app, after that of the file and a star for unsaved changes. */
    ReadOnlyStringProperty titleProperty() {
        return title.getReadOnlyProperty();
    }

    /** Whether the fractal being shown has unsaved changes. */
    boolean isModified() {
        return !model.state().equals(saved().scene());
    }

    /** Starts again with the same kind of fractal. The others stay as they are. */
    void newScene() {
        if (mayLeave(model.module())) {
            replace(settings.newScene(model.module().start()), null);
        }
    }

    void open() {
        if (!mayDiscard()) {
            return;
        }
        Optional<Path> chosen = dialogs().chooseFileToOpen(settings.sceneFolder());
        if (chosen.isEmpty()) {
            return;
        }
        SceneState scene;
        try {
            scene = SceneState.of(model.modules(), codec.open(chosen.get()));
        } catch (IOException | FileFormatException e) {
            dialogs().showError("The scene could not be opened", chosen.get().getFileName() + "\n\n" + describe(e));
            return;
        }
        // Another fractal than the one that was asked about can have unsaved changes, too.
        FractalModule module = model.modules().of(scene.definition());
        if (module.equals(model.module()) || mayDiscard(module)) {
            replace(scene, chosen.get());
        }
    }

    /**
     * Shows the scene of a stored render, as a new scene without a file.
     *
     * @return false if the user wants to keep the current scene, or if the app cannot show the other one
     */
    boolean openRender(RenderSettings render, Coloring coloring) {
        try {
            SceneState scene = SceneState.of(model.modules(), render, coloring, model.state().previewQuality());
            FractalModule module = model.modules().of(scene.definition());
            if (!mayDiscard(module)) {
                return false;
            }
            replace(scene.withPreviewQuality(model.stateOf(module).previewQuality()), null);
            return true;
        } catch (FileFormatException e) {
            dialogs().showError("The scene could not be loaded", describe(e));
            return false;
        }
    }

    /** @return whether the scene is saved now */
    boolean save() {
        return saved().file() == null ? saveAs() : saveTo(saved().file());
    }

    boolean saveAs() {
        String name = saved().file() == null ? "scene.json" : fileName();
        return dialogs().chooseFileToSave(settings.sceneFolder(), name).map(this::saveTo).orElse(false);
    }

    /**
     * The question before the end of the app, for every fractal with changes and beginning with the one being shown.
     *
     * @return false if the user wants to stay
     */
    boolean mayLeave() {
        List<FractalModule> modules = new ArrayList<>(model.shownModules());
        modules.remove(model.module());
        modules.addFirst(model.module());
        return modules.stream().allMatch(this::mayLeave);
    }

    /** Looking around in the starting scene is not worth saving, so only other changes are asked about. */
    private boolean mayLeave(FractalModule module) {
        Saved before = savedOfAll.get(module);
        SceneState now = model.stateOf(module);
        return before == null || now.equals(before.scene())
                || before.file() == null && now.differsOnlyInViewOrExport(before.scene()) || mayDiscard(module);
    }

    /** Before the scene of one fractal is replaced. Shows it if there is something to ask, because the question should be about what can be seen. */
    private boolean mayDiscard(FractalModule module) {
        Saved before = savedOfAll.get(module);
        if (before == null || model.stateOf(module).equals(before.scene())) {
            return true;
        }
        model.chooseFractal(module, before.scene());
        return mayDiscard();
    }

    /** Asks what to do with unsaved changes, and saves them if wanted. Returns false if the user wants to stay. */
    boolean mayDiscard() {
        if (!isModified()) {
            return true;
        }
        return switch (dialogs().askAboutUnsavedChanges(name())) {
            case SAVE -> save();
            case DISCARD -> true;
            case CANCEL -> false;
        };
    }

    /** A dialog takes the mouse away from a drag, which therefore ends here. */
    private Dialogs dialogs() {
        model.endGesture();
        return dialogs;
    }

    private boolean saveTo(Path target) {
        SceneState state = model.state();
        try {
            codec.save(state.toScene(), target);
        } catch (IOException e) {
            dialogs().showError("The scene could not be saved", target.getFileName() + "\n\n" + describe(e));
            return false;
        }
        savedOfAll.put(model.module(), new Saved(target, state));
        fileChanged();
        return true;
    }

    private void replace(SceneState scene, Path source) {
        savedOfAll.put(model.modules().of(scene.definition()), new Saved(source, scene));
        model.load(scene);
        fileChanged();
    }

    private void fileChanged() {
        if (saved().file() != null) {
            settings.setSceneFolder(saved().file().toAbsolutePath().getParent());
            settings.save();
        }
        updateTitle();
    }

    private void updateTitle() {
        boolean modified = isModified();
        title.set(saved().file() == null && !modified ? APP_NAME : (modified ? "*" : "") + name() + " - " + APP_NAME);
    }

    /** The name of the file, or an empty text if there is none. */
    String fileName() {
        return saved().file() == null ? "" : saved().file().getFileName().toString();
    }

    private String name() {
        return saved().file() == null ? UNTITLED : fileName();
    }

    private static String describe(Exception problem) {
        return switch (problem) {
            case FileFormatException e -> e.getMessage() + ".";
            case NoSuchFileException e -> "The file or folder does not exist.";
            case AccessDeniedException e -> "Access was denied. The file may be read-only or in use.";
            default -> problem.getMessage() == null ? problem.getClass().getSimpleName() : problem.getMessage();
        };
    }
}

package lu.unreal.fractals.app;

import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import lu.unreal.fractals.coloring.Coloring;
import lu.unreal.fractals.json.FileFormatException;
import lu.unreal.fractals.scene.Quality;
import lu.unreal.fractals.scene.SceneCodec;
import lu.unreal.fractals.storage.RenderSettings;

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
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

    static final String APP_NAME = "Unreal Fractals";
    private static final String UNTITLED = "Untitled";

    private final SceneCodec codec;
    private final ExplorerModel model;
    private final Dialogs dialogs;
    private final UserSettings settings;
    private final ReadOnlyStringWrapper title = new ReadOnlyStringWrapper(APP_NAME);
    private final ReadOnlyObjectWrapper<List<SceneFile>> files = new ReadOnlyObjectWrapper<>(List.of());
    /** For every fractal that was shown until now. */
    private final Map<FractalModule, Saved> savedOfAll = new HashMap<>();
    /** The last known scene of each of them. */
    private final Map<FractalModule, SceneState> lastSeen = new HashMap<>();
    private FractalModule lastModule;

    /**
     * @param file  null if the scene was neither opened nor saved yet
     * @param scene as it is in the file, or as it was at the start; null if what was saved is lost
     */
    private record Saved(Path file, SceneState scene) {
    }

    SceneDocument(ExplorerModel model, Dialogs dialogs, UserSettings settings) {
        this.model = model;
        this.dialogs = dialogs;
        this.settings = settings;
        codec = new SceneCodec(model.modules().fractals());
        model.setOwnWork(this::hasOwnWork);
        model.stateProperty().subscribe(state -> {
            boolean isOther = !model.module().equals(lastModule);
            if (isOther) {
                fractalChanged();
            }
            lastModule = model.module();
            lastSeen.put(lastModule, state);
            boolean isFirst = savedOfAll.putIfAbsent(lastModule, new Saved(null, state)) == null;
            updateTitle();
            // The others only change when another one is shown, so there is no need to compare them for every movement of the mouse.
            if (isOther || isFirst) {
                updateFiles();
            } else {
                updateFile(lastModule);
            }
        });
    }

    /**
     * A fractal can take something over from the one that was shown before, or give it back with undo. That is still in the other
     * one, so it alone does not make a scene without a file worth a question. Where the user looked around still counts as that.
     */
    private void fractalChanged() {
        lastSeen.replaceAll((module, seen) -> {
            SceneState now = model.stateOf(module);
            Saved saved = savedOfAll.get(module);
            if (saved.file() == null && !isWorthAQuestion(module, saved, seen)) {
                savedOfAll.put(module, new Saved(null, saved.scene().withParametersOf(now)));
            }
            return now;
        });
    }

    private Saved saved() {
        return savedOfAll.get(model.module());
    }

    /** For the window: the name of the app, after that of the file and a star for unsaved changes. */
    ReadOnlyStringProperty titleProperty() {
        return title.getReadOnlyProperty();
    }

    /** One for each fractal, in the order of the chooser. Exactly what is unsaved here is asked about before the app closes. */
    ReadOnlyObjectProperty<List<SceneFile>> filesProperty() {
        return files.getReadOnlyProperty();
    }

    private SceneFile fileOf(FractalModule module) {
        Saved saved = savedOfAll.get(module);
        return new SceneFile(module, saved == null ? null : saved.file(), isUnsaved(module));
    }

    private void updateFiles() {
        List<SceneFile> now = model.modules().all().stream().map(this::fileOf).toList();
        if (!now.equals(files.get())) {
            files.set(now);
        }
    }

    private void updateFile(FractalModule module) {
        SceneFile now = fileOf(module);
        if (!files.get().contains(now)) {
            files.set(files.get().stream().map(file -> file.module().equals(module) ? now : file).toList());
        }
    }

    /** Whether something would be lost with the scene of this fractal that is worth a question. */
    private boolean isUnsaved(FractalModule module) {
        Saved saved = savedOfAll.get(module);
        return saved != null && isWorthAQuestion(module, saved, model.stateOf(module));
    }

    /** Whether the fractal being shown has unsaved changes. */
    boolean isModified() {
        return !model.state().equals(saved().scene());
    }

    /** Starts again with the same kind of fractal. The others stay as they are. */
    void newScene() {
        model.applyTrial();
        if (mayLeave(model.module())) {
            replace(settings.newScene(model.module().start()), null);
        }
    }

    void open() {
        model.applyTrial();
        Optional<Path> chosen = dialogs().chooseFileToOpen(settings.sceneFolder());
        if (chosen.isEmpty()) {
            return;
        }
        Path file = chosen.get();
        try {
            // Only the file tells which fractal will be replaced.
            if (mayLeave(model.modules().of(read(file).definition()))) {
                replace(read(file), file); // again, because the answer may have been to save to this file
            }
        } catch (IOException | FileFormatException e) {
            dialogs().showError("The scene could not be opened", file.getFileName() + "\n\n" + describe(e));
        }
    }

    private SceneState read(Path file) throws IOException, FileFormatException {
        return SceneState.of(model.modules(), codec.open(file));
    }

    /**
     * Shows the scene of a stored render, as a new scene without a file.
     *
     * @return false if the user wants to keep the current scene, or if the app cannot show the other one
     */
    boolean openRender(RenderSettings render, Coloring coloring) {
        model.applyTrial();
        try {
            SceneState scene = SceneState.of(model.modules(), render, coloring, model.state().previewQuality());
            FractalModule module = model.modules().of(scene.definition());
            if (!mayLeave(module)) {
                return false;
            }
            Quality previewQuality = model.stateOf(module).side(render.definition().fractal()).previewQuality();
            replace(scene.withPreviewQuality(previewQuality), null);
            return true;
        } catch (FileFormatException e) {
            dialogs().showError("The scene could not be loaded", describe(e));
            return false;
        }
    }

    /** @return whether the scene is saved now */
    boolean save() {
        model.applyTrial();
        return save(model.module());
    }

    /** Only shows the fractal if there is something to ask. */
    private boolean save(FractalModule module) {
        Path file = savedOfAll.get(module).file();
        if (file != null) {
            return saveTo(module, file);
        }
        model.returnTo(module);
        return saveAs();
    }

    /** Asks again as long as the file is that of another fractal, whose scene would be lost although it seems to be saved. */
    boolean saveAs() {
        model.applyTrial();
        String name = saved().file() == null ? model.state().definition().fractal().id() + ".json" : fileName();
        while (true) {
            Optional<Path> chosen = dialogs().chooseFileToSave(model.module().displayName(), settings.sceneFolder(), name);
            if (chosen.isEmpty()) {
                return false;
            }
            Optional<FractalModule> owner = otherOwner(model.module(), chosen.get());
            if (owner.isEmpty()) {
                return saveTo(model.module(), chosen.get());
            }
            dialogs().showError("The scene could not be saved", chosen.get().getFileName() + "\n\nThis file is your "
                    + owner.get().displayName() + " scene, which is still open. Choose another name to keep both.");
        }
    }

    /** Another fractal than this one whose scene is in the file. */
    private Optional<FractalModule> otherOwner(FractalModule module, Path file) {
        return savedOfAll.entrySet().stream().filter(entry -> !entry.getKey().equals(module) && entry.getValue().file() != null
                && isSameFile(entry.getValue().file(), file)).map(Map.Entry::getKey).findFirst();
    }

    private static boolean isSameFile(Path one, Path other) {
        // On Windows, paths that differ only in upper and lower case are equal.
        if (one.toAbsolutePath().normalize().equals(other.toAbsolutePath().normalize())) {
            return true;
        }
        try {
            return Files.isSameFile(one, other);
        } catch (IOException e) {
            return false; // one of them does not exist
        }
    }

    /**
     * The question before the end of the app: only one for all fractals with changes, beginning with the one being shown.
     * Nothing is dropped here, because the app can still stay open for another reason.
     *
     * @return false if the user wants to stay, or if something could not be saved. Then the fractal is shown where that happened
     */
    boolean mayLeave() {
        model.applyTrial();
        FractalModule shown = model.module();
        List<FractalModule> modules = new ArrayList<>(model.shownModules());
        modules.remove(shown);
        modules.addFirst(shown);
        List<SceneFile> unsaved = modules.stream().map(this::fileOf).filter(SceneFile::isUnsaved).toList();
        if (unsaved.size() < 2) {
            return unsaved.stream().allMatch(scene -> mayLeave(scene.module()));
        }
        Optional<List<SceneFile>> toSave = dialogs().askWhatToSave(unsaved);
        if (toSave.isEmpty() || !toSave.get().stream().allMatch(scene -> save(scene.module()))) {
            return false;
        }
        model.returnTo(shown);
        return true;
    }

    /** Asks before the scene of one fractal is lost, whatever the reason. */
    private boolean mayLeave(FractalModule module) {
        return !isUnsaved(module) || mayDiscard(module);
    }

    /** Looking around in a scene without a file is usually not worth saving, which its module decides. */
    private static boolean isWorthAQuestion(FractalModule module, Saved before, SceneState now) {
        if (now.equals(before.scene())) {
            return false;
        }
        return before.file() != null || before.scene() == null || !now.differsOnlyInViewOrExport(before.scene())
                || module.isViewWorthKeeping(before.scene(), now);
    }

    /** Whether something would be lost if this fractal took over what another one has: a file, or changes without one. */
    private boolean hasOwnWork(FractalModule module) {
        Saved saved = savedOfAll.get(module);
        return saved != null && saved.file() != null || isUnsaved(module);
    }

    /** Shows the fractal first, because the question should be about what can be seen. */
    private boolean mayDiscard(FractalModule module) {
        model.returnTo(module);
        return mayDiscard();
    }

    /** Asks what to do with unsaved changes, and saves them if wanted. Returns false if the user wants to stay. */
    boolean mayDiscard() {
        if (!isModified()) {
            return true;
        }
        return switch (dialogs().askAboutUnsavedChanges(fileOf(model.module()).description())) {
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

    private boolean saveTo(FractalModule module, Path target) {
        SceneState state = model.stateOf(module);
        try {
            codec.save(state.toScene(), target);
        } catch (IOException e) {
            model.returnTo(module);
            dialogs().showError("The scene could not be saved", target.getFileName() + "\n\n" + describe(e));
            return false;
        }
        savedOfAll.put(module, new Saved(target, state));
        fileChanged(target);
        return true;
    }

    private void replace(SceneState scene, Path source) {
        FractalModule module = model.modules().of(scene.definition());
        if (source != null) {
            // Something else was put into the file of another fractal, which therefore has none any more.
            otherOwner(module, source).ifPresent(owner -> savedOfAll.put(owner, new Saved(null, null)));
        }
        savedOfAll.put(module, new Saved(source, scene));
        model.load(scene);
        fileChanged(source);
    }

    /** @param file where a scene is now, or null if it has no file */
    private void fileChanged(Path file) {
        if (file != null) {
            settings.setSceneFolder(file.toAbsolutePath().getParent());
            settings.save();
        }
        updateTitle();
        updateFiles();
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

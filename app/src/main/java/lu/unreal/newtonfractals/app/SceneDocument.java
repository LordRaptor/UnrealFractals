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
import java.util.Optional;

/** The scene as a file: new, open, save, and the question about unsaved changes. */
final class SceneDocument {

    static final String APP_NAME = "Fractal Explorer";
    private static final String UNTITLED = "Untitled";

    private final SceneCodec codec;
    private final ExplorerModel model;
    private final Dialogs dialogs;
    private final UserSettings settings;
    private final ReadOnlyStringWrapper title = new ReadOnlyStringWrapper(APP_NAME);
    /** Null if the scene was neither opened nor saved yet. */
    private Path file;
    /** The scene as it is in the file, or as it was at the start. */
    private SceneState saved;

    SceneDocument(ExplorerModel model, Dialogs dialogs, UserSettings settings) {
        this.model = model;
        this.dialogs = dialogs;
        this.settings = settings;
        codec = new SceneCodec(model.modules().fractals());
        saved = model.state();
        model.stateProperty().subscribe(state -> updateTitle());
    }

    /** For the window: the name of the app, after that of the file and a star for unsaved changes. */
    ReadOnlyStringProperty titleProperty() {
        return title.getReadOnlyProperty();
    }

    boolean isModified() {
        return !model.state().equals(saved);
    }

    /** Starts again with the same kind of fractal. */
    void newScene() {
        if (mayLeave()) {
            FractalContent start = model.modules().of(model.state().definition()).start();
            replace(SceneState.startingWith(start).withOutputSize(settings.outputSize())
                    .withFinalQuality(settings.finalQuality()), null);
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
        replace(scene, chosen.get());
    }

    /**
     * Shows the scene of a stored render, as a new scene without a file.
     *
     * @return false if the user wants to keep the current scene, or if the app cannot show the other one
     */
    boolean openRender(RenderSettings render, Coloring coloring) {
        if (!mayDiscard()) {
            return false;
        }
        try {
            replace(SceneState.of(model.modules(), render, coloring, model.state().previewQuality()), null);
            return true;
        } catch (FileFormatException e) {
            dialogs().showError("The scene could not be loaded", describe(e));
            return false;
        }
    }

    /** @return whether the scene is saved now */
    boolean save() {
        return file == null ? saveAs() : saveTo(file);
    }

    boolean saveAs() {
        String name = file == null ? "scene.json" : file.getFileName().toString();
        return dialogs().chooseFileToSave(settings.sceneFolder(), name).map(this::saveTo).orElse(false);
    }

    /**
     * The question before a new scene and before the end of the app. Looking around in the starting scene is not worth
     * saving, so only other changes are asked about.
     *
     * @return false if the user wants to stay
     */
    boolean mayLeave() {
        return file == null && model.state().differsOnlyInViewOrExport(saved) || mayDiscard();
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
        saved = state;
        setFile(target);
        return true;
    }

    private void replace(SceneState scene, Path source) {
        saved = scene;
        model.load(scene);
        setFile(source);
    }

    private void setFile(Path newFile) {
        file = newFile;
        if (newFile != null) {
            settings.setSceneFolder(newFile.toAbsolutePath().getParent());
            settings.save();
        }
        updateTitle();
    }

    private void updateTitle() {
        boolean modified = isModified();
        title.set(file == null && !modified ? APP_NAME : (modified ? "*" : "") + name() + " - " + APP_NAME);
    }

    /** The name of the file, or an empty text if there is none. */
    String fileName() {
        return file == null ? "" : file.getFileName().toString();
    }

    private String name() {
        return file == null ? UNTITLED : file.getFileName().toString();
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

package lu.unreal.newtonfractals.app;

import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import lu.unreal.newtonfractals.fractal.newton.NewtonFractal;
import lu.unreal.newtonfractals.json.FileFormatException;
import lu.unreal.newtonfractals.scene.SceneCodec;

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/** The scene as a file: new, open, save, and the question about unsaved changes. */
final class SceneDocument {

    static final String APP_NAME = "Fractal Explorer";
    private static final String UNTITLED = "Untitled";

    private final SceneCodec codec = new SceneCodec(List.of(NewtonFractal.INSTANCE));
    private final ExplorerModel model;
    private final Dialogs dialogs;
    private final ReadOnlyStringWrapper title = new ReadOnlyStringWrapper(APP_NAME);
    /** Null if the scene was neither opened nor saved yet. */
    private Path file;
    private Path folder;
    /** The scene as it is in the file, or as it was at the start. */
    private SceneState saved;

    SceneDocument(ExplorerModel model, Dialogs dialogs) {
        this.model = model;
        this.dialogs = dialogs;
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

    void newScene() {
        if (mayLeave()) {
            replace(SceneState.startingWith(SceneState.START_ROOTS), null);
        }
    }

    void open() {
        if (!mayDiscard()) {
            return;
        }
        Optional<Path> chosen = dialogs().chooseFileToOpen(folder);
        if (chosen.isEmpty()) {
            return;
        }
        SceneState scene;
        try {
            scene = SceneState.of(codec.open(chosen.get()));
        } catch (IOException | FileFormatException e) {
            dialogs().showError("The scene could not be opened", chosen.get().getFileName() + "\n\n" + describe(e));
            return;
        }
        replace(scene, chosen.get());
    }

    /** @return whether the scene is saved now */
    boolean save() {
        return file == null ? saveAs() : saveTo(file);
    }

    boolean saveAs() {
        String name = file == null ? "scene.json" : file.getFileName().toString();
        return dialogs().chooseFileToSave(folder, name).map(this::saveTo).orElse(false);
    }

    /**
     * The question before a new scene and before the end of the app. Looking around in the starting scene is not worth
     * saving, so only other changes are asked about.
     *
     * @return false if the user wants to stay
     */
    boolean mayLeave() {
        return file == null && model.state().differsOnlyInViewOrQuality(saved) || mayDiscard();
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
            folder = newFile.toAbsolutePath().getParent();
        }
        updateTitle();
    }

    private void updateTitle() {
        boolean modified = isModified();
        title.set(file == null && !modified ? APP_NAME : (modified ? "*" : "") + name() + " - " + APP_NAME);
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

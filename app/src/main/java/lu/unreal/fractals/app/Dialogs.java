package lu.unreal.fractals.app;

import lu.unreal.fractals.app.FractalControls.InputHelp;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/** Questions to the user that block until they are answered. Tests answer them without a window. */
interface Dialogs {

    enum UnsavedChanges {
        SAVE, DISCARD, CANCEL
    }

    /** @param folder where to start, or null for the default */
    Optional<Path> chooseFileToOpen(Path folder);

    /** @param fractal the name of the one whose scene is saved */
    Optional<Path> chooseFileToSave(String fractal, Path folder, String name);

    /** @param folder where to start; the nearest one that exists is used */
    Optional<Path> chooseFolder(String title, Path folder);

    /** @param scene what may be saved, see {@link SceneFile#description} */
    UnsavedChanges askAboutUnsavedChanges(String scene);

    /**
     * One question about all unsaved scenes before the app closes.
     *
     * @return those to save, while the changes of the others are lost, or nothing if the app has to stay open
     */
    Optional<List<SceneFile>> askWhatToSave(List<SceneFile> unsaved);

    /** @return true to stop the final render and to close the app */
    boolean askToStopRender();

    /**
     * Lists what can be done with the mouse and the keyboard.
     *
     * @param ofFractal what only this kind of fractal has
     */
    void showControls(List<InputHelp> ofFractal);

    void showError(String title, String message);
}

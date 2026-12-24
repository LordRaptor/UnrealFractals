package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.app.FractalControls.InputHelp;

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

    Optional<Path> chooseFileToSave(Path folder, String name);

    /** @param folder where to start; the nearest one that exists is used */
    Optional<Path> chooseFolder(String title, Path folder);

    UnsavedChanges askAboutUnsavedChanges(String sceneName);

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

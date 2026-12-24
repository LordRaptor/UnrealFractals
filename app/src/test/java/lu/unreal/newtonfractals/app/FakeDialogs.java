package lu.unreal.newtonfractals.app;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

/** Gives prepared answers and records what was asked. */
final class FakeDialogs implements Dialogs {

    final List<String> calls = new ArrayList<>();
    UnsavedChanges answer = UnsavedChanges.CANCEL;
    boolean stopRender;
    /** The next file or folder to choose; null cancels. */
    Path file;
    /** Chosen one after the other when saving, before {@link #file} is. */
    final Deque<Path> firstFiles = new ArrayDeque<>();

    @Override
    public Optional<Path> chooseFileToOpen(Path folder) {
        calls.add("open in " + folder);
        return Optional.ofNullable(file);
    }

    @Override
    public Optional<Path> chooseFileToSave(Path folder, String name) {
        calls.add("save in " + folder + " as " + name);
        return Optional.ofNullable(firstFiles.isEmpty() ? file : firstFiles.poll());
    }

    @Override
    public Optional<Path> chooseFolder(String title, Path folder) {
        calls.add(title + " in " + folder);
        return Optional.ofNullable(file);
    }

    @Override
    public boolean askToStopRender() {
        calls.add("stop render");
        return stopRender;
    }

    @Override
    public void showControls(List<FractalControls.InputHelp> ofFractal) {
        calls.add("controls " + ofFractal);
    }

    @Override
    public UnsavedChanges askAboutUnsavedChanges(String sceneName) {
        calls.add("unsaved " + sceneName);
        return answer;
    }

    @Override
    public void showError(String title, String message) {
        calls.add(title + ": " + message);
    }
}

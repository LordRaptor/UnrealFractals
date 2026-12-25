package lu.unreal.fractals.app;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Gives prepared answers and records what was asked. */
final class FakeDialogs implements Dialogs {

    final List<String> calls = new ArrayList<>();
    UnsavedChanges answer = UnsavedChanges.CANCEL;
    final Set<FractalModule> unticked = new HashSet<>();
    /** Those that a file was chosen for. */
    final List<String> savedFractals = new ArrayList<>();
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
    public Optional<Path> chooseFileToSave(String fractal, Path folder, String name) {
        savedFractals.add(fractal);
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
    public UnsavedChanges askAboutUnsavedChanges(String scene) {
        calls.add("unsaved " + scene);
        return answer;
    }

    /** Answers with {@link #answer}, and saves all but those in {@link #unticked}. */
    @Override
    public Optional<List<SceneFile>> askWhatToSave(List<SceneFile> unsaved) {
        calls.add("unsaved " + unsaved.stream().map(scene -> scene.fractal() + ": " + scene.name()).toList());
        return switch (answer) {
            case SAVE -> Optional.of(unsaved.stream().filter(scene -> !unticked.contains(scene.module())).toList());
            case DISCARD -> Optional.of(List.of());
            case CANCEL -> Optional.empty();
        };
    }

    @Override
    public void showError(String title, String message) {
        calls.add(title + ": " + message);
    }
}

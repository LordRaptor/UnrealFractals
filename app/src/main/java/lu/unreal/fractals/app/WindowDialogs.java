package lu.unreal.fractals.app;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import lu.unreal.fractals.app.FractalControls.InputHelp;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/** The real dialogs, in front of the window of the app. */
final class WindowDialogs implements Dialogs {

    private final Supplier<Window> owner;

    WindowDialogs(Supplier<Window> owner) {
        this.owner = owner;
    }

    @Override
    public Optional<Path> chooseFileToOpen(Path folder) {
        FileChooser chooser = createChooser("Open scene", folder);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("All files", "*.*"));
        return Optional.ofNullable(chooser.showOpenDialog(owner.get())).map(File::toPath);
    }

    @Override
    public Optional<Path> chooseFileToSave(Path folder, String name) {
        FileChooser chooser = createChooser("Save scene", folder);
        chooser.setInitialFileName(name);
        return Optional.ofNullable(chooser.showSaveDialog(owner.get())).map(File::toPath);
    }

    @Override
    public Optional<Path> chooseFolder(String title, Path folder) {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle(title);
        Path existing = folder;
        while (existing != null && !Files.isDirectory(existing)) {
            existing = existing.getParent();
        }
        if (existing != null) {
            chooser.setInitialDirectory(existing.toFile());
        }
        return Optional.ofNullable(chooser.showDialog(owner.get())).map(File::toPath);
    }

    private static FileChooser createChooser(String title, Path folder) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Scenes (*.json)", "*.json"));
        if (folder != null && Files.isDirectory(folder)) { // fails for a folder that was deleted meanwhile
            chooser.setInitialDirectory(folder.toFile());
        }
        return chooser;
    }

    @Override
    public UnsavedChanges askAboutUnsavedChanges(String sceneName) {
        ButtonType save = new ButtonType("Save", ButtonData.YES);
        ButtonType discard = new ButtonType("Don't save", ButtonData.NO);
        Alert alert = createAlert(Alert.AlertType.CONFIRMATION, "Unsaved changes",
                "Do you want to save the changes to " + sceneName + "?", save, discard, ButtonType.CANCEL);
        ButtonType answer = alert.showAndWait().orElse(ButtonType.CANCEL);
        return answer == save ? UnsavedChanges.SAVE : answer == discard ? UnsavedChanges.DISCARD : UnsavedChanges.CANCEL;
    }

    @Override
    public boolean askToStopRender() {
        ButtonType stop = new ButtonType("Stop and exit", ButtonData.YES);
        ButtonType stay = new ButtonType("Keep rendering", ButtonData.CANCEL_CLOSE);
        return createAlert(Alert.AlertType.CONFIRMATION, "Render in progress", """
                The final render is not finished yet.

                If you exit now, all finished tiles are kept. You can continue later with File > Open render.""",
                stop, stay).showAndWait().orElse(stay) == stop;
    }

    @Override
    public void showControls(List<InputHelp> ofFractal) {
        List<InputHelp> controls = new ArrayList<>(ofFractal);
        controls.addAll(List.of(
                new InputHelp("Choose another fractal", "Fractal, at the top of the sidebar"),
                new InputHelp("Zoom at the pointer", "Mouse wheel"),
                new InputHelp("Zoom to a rectangle", "Drag over an empty place, Escape cancels"),
                new InputHelp("Move the view", "Drag with the middle mouse button"),
                new InputHelp("Reset the view", "Home"),
                new InputHelp("Undo, redo", "Ctrl+Z, Ctrl+Y"),
                new InputHelp("New, open, save a scene", "Ctrl+N, Ctrl+O, Ctrl+S"),
                new InputHelp("Export an image", "Ctrl+E"),
                new InputHelp("Open a stored render", "Ctrl+Shift+O")));
        GridPane table = new GridPane();
        table.getStyleClass().add("controls-table");
        for (InputHelp line : controls) {
            Label input = new Label(line.input());
            input.getStyleClass().add("input");
            table.addRow(table.getRowCount(), new Label(line.action()), input);
        }
        Alert alert = createAlert(Alert.AlertType.INFORMATION, "Mouse and keyboard", "", ButtonType.CLOSE);
        alert.setGraphic(null);
        alert.getDialogPane().setContent(table);
        alert.showAndWait();
    }

    @Override
    public void showError(String title, String message) {
        createAlert(Alert.AlertType.ERROR, title, message, ButtonType.OK).showAndWait();
    }

    private Alert createAlert(Alert.AlertType type, String title, String message, ButtonType... buttons) {
        Alert alert = new Alert(type, message, buttons);
        alert.initOwner(owner.get());
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.getDialogPane().setMinHeight(Region.USE_PREF_SIZE); // otherwise long messages are cut off
        alert.getDialogPane().getStylesheets().setAll(owner.get().getScene().getStylesheets());
        return alert;
    }
}

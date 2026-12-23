package lu.unreal.newtonfractals.app;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.layout.Region;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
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

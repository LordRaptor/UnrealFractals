package lu.unreal.fractals.app;

import javafx.beans.Observable;
import javafx.beans.binding.Bindings;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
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
import java.util.stream.IntStream;

/** The real dialogs, in front of the window of the app. */
final class WindowDialogs implements Dialogs {

    /** Longer names of files are shortened. */
    private static final double LONGEST_NAME = 280;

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
    public Optional<Path> chooseFileToSave(String fractal, Path folder, String name) {
        FileChooser chooser = createChooser("Save " + fractal + " scene", folder);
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
    public UnsavedChanges askAboutUnsavedChanges(String scene) {
        ButtonType save = new ButtonType("Save", ButtonData.YES);
        ButtonType discard = new ButtonType("Don't save", ButtonData.NO);
        Alert alert = createAlert(Alert.AlertType.CONFIRMATION, "Unsaved changes",
                "Do you want to save the changes to " + scene + "?", save, discard, ButtonType.CANCEL);
        ButtonType answer = alert.showAndWait().orElse(ButtonType.CANCEL);
        return answer == save ? UnsavedChanges.SAVE : answer == discard ? UnsavedChanges.DISCARD : UnsavedChanges.CANCEL;
    }

    @Override
    public Optional<List<SceneFile>> askWhatToSave(List<SceneFile> unsaved) {
        ButtonType save = new ButtonType("Save selected", ButtonData.YES);
        ButtonType discard = new ButtonType("Don't save", ButtonData.NO);
        Alert alert = createAlert(Alert.AlertType.CONFIRMATION, "Unsaved changes", "", save, discard, ButtonType.CANCEL);
        GridPane table = new GridPane();
        table.getStyleClass().add("controls-table");
        List<CheckBox> ticks = new ArrayList<>();
        for (SceneFile scene : unsaved) {
            CheckBox tick = new CheckBox(scene.fractal());
            tick.setId("save-" + scene.id());
            tick.setSelected(true);
            tick.setMinWidth(Region.USE_PREF_SIZE);
            tick.setAccessibleText(scene.fractal() + ", " + scene.name());
            ticks.add(tick);
            Label name = new Label(scene.name());
            name.setMaxWidth(LONGEST_NAME);
            if (scene.file() != null) {
                name.setTooltip(new Tooltip(scene.file().toString()));
            }
            table.addRow(table.getRowCount(), tick, name);
        }
        VBox content = new VBox(new Label("Save your changes before closing?"), table);
        content.getStyleClass().add("save-chooser");
        alert.getDialogPane().setContent(content);
        Button saveButton = (Button) alert.getDialogPane().lookupButton(save);
        table.addEventFilter(KeyEvent.KEY_PRESSED, event -> { // a check box would take Enter for itself and change its tick
            if (event.getCode() == KeyCode.ENTER) {
                saveButton.fire(); // does nothing while it is disabled
                event.consume();
            }
        });
        saveButton.disableProperty().bind(Bindings.createBooleanBinding(
                () -> ticks.stream().noneMatch(CheckBox::isSelected),
                ticks.stream().map(CheckBox::selectedProperty).toArray(Observable[]::new)));
        ButtonType answer = alert.showAndWait().orElse(ButtonType.CANCEL);
        return answer == save ? Optional.of(IntStream.range(0, unsaved.size()).filter(i -> ticks.get(i).isSelected())
                .mapToObj(unsaved::get).toList()) : answer == discard ? Optional.of(List.of()) : Optional.empty();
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

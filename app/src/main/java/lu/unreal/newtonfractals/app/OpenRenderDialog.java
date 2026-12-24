package lu.unreal.newtonfractals.app;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Window;
import lu.unreal.newtonfractals.app.StoredRenders.ColorChoice;
import lu.unreal.newtonfractals.app.StoredRenders.Entry;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Lists existing renders, to continue them, to export them again in other colors, or to load their scenes. */
final class OpenRenderDialog {

    private final ExplorerModel model;
    private final ExportModel exports;
    private final StoredRenders renders;
    private final UserSettings settings;
    private final Dialogs dialogs;
    private final FileViewer files;
    private final Consumer<Entry> loadScene;
    private final Supplier<Window> owner;

    private final Dialog<Void> dialog = new Dialog<>();
    private final ListView<Entry> list = new ListView<>();
    private final Label folder = new Label();
    private final Label message = new Label();
    private final Label name = new Label();
    private final Label details = new Label();
    private final Label busy = new Label("Another render is running. Wait until it is finished, or cancel it, before starting "
            + "this one.");
    private final ComboBox<ColorChoice> colors = new ComboBox<>();
    private final Button start;
    private final Button load;
    private final VBox chosen;

    /** @param loadScene shows the scene of a render in the explorer */
    OpenRenderDialog(ExplorerModel model, ExportModel exports, StoredRenders renders, UserSettings settings, Dialogs dialogs,
                     FileViewer files, Consumer<Entry> loadScene, Supplier<Window> owner) {
        this.model = model;
        this.exports = exports;
        this.renders = renders;
        this.settings = settings;
        this.dialogs = dialogs;
        this.files = files;
        this.loadScene = loadScene;
        this.owner = owner;

        folder.setId("render-folder");
        folder.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(folder, Priority.ALWAYS);
        renders.folderProperty().subscribe(path -> {
            folder.setText(path == null ? "" : path.toString());
            folder.setTooltip(path == null ? null : new Tooltip(path.toString()));
        });
        Button choose = Settings.button("render-choose-folder", "Other folder...", this::chooseFolder);
        choose.setMaxWidth(Button.USE_PREF_SIZE);
        choose.setMinWidth(Button.USE_PREF_SIZE);
        HBox location = new HBox(folder, choose);
        location.getStyleClass().add("slider-row");

        list.setId("render-list");
        list.setItems(renders.entries());
        list.setCellFactory(view -> new EntryCell());
        message.setWrapText(true);
        message.getStyleClass().add("hint");
        message.textProperty().bind(renders.messageProperty());
        list.setPlaceholder(message);

        name.setId("render-name");
        name.getStyleClass().add("section-title");
        details.setId("render-details");
        details.setWrapText(true);
        details.setMinHeight(Label.USE_PREF_SIZE);
        busy.setId("render-busy");
        busy.setWrapText(true);
        busy.setMinHeight(Label.USE_PREF_SIZE);
        busy.getStyleClass().add("warning");
        colors.setId("render-colors");
        colors.setConverter(Settings.converter(ColorChoice::label));
        colors.setMaxWidth(Double.MAX_VALUE);
        start = Settings.button("render-start", "Write image", this::start);
        load = Settings.button("render-load-scene", "Load scene into the explorer", () -> {
            Entry entry = selected();
            dialog.close();
            loadScene.accept(entry);
        });
        Button show = Settings.button("render-show-folder", "Show folder", () -> files.open(selected().folder()));
        chosen = new VBox(name, details, Settings.rows(Settings.row("Colors", colors)), start, busy, load, show);
        chosen.getStyleClass().add("render-details");

        HBox.setHgrow(chosen, Priority.ALWAYS);
        HBox both = new HBox(list, chosen);
        both.getStyleClass().add("render-chooser");
        VBox.setVgrow(both, Priority.ALWAYS);
        VBox content = new VBox(location, both);
        content.getStyleClass().add("render-dialog");
        DialogPane pane = dialog.getDialogPane();
        pane.setId("open-render-dialog");
        pane.setContent(content);
        pane.getButtonTypes().add(ButtonType.CLOSE);
        dialog.setTitle("Open render");
        dialog.setResizable(true);
        dialog.initModality(Modality.WINDOW_MODAL);
        dialog.setOnHidden(event -> renders.stop());

        list.getSelectionModel().selectedItemProperty().subscribe(this::show);
        exports.statusProperty().map(JobStatus::isBusy).subscribe(isBusy -> show(selected()));
        // The first one is what the user most likely wants: the newest, or the folder that was chosen. It is selected later,
        // because the list also reacts to the new entry, by moving its selection.
        renders.entries().subscribe(() -> Platform.runLater(() -> {
            if (selected() == null && !renders.entries().isEmpty()) {
                list.getSelectionModel().selectFirst();
            }
        }));
    }

    void open() {
        if (dialog.getOwner() == null) {
            dialog.initOwner(owner.get());
        }
        renders.search(settings.renderFolder());
        if (!dialog.isShowing()) {
            dialog.show();
        }
    }

    void close() {
        dialog.close();
    }

    private Entry selected() {
        return list.getSelectionModel().getSelectedItem();
    }

    private void chooseFolder() {
        dialogs.chooseFolder("Folder with renders", renders.folderProperty().get()).ifPresent(renders::search);
    }

    private void show(Entry entry) {
        chosen.setVisible(entry != null);
        if (entry == null) {
            return;
        }
        boolean usable = entry.render() != null;
        name.setText(entry.name());
        details.setText(StoredRenders.describe(entry));
        ColorChoice before = colors.getValue();
        colors.getItems().setAll(usable ? StoredRenders.colorChoices(entry, model.state()) : List.of());
        colors.getSelectionModel().select(colors.getItems().contains(before) ? before
                : colors.getItems().isEmpty() ? null : colors.getItems().getFirst());
        colors.setDisable(!usable);
        start.setText(usable && !entry.render().isComplete() ? "Continue rendering" : "Write image");
        start.setDisable(!usable || !entry.writable() || exports.isBusy());
        load.setDisable(!usable);
        Settings.show(busy, usable && exports.isBusy());
    }

    private void start() {
        Entry entry = selected();
        if (exports.start(entry.render(), colors.getValue().coloring())) {
            dialog.close();
        }
    }

    /** Two lines: the name of the folder, and how far the render is. */
    private static final class EntryCell extends ListCell<Entry> {

        private final Label name = new Label();
        private final Label state = new Label();
        private final VBox lines = new VBox(name, state);

        EntryCell() {
            state.getStyleClass().add("hint");
            graphicProperty().bind(Bindings.when(emptyProperty()).then((VBox) null).otherwise(lines));
        }

        @Override
        protected void updateItem(Entry entry, boolean empty) {
            super.updateItem(entry, empty);
            if (entry != null && !empty) {
                name.setText(entry.name());
                state.setText(entry.state() + (entry.render() == null ? ""
                        : ", " + ExportText.size(entry.render().settings().size())));
            }
        }
    }
}

package lu.unreal.newtonfractals.app;

import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.event.ActionEvent;
import javafx.geometry.Orientation;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Window;
import javafx.util.Duration;
import lu.unreal.newtonfractals.coloring.ColorModel;
import lu.unreal.newtonfractals.storage.RenderSettings;

import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.function.BiConsumer;
import java.util.function.DoublePredicate;
import java.util.function.Supplier;

import static lu.unreal.newtonfractals.app.Settings.row;

/**
 * Asks how the final render is to be made. The main window stays usable, so that the view can still be moved within the
 * frame of the image. There is one dialog, which is opened again and again.
 */
final class ExportDialog {

    /** Usually the disk has answered long before. Saying at once that it is being asked would only flicker. */
    private static final Duration PATIENCE = Duration.millis(400);
    /** The style of a button that cannot be used for a moment, but does not look different yet. */
    private static final String CHECKING = "checking";
    private static final ButtonType START = new ButtonType("Start rendering", ButtonData.OK_DONE);

    private final ExplorerModel model;
    private final ExportForm form;
    private final Dialogs dialogs;
    private final Supplier<Window> owner;

    private final Dialog<Void> dialog = new Dialog<>();
    private final ComboBox<PrintSize.Unit> unit = new ComboBox<>();
    private final NumberField width;
    private final NumberField height;
    private final NumberField dpi;
    private final Label dpiLabel;
    private final Label base = new Label();
    private final TextField name = new TextField();
    private final Label sizeNote = note("export-size-note", "hint");
    private final Label content = note("export-content", "hint");
    private final Button useShape;
    private final Label folderNote = note("export-folder-note", "notice");
    private final Label space = note("export-space", "hint");
    private final Label refusal = note("export-refusal", "warning");
    private final FittingScrollPane scroller;
    private final PauseTransition patience = new PauseTransition(PATIENCE);
    private boolean patienceIsOver;
    /** While true, controls change because of the form and not because of the user. */
    private boolean showing;

    ExportDialog(ExplorerModel model, ExportForm form, Dialogs dialogs, Supplier<Window> owner) {
        this.model = model;
        this.form = form;
        this.dialogs = dialogs;
        this.owner = owner;

        unit.setId("export-unit");
        unit.getItems().setAll(PrintSize.Unit.values());
        unit.setConverter(Settings.converter(PrintSize.Unit::label));
        unit.setMaxWidth(Double.MAX_VALUE);
        unit.setOnAction(event -> {
            if (!showing) {
                form.setUnit(unit.getValue());
            }
        });
        width = sizeField("export-width", form::width, form::setWidth);
        height = sizeField("export-height", form::height, form::setHeight);
        dpi = new NumberField("export-dpi", model, () -> String.valueOf(form.dpi()), text -> {
            OptionalInt value = Numbers.parseInteger(text);
            return value.isPresent() && form.setDpi(value.getAsInt());
        });
        dpi.setTooltip(new Tooltip("Dots per inch on paper, 1 to " + RenderSettings.MAX_DPI));
        useShape = Settings.button("export-use-shape", "Use the shape of the view", form::useShapeOfView);

        GridPane size = Settings.rows(row("Resolution", new ResolutionBox("export-screen", model, owner, form::setResolution)),
                row("Unit", unit), row("Width", width), row("Height", height), row("Dots per inch", dpi));
        dpiLabel = (Label) size.getChildren().stream().filter(node -> node instanceof Label label && label.getLabelFor() == dpi)
                .findFirst().orElseThrow();
        Node quality = Settings.rows(Settings.quality("export-", model, () -> model.state().finalQuality(),
                model::setFinalQuality));
        ComboBox<ColorModel> colors = Settings.choice("export-color-model", model, model.coloring().models(),
                ColorModel::displayName, () -> model.coloring().model(), model::setColorModel);

        VBox sections = new VBox(
                Settings.section("Size", size, sizeNote, content, useShape),
                Settings.section("Quality and colors", quality, Settings.rows(row("Color model", colors))),
                Settings.section("Folder", folderRows(), folderNote, space));
        sections.getStyleClass().add("dialog-sections");

        DialogPane pane = new DialogPane() {
            /** Without this, the height of the window is measured as if no text was wrapped. */
            @Override
            public Orientation getContentBias() {
                return Orientation.HORIZONTAL;
            }
        };
        dialog.setDialogPane(pane);
        pane.setId("export-dialog");
        scroller = new FittingScrollPane(sections);
        scroller.setId("export-scroller");
        VBox.setVgrow(scroller, Priority.ALWAYS);
        pane.setContent(new VBox(scroller, refusal));
        pane.getButtonTypes().addAll(START, ButtonType.CLOSE);
        Button start = startButton();
        start.setId("export-start");
        // The dialog closes unless this event is consumed.
        start.addEventFilter(ActionEvent.ACTION, event -> {
            if (!form.start()) {
                event.consume();
            }
        });
        dialog.setTitle("Export image");
        dialog.initModality(Modality.NONE);
        dialog.setOnHidden(event -> {
            patience.stop();
            patienceIsOver = false;
            form.close();
        });
        patience.setOnFinished(event -> {
            patienceIsOver = true;
            showThatItIsChecking();
            fitToScreen();
        });
        form.summaryProperty().subscribe(this::show);
    }

    /** Opens the dialog, or brings it to the front. */
    void open() {
        if (dialog.isShowing()) {
            dialog.getDialogPane().getScene().getWindow().requestFocus();
            return;
        }
        if (dialog.getOwner() == null) {
            dialog.initOwner(owner.get());
        }
        form.open();
        show(form.summary());
        dialog.show();
        // Over the sidebar, so that the frame in the preview can be seen.
        Window main = owner.get();
        dialog.setX(main.getX() + Math.max(0, main.getWidth() - dialog.getWidth() - 24));
        dialog.setY(main.getY() + 48);
        fitToScreen();
        width.requestFocus();
        width.selectAll();
    }

    void close() {
        dialog.close();
    }

    private Button startButton() {
        return (Button) dialog.getDialogPane().lookupButton(START);
    }

    private NumberField sizeField(String id, Supplier<Double> current, DoublePredicate change) {
        NumberField field = new NumberField(id, model, () -> Numbers.exact(current.get()), text -> {
            OptionalDouble value = Numbers.parseDecimal(text);
            return value.isPresent() && change.test(value.getAsDouble());
        });
        model.stateProperty().subscribe(state -> field.refresh());
        return field;
    }

    private Node folderRows() {
        base.setId("export-base-folder");
        base.setMaxWidth(Double.MAX_VALUE);
        base.setTextOverrun(OverrunStyle.CENTER_ELLIPSIS);
        HBox.setHgrow(base, Priority.ALWAYS);
        Button choose = Settings.button("export-choose-folder", "Choose...", () -> dialogs
                .chooseFolder("Folder for renders", form.baseFolder()).ifPresent(form::setBaseFolder));
        choose.setMinWidth(Button.USE_PREF_SIZE);
        choose.setMaxWidth(Button.USE_PREF_SIZE);
        HBox location = new HBox(base, choose);
        location.getStyleClass().add("slider-row");

        name.setId("export-folder-name");
        name.setTooltip(new Tooltip("Every render has a folder of its own, for its tiles and images"));
        name.textProperty().subscribe((before, after) -> {
            if (!showing) {
                form.setFolderName(after);
            }
        });
        return Settings.rows(row("Save in", location), row("Name", name));
    }

    private static Label note(String id, String style) {
        Label label = new Label();
        label.setId(id);
        label.getStyleClass().add(style);
        label.setWrapText(true);
        label.setMinHeight(Label.USE_PREF_SIZE);
        return label;
    }

    private void show(ExportForm.Summary summary) {
        showing = true;
        unit.setValue(form.unit());
        List.of(width, height, dpi).forEach(NumberField::refresh);
        Settings.show(dpi, form.unit().isLength());
        Settings.show(dpiLabel, form.unit().isLength());
        base.setText(form.baseFolder().toString());
        base.setTooltip(new Tooltip(form.baseFolder().toString()));
        if (!name.isFocused() && !name.getText().equals(form.folderName())) {
            name.setText(form.folderName());
        }
        showing = false;

        useShape.setDisable(!form.differsFromView());
        BiConsumer<Label, String> showNote = (label, text) -> {
            label.setText(text);
            Settings.show(label, !text.isEmpty());
        };
        showNote.accept(sizeNote, summary.sizeNote());
        showNote.accept(content, summary.content());
        showNote.accept(folderNote, summary.folderNote());
        showNote.accept(space, summary.space());
        showNote.accept(refusal, summary.refusal());
        space.getStyleClass().setAll("label", summary.spaceIsShort() ? "warning" : "hint");
        Button start = startButton();
        start.setDisable(summary.action() == null);
        start.getStyleClass().remove(CHECKING);
        if (summary.action() != null) {
            start.setText(summary.action().label());
        }
        if (!summary.checking()) {
            patience.stop();
            patienceIsOver = false;
        } else if (patienceIsOver) {
            showThatItIsChecking();
        } else {
            start.getStyleClass().add(CHECKING);
            if (patience.getStatus() != Animation.Status.RUNNING) {
                patience.playFromStart();
            }
        }
        fitToScreen();
    }

    /** Replaces what was known about the folder before. */
    private void showThatItIsChecking() {
        space.setText("Checking the folder...");
        space.getStyleClass().setAll("label", "hint");
        Settings.show(space, true);
        Settings.show(folderNote, false);
        Settings.show(refusal, false);
        startButton().getStyleClass().remove(CHECKING);
    }

    /** Makes the dialog as high as its content, but keeps all of it on the screen. The buttons are always visible. */
    private void fitToScreen() {
        if (!dialog.isShowing()) {
            return;
        }
        DialogPane pane = dialog.getDialogPane();
        Window window = pane.getScene().getWindow();
        Rectangle2D screen = Screens.of(window).getVisualBounds();
        pane.applyCss(); // the size of the letters depends on the style
        scroller.limit(Double.MAX_VALUE);
        double wanted = scroller.prefHeight(scroller.getWidth());
        double others = window.getHeight() - pane.getScene().getHeight() + pane.prefHeight(pane.getWidth()) - wanted;
        double available = screen.getHeight() - others;
        scroller.limit(available);
        // By itself, the bar could stay without need: it leaves less width, so that a text needs one more line.
        scroller.setVbarPolicy(wanted > available ? ScrollPane.ScrollBarPolicy.ALWAYS : ScrollPane.ScrollBarPolicy.NEVER);
        window.setX(Math.max(screen.getMinX(), Math.min(window.getX(), screen.getMaxX() - window.getWidth())));
        window.setY(Math.max(screen.getMinY(),
                Math.min(window.getY(), screen.getMaxY() - others - Math.min(wanted, available))));
        window.sizeToScene();
    }

    /** Is as high as its content, up to a limit. */
    private static final class FittingScrollPane extends ScrollPane {

        private double limit = Double.MAX_VALUE;

        FittingScrollPane(Region content) {
            super(content);
            setFitToWidth(true);
            setHbarPolicy(ScrollBarPolicy.NEVER);
        }

        void limit(double height) {
            limit = height;
            requestLayout(); // forgets the preferred height
        }

        /** The height depends on the width, because long texts are wrapped. */
        @Override
        public Orientation getContentBias() {
            return Orientation.HORIZONTAL;
        }

        @Override
        protected double computePrefHeight(double width) {
            double inside = width < 0 ? width : width - snappedLeftInset() - snappedRightInset();
            return Math.min(limit, snappedTopInset() + getContent().prefHeight(inside) + snappedBottomInset());
        }
    }
}

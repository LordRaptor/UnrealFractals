package lu.unreal.newtonfractals.app;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import lu.unreal.newtonfractals.app.JobStatus.Phase;
import lu.unreal.newtonfractals.storage.StorageException;

import java.util.List;

/** Shows the final render that is running or has ended, with buttons for what can be done now. Hidden if there is none. */
final class JobPanel extends VBox {

    private final Label title = new Label();
    private final Label folder = new Label();
    private final ProgressBar bar = new ProgressBar();
    private final Label text = new Label();
    private final Button dismiss = new Button("×");
    private final Button pause;
    private final Button resume;
    private final Button cancel;
    private final Button openImage;
    private final Button showInFolder;

    JobPanel(ExportModel exports, FileViewer files) {
        setId("job-panel");
        getStyleClass().add("job-panel");
        title.setId("job-title");
        title.getStyleClass().add("section-title");
        title.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(title, Priority.ALWAYS);
        dismiss.setId("job-dismiss");
        dismiss.getStyleClass().add("quiet-button");
        dismiss.setTooltip(new Tooltip("Hide this. The files stay."));
        dismiss.setOnAction(event -> exports.dismiss());
        folder.setId("job-folder");
        folder.getStyleClass().add("hint");
        bar.setId("job-progress");
        bar.setMaxWidth(Double.MAX_VALUE);
        text.setId("job-text");
        text.setWrapText(true);
        text.setMinHeight(USE_PREF_SIZE);

        pause = button("job-pause", "Pause", exports::pause);
        resume = button("job-resume", "Continue", exports::resume);
        cancel = button("job-cancel", "Cancel", exports::cancel);
        openImage = button("job-open-image", "Open image", () -> files.open(exports.status().image()));
        showInFolder = button("job-show-in-folder", "Show in folder", () -> {
            JobStatus status = exports.status();
            if (status.image() != null) {
                files.showInFolder(status.image());
            } else {
                files.open(status.folder());
            }
        });
        FlowPane buttons = new FlowPane(pause, resume, cancel, openImage, showInFolder);
        buttons.getStyleClass().add("button-row");
        HBox header = new HBox(title, dismiss);
        header.getStyleClass().add("job-header");
        getChildren().addAll(header, folder, bar, text, buttons);
        exports.statusProperty().subscribe(this::show);
    }

    private static Button button(String id, String label, Runnable action) {
        Button button = Settings.button(id, label, action);
        button.setMaxWidth(Region.USE_PREF_SIZE);
        return button;
    }

    private void show(JobStatus status) {
        Phase phase = status.phase();
        Settings.show(this, phase != Phase.NONE);
        if (phase == Phase.NONE) {
            return;
        }
        title.setText(title(phase));
        folder.setText(status.folder() == null ? "" : status.folder().getFileName().toString());
        folder.setTooltip(status.folder() == null ? null : new Tooltip(status.folder().toString()));
        bar.setProgress(status.total() == 0 ? ProgressBar.INDETERMINATE_PROGRESS : (double) status.done() / status.total());
        text.setText(text(status));

        boolean damaged = status.failure() instanceof StorageException e
                && e.problem() == StorageException.Problem.INCOMPLETE;
        resume.setText(phase == Phase.FAILED ? damaged ? "Repair" : "Try again" : status.allTilesDone() ? "Write image" : "Continue");
        List<Node> useful = switch (phase) {
            case NONE, STOPPING -> List.of();
            case PREPARING, WRITING_IMAGE -> List.of(cancel);
            case CHECKING, CALCULATING -> List.of(pause, cancel);
            case PAUSED -> List.of(resume, cancel, showInFolder);
            case FINISHED -> List.of(openImage, showInFolder);
            case CANCELLED -> List.of(resume, showInFolder);
            case FAILED -> status.folder() == null ? List.of(resume) : List.of(resume, showInFolder);
        };
        for (Node button : List.of(pause, resume, cancel, openImage, showInFolder)) {
            Settings.show(button, useful.contains(button));
        }
        Settings.show(dismiss, !phase.isBusy() && phase != Phase.PAUSED);
        Settings.show(folder, status.folder() != null);
        Settings.show(bar, phase.isBusy() || phase == Phase.PAUSED);
    }

    private static String title(Phase phase) {
        return switch (phase) {
            case NONE -> "";
            case PREPARING -> "Preparing the render";
            case CHECKING -> "Checking stored tiles";
            case CALCULATING -> "Rendering";
            case STOPPING -> "Stopping";
            case PAUSED -> "Render paused";
            case WRITING_IMAGE -> "Writing the image";
            case FINISHED -> "Image finished";
            case CANCELLED -> "Render cancelled";
            case FAILED -> "Render not finished";
        };
    }

    static String text(JobStatus status) {
        String tiles = ExportText.tiles(status.done(), status.total());
        String remaining = ExportText.remaining(status.remaining());
        return switch (status.phase()) {
            case NONE, PREPARING -> "";
            case CHECKING, CALCULATING -> status.total() == 0 ? "" : tiles + (remaining.isEmpty() ? "" : ", " + remaining);
            case STOPPING -> "Finishing the current tiles...";
            case PAUSED -> tiles + " finished";
            case WRITING_IMAGE -> status.total() == 0 ? "" : status.done() * 100 / status.total() + "%"
                    + (remaining.isEmpty() ? "" : ", " + remaining);
            case FINISHED -> status.image().getFileName().toString();
            case CANCELLED -> status.total() == 0 ? "Nothing was calculated yet."
                    : (status.allTilesDone() ? "All tiles are finished and kept, only the image was not written."
                    : tiles + " finished. They are kept in the folder.") + " Continue here, or later with \"Open render\".";
            case FAILED -> ExportText.describe(status.failure());
        };
    }
}

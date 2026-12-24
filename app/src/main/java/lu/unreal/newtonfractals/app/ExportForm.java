package lu.unreal.newtonfractals.app;

import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import lu.unreal.newtonfractals.app.RenderFolders.Found;
import lu.unreal.newtonfractals.app.RenderFolders.Use;
import lu.unreal.newtonfractals.export.ImageExport;
import lu.unreal.newtonfractals.files.FileNames;
import lu.unreal.newtonfractals.scene.ImageSize;
import lu.unreal.newtonfractals.storage.DiskEstimate;
import lu.unreal.newtonfractals.storage.RenderSettings;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.OptionalInt;
import java.util.concurrent.CancellationException;
import java.util.function.Supplier;

/**
 * What the export dialog shows and does. Size, quality and colors are those of the scene, so they are kept in the
 * {@link ExplorerModel}. Here are the unit of the size, the folder, and what is found out about them.
 *
 * <p>Whatever changes, {@link #update} is called. It answers at once what it can, and looks at the disk in the background.
 */
final class ExportForm {

    /** What the start button would do. */
    enum Action {
        START("Start rendering"), CONTINUE("Continue rendering"), WRITE_IMAGE("Write image");

        private final String label;

        Action(String label) {
            this.label = label;
        }

        String label() {
            return label;
        }
    }

    /**
     * Everything to show about the current input.
     *
     * @param sizeNote     the size in the other unit, and how much there is to calculate
     * @param content      which part of the fractal the image contains
     * @param folder       where the render goes, or null if that is not known yet
     * @param folderNote   what is already in the folder, or an empty text
     * @param space        the space on the disk, or an empty text
     * @param spaceIsShort whether the render may not fit
     * @param checking     whether the disk is still being asked. Until then, the texts about it are those from before
     * @param action       what can be started, or null if nothing can
     * @param refusal      why nothing can be started, or an empty text
     */
    record Summary(String sizeNote, String content, Path folder, String folderNote, String space, boolean spaceIsShort,
                   boolean checking, Action action, String refusal) {
    }

    private record Question(RenderFolders.Choice choice, RenderSettings settings) {
    }

    /** What the disk says. The estimate is null if there is a problem with the disk. */
    private record Answer(Question question, Found found, DiskEstimate estimate, String diskProblem) {
    }

    private static final String DEFAULT_STEM = "newton";

    private final ExplorerModel model;
    private final ExportModel exports;
    private final UserSettings settings;
    private final Background background;
    /** The name of the file of the scene, or an empty text. */
    private final Supplier<String> sceneName;
    private final Supplier<LocalDate> today;
    private final ReadOnlyObjectWrapper<Summary> summary;

    private boolean open;
    /** What was typed as a print size; null if the size in pixels is what counts. */
    private PrintSize typedPrint;
    /** Null until the user types a name. */
    private String typedName;
    /** The folder of the last render or of the one that was opened. */
    private Path preferred;
    private Answer answer;
    /** The newest question; null if there is none. A search for another one gives up. */
    private volatile Question wanted;
    private boolean asking;

    ExportForm(ExplorerModel model, ExportModel exports, UserSettings settings, Background background,
               Supplier<String> sceneName, Supplier<LocalDate> today) {
        this.model = model;
        this.exports = exports;
        this.settings = settings;
        this.background = background;
        this.sceneName = sceneName;
        this.today = today;
        summary = new ReadOnlyObjectWrapper<>(new Summary("", "", null, "", "", false, false, null, ""));
        model.stateProperty().subscribe(state -> update());
        model.geometryProperty().subscribe(geometry -> update());
        exports.statusProperty().subscribe(this::statusChanged);
    }

    ReadOnlyObjectProperty<Summary> summaryProperty() {
        return summary.getReadOnlyProperty();
    }

    Summary summary() {
        return summary.get();
    }

    /** Begins to answer questions, and shows the frame of the image in the preview. */
    void open() {
        open = true;
        typedName = null;
        answer = null;
        model.showExportFrame(true);
        update();
    }

    void close() {
        open = false;
        wanted = null;
        model.showExportFrame(false);
    }

    /** Suggests this folder as long as it contains exactly the render to be made. */
    void prefer(Path folder) {
        preferred = folder;
    }

    private void statusChanged(JobStatus status) {
        if (status.folder() != null) {
            preferred = status.folder();
        }
        if (!status.isBusy()) {
            answer = null; // the folder has changed
        }
        update();
    }

    // Size

    PrintSize.Unit unit() {
        return settings.sizeUnit();
    }

    void setUnit(PrintSize.Unit unit) {
        settings.setSizeUnit(unit);
        update();
    }

    int dpi() {
        return settings.dpi();
    }

    /** A print keeps its size on paper, so the number of pixels changes. */
    boolean setDpi(int dpi) {
        if (dpi < 1 || dpi > RenderSettings.MAX_DPI) {
            return false;
        }
        PrintSize resized = print().withDpi(dpi);
        if (unit().isLength() && resized.pixels().isEmpty()) {
            return false;
        }
        settings.setDpi(dpi);
        if (unit().isLength()) {
            setPrint(resized);
        }
        update();
        return true;
    }

    /** In the current unit, rounded so that it is easy to read. */
    double width() {
        return unit().isLength() ? inUnit(print().widthCm()) : model.state().outputSize().width();
    }

    double height() {
        return unit().isLength() ? inUnit(print().heightCm()) : model.state().outputSize().height();
    }

    private double inUnit(double centimeters) {
        return Math.round(unit().fromCentimeters(centimeters) * 100) / 100.0;
    }

    /** @return false if there can be no such image */
    boolean setWidth(double width) {
        return unit().isLength() ? setPrint(print().withWidthCm(unit().toCentimeters(width)))
                : setPixels(width, model.state().outputSize().height());
    }

    boolean setHeight(double height) {
        return unit().isLength() ? setPrint(print().withHeightCm(unit().toCentimeters(height)))
                : setPixels(model.state().outputSize().width(), height);
    }

    private boolean setPixels(double width, double height) {
        int wholeWidth = (int) width;
        int wholeHeight = (int) height;
        if (wholeWidth != width || wholeHeight != height || !ImageSize.isSide(wholeWidth) || !ImageSize.isSide(wholeHeight)) {
            return false;
        }
        model.setOutputSize(new ImageSize(wholeWidth, wholeHeight));
        return true;
    }

    /** Takes the size of a screen. That is a number of pixels, so it is shown as such. */
    void setResolution(ImageSize size) {
        settings.setSizeUnit(PrintSize.Unit.PIXELS);
        model.setOutputSize(size);
        update();
    }

    /** What was typed, unless the number of pixels was changed elsewhere since then. */
    private PrintSize print() {
        ImageSize pixels = model.state().outputSize();
        boolean current = typedPrint != null && typedPrint.dpi() == dpi()
                && typedPrint.pixels().filter(pixels::equals).isPresent();
        return current ? typedPrint : PrintSize.of(pixels, dpi());
    }

    private boolean setPrint(PrintSize print) {
        if (print.pixels().isEmpty()) {
            return false;
        }
        typedPrint = print;
        model.setOutputSize(print.pixels().get());
        return true;
    }

    /** Changes the height so that the image contains exactly what the view does. */
    void useShapeOfView() {
        int width = model.state().outputSize().width();
        long height = Math.clamp(Math.round(width / model.viewRatio()), 1, ImageSize.MAX_SIDE);
        model.setOutputSize(new ImageSize(width, (int) height));
    }

    /** Whether {@link #useShapeOfView} would change something. */
    boolean differsFromView() {
        ImageSize size = model.state().outputSize();
        return size.height() != Math.round(size.width() / model.viewRatio());
    }

    // Folder

    /** Contains the folder of the render. */
    Path baseFolder() {
        Path folder = summary().folder();
        return typedName == null && folder != null && folder.getParent() != null ? folder.getParent() : settings.renderFolder();
    }

    void setBaseFolder(Path folder) {
        settings.setRenderFolder(folder);
        preferred = null;
        update();
    }

    /** The name of the folder of the render: what was typed, or a suggestion. */
    String folderName() {
        Path folder = summary().folder();
        return typedName != null ? typedName : folder == null ? "" : folder.getFileName().toString();
    }

    /** @param name an empty one brings back the suggestion */
    void setFolderName(String name) {
        typedName = name.isBlank() ? null : name;
        update();
    }

    private String stem() {
        String name = sceneName.get().replaceFirst("(?i)\\.json$", "").strip();
        return (FileNames.isPortable(name) ? name : DEFAULT_STEM) + "-" + today.get();
    }

    // Questions and answers

    /** Starts what the summary says. Returns false if that is not possible. */
    boolean start() {
        update();
        if (summary().action() == null) {
            return false;
        }
        Question question = new Question(choice(), renderSettings());
        SceneState scene = model.state();
        settings.setFinalRender(scene.outputSize(), scene.finalQuality());
        settings.save();
        return exports.start(new ExportModel.Request(question.choice(), question.settings(), scene.coloringWithRoots()));
    }

    private RenderFolders.Choice choice() {
        return new RenderFolders.Choice(settings.renderFolder(), typedName, stem(), preferred);
    }

    /** @throws IllegalArgumentException with a message for the user if this view cannot be rendered */
    private RenderSettings renderSettings() {
        OptionalInt dpi = unit().isLength() ? OptionalInt.of(dpi()) : OptionalInt.empty();
        return model.state().renderSettings(dpi);
    }

    private void update() {
        if (!open) {
            return;
        }
        String refusal = "";
        Question question = null;
        if (model.roots().isEmpty()) {
            refusal = "There are no roots, so the image would be empty.";
        } else {
            try {
                question = new Question(choice(), renderSettings());
            } catch (IllegalArgumentException e) {
                refusal = ExportText.sentence(e.getMessage()) + " Zoom out, or choose a smaller size or fewer samples.";
            }
        }
        if (typedName != null && !FileNames.isPortable(typedName)) {
            refusal = "This cannot be the name of a folder.";
            question = null;
        }
        if (question != null && !question.equals(wanted)) {
            wanted = question; // which ends the search for an older one
        }
        if (question != null && (answer == null || !answer.question().equals(question))) {
            ask(wanted);
        }
        show(refusal, question);
    }

    private void ask(Question question) {
        if (asking) {
            return; // the newest question is asked when the answer arrives
        }
        asking = true;
        background.run(() -> find(question), found -> {
            asking = false;
            answer = found;
            update();
        }, failure -> {
            asking = false;
            if (failure instanceof CancellationException) {
                update();
                return;
            }
            answer = new Answer(question, new Found(settings.renderFolder(), Use.REFUSED, null, ExportText.describe(failure)),
                    null, "");
            update();
        });
    }

    private Answer find(Question question) {
        Found found = RenderFolders.find(question.choice(), question.settings(),
                List.of(question.settings().definition().fractal()), () -> question != wanted);
        try {
            return new Answer(question, found, DiskEstimate.of(question.settings(), found.folder()), "");
        } catch (IOException e) {
            return new Answer(question, found, null, "The disk of this folder cannot be used. Choose another folder.");
        }
    }

    /** @param question what the disk has to answer; null if there already is a reason to refuse */
    private void show(String refusal, Question question) {
        ImageSize size = model.state().outputSize();
        String sizeNote = (unit().isLength() ? ExportText.size(size) + " pixels" : ExportText.print(size, dpi()))
                + ", " + ExportText.samples(size, model.state().finalQuality());
        String content = ExportText.content((double) size.width() / size.height(), model.viewRatio());
        boolean checking = question != null && (answer == null || !answer.question().equals(question));
        if (answer == null || question == null) {
            Path folder = answer == null ? summary().folder() : answer.found().folder();
            summary.set(new Summary(sizeNote, content, folder, "", "", false, checking, null, refusal));
            return;
        }
        Found found = answer.found();
        Action action = switch (found.use()) {
            case NEW -> Action.START;
            case CONTINUE -> Action.CONTINUE;
            case COMPLETE -> Action.WRITE_IMAGE;
            case REFUSED -> null;
        };
        String folderNote = switch (found.use()) {
            case NEW, REFUSED -> "";
            case CONTINUE -> "This folder already contains this render, with "
                    + ExportText.tiles(found.render().tilesDone(), found.render().tilesTotal()) + " finished.";
            case COMPLETE -> "This folder already contains this render, so only the image has to be written.";
        };
        String problem = !refusal.isEmpty() ? refusal : found.use() == Use.REFUSED ? found.problem() : answer.diskProblem();
        if (problem.isEmpty() && exports.isBusy()) {
            problem = "Another render is running. Wait until it is finished, or cancel it, before starting this one.";
        }
        String space = "";
        boolean isShort = false;
        if (checking) { // the size of the image is new, but the rest is not known yet
            space = summary().space();
            isShort = summary().spaceIsShort();
        } else if (answer.estimate() != null) {
            long image = ImageExport.maxImageBytes(size);
            long needed = (long) Math.ceil(answer.estimate().maxTileBytes() * missingShare(found)) + image;
            long expected = needed / 4; // see DiskEstimate and docs/benchmarks/export.md
            long free = answer.estimate().freeBytes();
            isShort = needed > free;
            space = "Needs about " + ExportText.bytes(expected) + ", at most " + ExportText.bytes(needed) + ". "
                    + ExportText.bytes(free) + " are free." + (expected > free ? " That is not enough."
                    : isShort ? " That may not be enough." : "");
        }
        summary.set(new Summary(sizeNote, content, found.folder(), folderNote, space, isShort, checking,
                problem.isEmpty() && !checking ? action : null, problem));
    }

    /** How much of the render is still to be calculated, from 0 to 1. */
    private static double missingShare(Found found) {
        return found.render() == null ? 1 : 1 - (double) found.render().tilesDone() / found.render().tilesTotal();
    }
}

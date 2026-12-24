package lu.unreal.newtonfractals.app;

import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import lu.unreal.newtonfractals.app.JobStatus.Phase;
import lu.unreal.newtonfractals.coloring.Coloring;
import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.engine.RenderOutcome;
import lu.unreal.newtonfractals.export.ImageExport;
import lu.unreal.newtonfractals.fractal.Fractal;
import lu.unreal.newtonfractals.job.Job;
import lu.unreal.newtonfractals.job.Progress;
import lu.unreal.newtonfractals.job.Progress.Step;
import lu.unreal.newtonfractals.storage.RenderSettings;
import lu.unreal.newtonfractals.storage.StorageException;
import lu.unreal.newtonfractals.storage.StorageException.Problem;
import lu.unreal.newtonfractals.storage.StoredRender;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Runs the final render in the background, one at a time: prepares its folder, calculates its tiles and writes the image.
 *
 * <p>Use it only on the JavaFX thread. Everything slow happens on other threads, whose results come back to it. A render is
 * a snapshot, so exploring further does not change it.
 */
final class ExportModel {

    /**
     * What to render.
     *
     * @param coloring for the image; also saved with the render
     */
    record Request(RenderFolders.Choice folder, RenderSettings settings, Coloring coloring) {
    }

    /** Finds or creates the folder of a render. */
    @FunctionalInterface
    private interface Preparation {
        /** @throws CancellationException if cancelled */
        StoredRender run(Cancellation cancel) throws IOException;
    }

    /** What was asked for while a step was still running. */
    private enum Stop {
        NO, PAUSE, CANCEL
    }

    /** One render from its start until it is finished or replaced by another one. */
    private static final class Run {
        /** Repeated by "Try again" if it fails. */
        final Preparation preparation;
        final Coloring coloring;
        final OptionalInt dpi;
        /** Null until it is prepared. */
        StoredRender render;
        /** The step in progress; null if there is none, or if it is only about to start. */
        Job job;
        /** Also read by the threads that prepare it. */
        volatile Stop stop = Stop.NO;

        Run(Preparation preparation, Coloring coloring, OptionalInt dpi) {
            this.preparation = preparation;
            this.coloring = coloring;
            this.dpi = dpi;
        }
    }

    private final Background background;
    private final List<? extends Fractal<?>> known;
    private final ReadOnlyObjectWrapper<JobStatus> status = new ReadOnlyObjectWrapper<>(JobStatus.NONE);
    private Run run;
    /** Completed when nothing is running any more; null if nobody waits for that. */
    private CompletableFuture<Void> idle;

    /** @param known the fractals that can be in an existing render */
    ExportModel(Background background, List<? extends Fractal<?>> known) {
        this.background = background;
        this.known = known;
    }

    ReadOnlyObjectProperty<JobStatus> statusProperty() {
        return status.getReadOnlyProperty();
    }

    JobStatus status() {
        return status.get();
    }

    boolean isBusy() {
        return status().isBusy();
    }

    /**
     * Starts a render, or continues it if its folder already contains exactly this one. Replaces one that is paused, whose
     * tiles stay in their folder.
     *
     * @return false if another one is running
     */
    boolean start(Request request) {
        return start(new Run(cancel -> prepare(request, cancel), request.coloring(), request.settings().dpi()));
    }

    /** Continues an existing render, or only writes its image if it is complete. The colors are not saved with it. */
    boolean start(StoredRender render, Coloring coloring) {
        return start(new Run(cancel -> render, coloring, render.settings().dpi()));
    }

    private boolean start(Run newRun) {
        if (isBusy()) {
            return false;
        }
        run = newRun;
        prepare();
        return true;
    }

    private StoredRender prepare(Request request, Cancellation cancel) throws IOException {
        RenderFolders.Found found = RenderFolders.find(request.folder(), request.settings(), known, cancel);
        return switch (found.use()) {
            case NEW -> StoredRender.create(found.folder(), request.settings(), request.coloring());
            case CONTINUE, COMPLETE -> {
                found.render().saveColoring(request.coloring());
                yield found.render();
            }
            case REFUSED -> throw new StorageException(Problem.NAME_TAKEN, found.folder() + "\n" + found.problem());
        };
    }

    /** Stops calculating until {@link #resume}. Writing an image cannot be paused. */
    void pause() {
        if (status().phase() == Phase.CHECKING || status().phase() == Phase.CALCULATING) {
            stop(Stop.PAUSE);
        }
    }

    /** Goes on after a pause, a cancellation or a failure. Damaged tiles are calculated again. */
    void resume() {
        if (run == null || isBusy() || status().phase() == Phase.FINISHED) {
            return;
        }
        run.stop = Stop.NO;
        if (run.render == null) {
            prepare();
        } else {
            calculateOrWrite();
        }
    }

    /** Ends the render. Its finished tiles stay in the folder. */
    void cancel() {
        if (status().phase() == Phase.PAUSED) {
            show(Phase.CANCELLED);
        } else if (isBusy()) {
            stop(Stop.CANCEL);
        }
    }

    private void stop(Stop how) {
        run.stop = how;
        show(Phase.STOPPING);
        if (run.job != null) {
            run.job.cancel();
        }
    }

    /** Forgets a render that has ended, so that there is nothing to show any more. */
    void dismiss() {
        if (!isBusy()) {
            run = null;
            status.set(JobStatus.NONE);
        }
    }

    /** Cancels what is running. The result completes on the JavaFX thread as soon as nothing uses the folder any more. */
    CompletableFuture<Void> shutDown() {
        if (!isBusy()) {
            return CompletableFuture.completedFuture(null);
        }
        if (idle == null) {
            idle = new CompletableFuture<>();
        }
        cancel();
        return idle;
    }

    // The steps. Each one ends in the next one, or in a phase that is not busy.

    private void prepare() {
        Run current = run;
        status.set(new JobStatus(Phase.PREPARING, null, 0, 0, Optional.empty(), null, null));
        background.run(() -> current.preparation.run(() -> current.stop != Stop.NO), render -> {
            current.render = render;
            calculateOrWrite();
        }, this::fail);
    }

    private void calculateOrWrite() {
        if (run.stop == Stop.CANCEL) {
            show(Phase.CANCELLED);
        } else if (run.render.isComplete()) {
            writeImage();
        } else {
            calculate();
        }
    }

    private void calculate() {
        // The first report can take a moment, because it comes after looking for the tiles.
        set(new JobStatus(run.render.tilesDone() > 0 ? Phase.CHECKING : Phase.CALCULATING, run.render.directory(), 0, 0,
                Optional.empty(), null, null));
        follow(run.render.calculate(progressTo(Phase.CHECKING, Phase.CALCULATING)), () -> {
            if (run.stop == Stop.PAUSE) {
                run.stop = Stop.NO; // too late, there is nothing left to pause
            }
            calculateOrWrite();
        });
    }

    private void writeImage() {
        Run current = run;
        show(Phase.WRITING_IMAGE);
        background.run(() -> ImageExport.freeFileName(current.render, current.coloring), name -> {
            if (current.stop == Stop.CANCEL) {
                show(Phase.CANCELLED);
                return;
            }
            Job job = ImageExport.start(current.render, current.coloring, current.dpi, name, false,
                    progressTo(null, Phase.WRITING_IMAGE));
            follow(job, () -> {
                JobStatus last = status();
                set(new JobStatus(Phase.FINISHED, last.folder(), last.total(), last.total(), Optional.empty(),
                        current.render.imageDirectory().resolve(name), null));
            });
        }, this::fail);
    }

    private void follow(Job job, Runnable completed) {
        run.job = job;
        job.completion().thenAccept(outcome -> background.uiThread().execute(() -> {
            run.job = null;
            ended(outcome, completed);
        }));
    }

    private void ended(RenderOutcome outcome, Runnable completed) {
        switch (outcome.status()) {
            case COMPLETED -> completed.run();
            case CANCELLED -> show(run.stop == Stop.PAUSE ? Phase.PAUSED : Phase.CANCELLED);
            case FAILED -> fail(outcome.cause());
        }
    }

    private void fail(Throwable cause) {
        if (cause instanceof CancellationException && run.stop == Stop.CANCEL) {
            show(Phase.CANCELLED);
            return;
        }
        JobStatus tiles = tiles(Phase.FAILED);
        set(new JobStatus(Phase.FAILED, tiles.folder(), tiles.done(), tiles.total(), Optional.empty(), null, cause));
    }

    /**
     * Reports only the newest progress to the JavaFX thread, however fast the tiles are finished. What arrives when neither
     * of the phases is shown any more is ignored.
     */
    private Consumer<Progress> progressTo(Phase checking, Phase working) {
        AtomicReference<Progress> newest = new AtomicReference<>();
        return progress -> {
            if (newest.getAndSet(progress) == null) {
                background.uiThread().execute(() -> {
                    Progress shown = newest.getAndSet(null);
                    if (status().phase() == checking || status().phase() == working) {
                        set(new JobStatus(shown.step() == Step.CHECKING ? checking : working, run.render.directory(), shown.done(), shown.total(),
                                shown.estimatedRemaining(), null, null));
                    }
                });
            }
        };
    }

    private JobStatus tiles(Phase phase) {
        StoredRender render = run.render;
        return render == null ? new JobStatus(phase, null, 0, 0, Optional.empty(), null, null)
                : new JobStatus(phase, render.directory(), render.tilesDone(), render.tilesTotal(), Optional.empty(), null, null);
    }

    private void show(Phase phase) {
        set(tiles(phase));
    }

    private void set(JobStatus next) {
        status.set(next);
        if (!next.isBusy() && idle != null) {
            CompletableFuture<Void> waiting = idle;
            idle = null;
            waiting.complete(null);
        }
    }
}

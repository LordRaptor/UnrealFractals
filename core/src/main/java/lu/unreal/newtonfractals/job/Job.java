package lu.unreal.newtonfractals.job;

import lu.unreal.newtonfractals.engine.RenderOutcome;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;

/** Long work on a background thread of its own, such as calculating a stored render or writing an image. */
public final class Job {

    /** The work. It should end soon after {@link Job#isCancelled} has become true, with a {@link CancellationException}. */
    @FunctionalInterface
    public interface Body {
        void run(Job job) throws Throwable;
    }

    private final CompletableFuture<RenderOutcome> completion = new CompletableFuture<>();
    private final List<Runnable> cancelActions = new ArrayList<>();
    private volatile boolean cancelled;

    private Job() {
    }

    /** Starts the work on a new daemon thread. */
    public static Job start(String name, Body body) {
        Objects.requireNonNull(body);
        Job job = new Job();
        Thread thread = new Thread(() -> job.run(body), name);
        thread.setDaemon(true);
        thread.start();
        return job;
    }

    private void run(Body body) {
        RenderOutcome outcome;
        try {
            throwIfCancelled();
            body.run(this);
            outcome = RenderOutcome.COMPLETED;
        } catch (CancellationException e) {
            outcome = cancelled ? RenderOutcome.CANCELLED : RenderOutcome.failed(e);
        } catch (Throwable e) {
            outcome = RenderOutcome.failed(e);
        }
        completion.complete(outcome);
    }

    /** Asks the work to stop, and returns at once. Does nothing if it has already ended. */
    public void cancel() {
        List<Runnable> actions;
        synchronized (this) {
            cancelled = true;
            actions = List.copyOf(cancelActions);
            cancelActions.clear();
        }
        actions.forEach(Runnable::run);
    }

    public boolean isCancelled() {
        return cancelled;
    }

    /** For the work: ends it if it is no longer wanted. */
    public void throwIfCancelled() {
        if (cancelled) {
            throw new CancellationException();
        }
    }

    /** For the work: runs the action when the job is cancelled, or at once if it already is. */
    public void onCancel(Runnable action) {
        synchronized (this) {
            if (!cancelled) {
                cancelActions.add(action);
                return;
            }
        }
        action.run();
    }

    /**
     * Completes normally, exactly once, with the way the job ended. By then it has released everything it used, and there
     * will be no more reports of progress. If all work was done when the job was cancelled, it counts as completed.
     *
     * <p>Actions added to the result run on a thread of the job, or on the current one if the job has already ended.
     */
    public CompletableFuture<RenderOutcome> completion() {
        return completion.copy(); // so that callers cannot complete the job
    }
}

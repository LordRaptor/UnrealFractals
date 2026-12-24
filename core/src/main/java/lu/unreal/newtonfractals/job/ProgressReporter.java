package lu.unreal.newtonfractals.job;

import java.time.Duration;
import java.util.function.Consumer;

/** Counts the finished work of one step on several threads and reports it to a listener, one call at a time and in order. */
public final class ProgressReporter {

    private final Consumer<Progress> listener;
    private final Progress.Step step;
    private final long total;
    private final long startTime = System.nanoTime();
    private final long doneBefore;
    private long done;

    /** Reports the start at once. */
    public ProgressReporter(Consumer<Progress> listener, Progress.Step step, long doneBefore, long total) {
        this.listener = listener;
        this.step = step;
        this.total = total;
        this.done = doneBefore;
        this.doneBefore = doneBefore;
        report();
    }

    public synchronized void finished(long units) {
        done += units;
        report();
    }

    private void report() {
        listener.accept(new Progress(step, done, total, doneBefore, Duration.ofNanos(System.nanoTime() - startTime)));
    }
}

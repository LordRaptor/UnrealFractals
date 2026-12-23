package lu.unreal.newtonfractals.job;

import java.time.Duration;
import java.util.function.Consumer;

/** Counts finished work on several threads and reports it to a listener, one call at a time and in order. */
public final class ProgressReporter {

    private final Consumer<Progress> listener;
    private final long total;
    private final long startTime = System.nanoTime();
    private long done;
    private long doneBefore;

    /** Reports the start at once. */
    public ProgressReporter(Consumer<Progress> listener, long doneBefore, long total) {
        this.listener = listener;
        this.total = total;
        this.done = doneBefore;
        this.doneBefore = doneBefore;
        report();
    }

    public synchronized void finished(long units) {
        done += units;
        report();
    }

    /** Work that seemed to be done before has to be done again. */
    public synchronized void lost(long units) {
        done -= units;
        doneBefore -= units;
        report();
    }

    private void report() {
        listener.accept(new Progress(done, total, doneBefore, Duration.ofNanos(System.nanoTime() - startTime)));
    }
}

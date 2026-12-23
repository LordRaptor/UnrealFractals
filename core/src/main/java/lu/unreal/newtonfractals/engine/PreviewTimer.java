package lu.unreal.newtonfractals.engine;

import java.time.Duration;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** The time source and scheduler of a {@link PreviewRenderer}, replaceable in tests. */
interface PreviewTimer {

    long nanoTime();

    /** Runs the action once after the delay, unless the returned canceller is run before. */
    Runnable schedule(Runnable action, Duration delay);

    void close();

    /** Uses the system clock and a daemon thread, which has ended when close() returns. */
    static PreviewTimer system() {
        ScheduledThreadPoolExecutor executor = new ScheduledThreadPoolExecutor(1,
                Thread.ofPlatform().name("preview-timer").daemon().factory());
        executor.setRemoveOnCancelPolicy(true);
        return new PreviewTimer() {
            @Override
            public long nanoTime() {
                return System.nanoTime();
            }

            @Override
            public Runnable schedule(Runnable action, Duration delay) {
                var future = executor.schedule(action, delay.toNanos(), TimeUnit.NANOSECONDS);
                return () -> future.cancel(false);
            }

            @Override
            public void close() {
                executor.close();
            }
        };
    }
}

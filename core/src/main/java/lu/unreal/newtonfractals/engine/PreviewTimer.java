package lu.unreal.newtonfractals.engine;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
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
        List<Thread> threads = new CopyOnWriteArrayList<>(); // more than one only if an action fails
        ScheduledThreadPoolExecutor executor = new ScheduledThreadPoolExecutor(1, task -> {
            Thread thread = Thread.ofPlatform().name("preview-timer").daemon().unstarted(task);
            threads.add(thread);
            return thread;
        });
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
                executor.close(); // waits for the actions, but not for the last moment of the thread
                try {
                    for (Thread thread : threads) {
                        thread.join();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        };
    }
}

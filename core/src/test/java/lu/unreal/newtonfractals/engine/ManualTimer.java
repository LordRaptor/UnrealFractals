package lu.unreal.newtonfractals.engine;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/** Time that only passes when a test says so. Due tasks run on the thread that advances it. */
final class ManualTimer implements PreviewTimer {

    private record Task(Runnable action, long time) {
    }

    private final AtomicLong now = new AtomicLong();
    private final List<Task> tasks = new CopyOnWriteArrayList<>();
    volatile boolean closed;

    /** Lets time pass without running tasks, as a calculation does. */
    void spend(long nanos) {
        now.addAndGet(nanos);
    }

    void advance(Duration duration) {
        spend(duration.toNanos());
        for (Task task : tasks) {
            if (task.time <= now.get() && tasks.remove(task)) {
                task.action.run();
            }
        }
    }

    int waiting() {
        return tasks.size();
    }

    @Override
    public long nanoTime() {
        return now.get();
    }

    @Override
    public Runnable schedule(Runnable action, Duration delay) {
        Task task = new Task(action, now.get() + delay.toNanos());
        tasks.add(task);
        return () -> tasks.remove(task);
    }

    @Override
    public void close() {
        closed = true;
    }
}

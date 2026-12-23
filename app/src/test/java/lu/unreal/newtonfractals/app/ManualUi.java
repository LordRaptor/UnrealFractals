package lu.unreal.newtonfractals.app;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.fail;

/** Stands in for the JavaFX thread: what is sent to it runs on the thread of the test, while that waits for something. */
final class ManualUi implements Executor {

    private static final long TIMEOUT_SECONDS = 30;

    private final BlockingQueue<Runnable> actions = new LinkedBlockingQueue<>();

    @Override
    public void execute(Runnable action) {
        actions.add(action);
    }

    void runUntil(String description, Callable<Boolean> condition) throws Exception {
        while (!condition.call()) {
            Runnable next = actions.poll(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (next == null) {
                fail("Nothing happened while waiting until " + description);
            }
            next.run();
        }
    }
}

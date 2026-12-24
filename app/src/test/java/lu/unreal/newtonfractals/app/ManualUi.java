package lu.unreal.newtonfractals.app;

import java.util.concurrent.BlockingDeque;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.fail;

/** Stands in for the JavaFX thread: what is sent to it runs on the thread of the test, while that waits for something. */
final class ManualUi implements Executor {

    private static final long TIMEOUT_SECONDS = 30;

    private final BlockingDeque<Runnable> actions = new LinkedBlockingDeque<>();

    @Override
    public void execute(Runnable action) {
        actions.add(action);
    }

    /** Returns as soon as there is something to run, without running it. */
    void waitForAction() throws InterruptedException {
        Runnable next = actions.pollFirst(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        if (next == null) {
            fail("Nothing happened");
        }
        actions.addFirst(next);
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

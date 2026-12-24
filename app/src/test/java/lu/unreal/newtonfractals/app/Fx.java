package lu.unreal.newtonfractals.app;

import javafx.application.Platform;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.fail;

/** Runs parts of a test on the JavaFX thread. Starts JavaFX on first use, which is possible only once per process. */
final class Fx {

    private static final long TIMEOUT_SECONDS = 30;

    /** What nobody caught on the JavaFX thread, where it would otherwise only be printed. */
    private static final List<Throwable> UNCAUGHT = new CopyOnWriteArrayList<>();

    static {
        Platform.startup(() -> Thread.currentThread().setUncaughtExceptionHandler((thread, problem) -> {
            problem.printStackTrace();
            UNCAUGHT.add(problem);
        }));
        Platform.setImplicitExit(false); // closing the window of one test must not end JavaFX for the others
    }

    private Fx() {
    }

    /** Fails if anything went wrong on the JavaFX thread since the last call, including listeners and event handlers. */
    static void assertNothingUncaught() {
        List<Throwable> problems = List.copyOf(UNCAUGHT);
        UNCAUGHT.clear();
        if (!problems.isEmpty()) {
            AssertionError failure = new AssertionError("Uncaught on the JavaFX thread: " + problems);
            problems.forEach(failure::addSuppressed);
            throw failure;
        }
    }

    static <T> T call(Callable<T> action) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(action.call());
            } catch (Throwable e) {
                result.completeExceptionally(e);
            }
        });
        try {
            return result.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            switch (e.getCause()) {
                case Exception cause -> throw cause;
                case Error cause -> throw cause;
                default -> throw e;
            }
        } catch (TimeoutException e) {
            return fail("The JavaFX thread did not answer");
        }
    }

    static void run(Runnable action) throws Exception {
        call(() -> {
            action.run();
            return null;
        });
    }

    /** Waits until the condition, checked on the JavaFX thread, is true. */
    static void waitFor(String description, Callable<Boolean> condition) throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(TIMEOUT_SECONDS).toNanos();
        while (!call(condition)) {
            if (System.nanoTime() > deadline) {
                fail("Timed out waiting until " + description);
            }
            Thread.sleep(10);
        }
    }
}

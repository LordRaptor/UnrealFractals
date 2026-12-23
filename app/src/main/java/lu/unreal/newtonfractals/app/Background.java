package lu.unreal.newtonfractals.app;

import javafx.application.Platform;

import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Does work that accesses the disk without holding up the window.
 *
 * @param worker   runs the work
 * @param uiThread runs what follows on the JavaFX thread
 */
record Background(Executor worker, Executor uiThread) {

    /** The one for the app. Its threads do not keep the process alive. */
    static Background create() {
        return new Background(Executors.newCachedThreadPool(Thread.ofPlatform().name("background-", 1).daemon().factory()),
                Platform::runLater);
    }

    /**
     * Returns at once. Later, exactly one of the two actions is called on the JavaFX thread.
     *
     * @param failed receives whatever the work has thrown
     */
    <T> void run(Callable<T> work, Consumer<T> done, Consumer<Throwable> failed) {
        worker.execute(() -> {
            T result;
            try {
                result = work.call();
            } catch (Throwable e) {
                uiThread.execute(() -> failed.accept(e));
                return;
            }
            uiThread.execute(() -> done.accept(result));
        });
    }
}

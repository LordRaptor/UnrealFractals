package lu.unreal.newtonfractals.app;

import javafx.application.Platform;
import javafx.scene.Scene;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ExplorerAppTest {

    /** Starts the real toolkit, so JavaFX and Java versions that do not fit together fail here. */
    @Test
    void createsSceneOnJavaFxThread() throws Exception {
        var scene = new CompletableFuture<Scene>();
        Platform.startup(() -> {
            try {
                scene.complete(ExplorerApp.createScene());
            } catch (Throwable t) {
                scene.completeExceptionally(t);
            }
        });
        Scene created = scene.get(10, TimeUnit.SECONDS);
        assertEquals(1200, created.getWidth());
        assertEquals(800, created.getHeight());
    }
}

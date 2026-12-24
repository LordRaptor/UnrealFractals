package lu.unreal.newtonfractals.app;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextField;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Runs the whole app in a process of its own, whose end shows that nothing is left behind. */
class ClosingAppTest {

    @TempDir
    Path folder;

    @Test
    void closingDuringARenderEndsTheProcessAndKeepsTheTiles() throws Exception {
        ProcessBuilder builder = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "--enable-native-access=ALL-UNNAMED", "-cp", System.getProperty("java.class.path"), User.class.getName(),
                folder.resolve("renders").toString());
        // The settings of the user must stay as they are.
        builder.environment().put("APPDATA", folder.toString());
        builder.environment().put("XDG_CONFIG_HOME", folder.toString());
        Path output = folder.resolve("output.txt");
        Process app = builder.redirectErrorStream(true).redirectOutput(output.toFile()).start();
        try {
            assertTrue(app.waitFor(90, TimeUnit.SECONDS), () -> "still running: " + read(output));
        } finally {
            app.destroyForcibly().waitFor();
        }
        assertEquals(0, app.exitValue(), () -> read(output));
        assertTrue(read(output).contains("closed while rendering"), () -> read(output));
        List<Path> renders = RenderFolders.rendersIn(folder.resolve("renders"));
        assertEquals(1, renders.size());
        List<String> tiles;
        try (Stream<Path> files = Files.list(renders.getFirst().resolve("tiles"))) {
            tiles = files.map(file -> file.getFileName().toString()).toList();
        }
        assertFalse(tiles.isEmpty());
        assertTrue(tiles.stream().allMatch(name -> name.endsWith(".tile")), tiles.toString());
        assertFalse(Files.exists(renders.getFirst().resolve("images")), "it was not finished");
        assertTrue(Files.exists(UserFolders.settingsFile(System.getProperty("os.name"),
                Map.of("APPDATA", folder.toString(), "XDG_CONFIG_HOME", folder.toString()), folder)));
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            return e.toString();
        }
    }

    /** Uses the app as a person would: exports an image that takes long, and closes the window meanwhile. */
    static final class User {

        public static void main(String[] args) throws Exception {
            Path settings = UserFolders.settingsFile();
            try (UserSettings prepared = UserSettings.load(settings, Path.of(args[0]))) {
                prepared.setRenderFolder(Path.of(args[0]));
                prepared.save();
            }
            Thread user = new Thread(User::act, "user");
            user.setDaemon(true);
            user.start();
            Application.launch(ExplorerApp.class);
        }

        private static void act() {
            try {
                click("export-image");
                call(() -> {
                    find("export-width", TextField.class).setText("20000");
                    find("export-height", TextField.class).setText("20000");
                    return true;
                });
                click("export-start");
                await("first tiles", () -> find("job-text", Labeled.class).getText().matches("[1-9][0-9]* of .*"));
                Window app = call(() -> find("export-image", Button.class).getScene().getWindow());
                // This asks in a dialog and waits for the answer, so there is nothing to wait for here.
                Platform.runLater(() -> app.fireEvent(new WindowEvent(app, WindowEvent.WINDOW_CLOSE_REQUEST)));
                await("question", () -> stopButton() != null);
                System.out.println("closed while rendering");
                Platform.runLater(() -> stopButton().fire());
            } catch (Throwable e) {
                e.printStackTrace();
                System.exit(1);
            }
        }

        private static void click(String id) throws Exception {
            await(id, () -> find(id, Button.class) != null && !find(id, Button.class).isDisabled());
            call(() -> {
                find(id, Button.class).fire();
                return true;
            });
        }

        private static void await(String what, Callable<Boolean> condition) throws Exception {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
            while (true) {
                try {
                    if (call(condition)) {
                        return;
                    }
                } catch (IllegalStateException e) {
                    // JavaFX has not started yet
                }
                if (System.nanoTime() > deadline) {
                    throw new IllegalStateException("Timed out waiting for " + what);
                }
                Thread.sleep(20);
            }
        }

        /** {@link Fx} would start JavaFX itself and keep it running, which is what this test is about. */
        private static <T> T call(Callable<T> action) throws Exception {
            FutureTask<T> task = new FutureTask<>(action);
            Platform.runLater(task);
            return task.get(30, TimeUnit.SECONDS);
        }

        /** In any window; null if there is none. */
        private static <T extends Node> T find(String id, Class<T> type) {
            return Window.getWindows().stream().map(window -> window.getScene().lookup("#" + id)).filter(Objects::nonNull)
                    .map(type::cast).findFirst().orElse(null);
        }

        private static Button stopButton() {
            return Window.getWindows().stream().map(window -> window.getScene().getRoot())
                    .filter(DialogPane.class::isInstance).map(DialogPane.class::cast)
                    .flatMap(pane -> pane.getButtonTypes().stream()
                            .filter(type -> type.getText().equals("Stop and exit")).map(pane::lookupButton))
                    .map(Button.class::cast).findFirst().orElse(null);
        }
    }
}

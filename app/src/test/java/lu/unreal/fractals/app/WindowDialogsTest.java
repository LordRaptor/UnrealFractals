package lu.unreal.fractals.app;

import javafx.application.Platform;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.CheckBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The dialogs of the app itself. Those for choosing files belong to Windows and are only tested by hand. */
class WindowDialogsTest extends WindowTest {

    private final WindowDialogs real = new WindowDialogs(() -> stage);
    private String content;

    private final List<SceneFile> unsaved = List.of(new SceneFile(NewtonModule.INSTANCE, null, true),
            new SceneFile(NovaModule.INSTANCE, Path.of("folder", "flower.json"), true));

    /**
     * Opens a real dialog and answers it. It never stays on the screen: if the answer fails or does not close it, it is closed
     * here and the test fails with the reason.
     */
    private static <T> T answered(Runnable answer, Callable<T> dialog) throws Exception {
        return Fx.call(() -> {
            AtomicReference<Throwable> problem = new AtomicReference<>();
            Platform.runLater(() -> { // runs while the dialog waits
                try {
                    answer.run();
                    assertTrue(dialogs().isEmpty(), "The answer did not close the dialog");
                } catch (Throwable e) {
                    problem.set(e);
                } finally {
                    dialogs().forEach(open -> open.getScene().getWindow().hide());
                }
            });
            try {
                return dialog.call();
            } finally {
                if (problem.get() != null) { // also instead of what the dialog threw because of it
                    throw new AssertionError(problem.get().getMessage(), problem.get());
                }
            }
        });
    }

    @ParameterizedTest
    @CsvSource({"YES, SAVE", "NO, DISCARD", "CANCEL_CLOSE, CANCEL"})
    void asksAboutUnsavedChanges(ButtonData button, Dialogs.UnsavedChanges expected) throws Exception {
        assertEquals(expected, answered(() -> answer(button), () -> real.askAboutUnsavedChanges("a.json")));
        assertTrue(content.contains("a.json"));
    }

    @ParameterizedTest
    @CsvSource({"YES, 2", "NO, 0", "CANCEL_CLOSE, -1"})
    void asksOnceWhatToSave(ButtonData button, int expected) throws Exception {
        int saved = answered(() -> {
            assertEquals(List.of(true, true), ticks().stream().map(CheckBox::isSelected).toList());
            assertEquals(List.of("Newton", "Nova"), ticks().stream().map(CheckBox::getText).toList());
            assertTrue(dialog().lookupAll(".label").stream().map(label -> ((Label) label).getText()).toList()
                    .containsAll(List.of("not saved yet", "flower.json")));
            answer(button);
        }, () -> real.askWhatToSave(unsaved).map(List::size).orElse(-1));
        assertEquals(expected, saved);
    }

    /** Only with the keyboard. A check box would take Enter for itself. */
    @Test
    void savesOnlyWhatIsTicked() throws Exception {
        assertEquals(List.of(unsaved.getLast()), answered(() -> {
            Button save = (Button) dialog().lookupButton(dialog().getButtonTypes().getFirst());
            assertEquals("Save selected", save.getText());
            type(ticks().getFirst(), KeyCode.SPACE);
            assertFalse(ticks().getFirst().isSelected());
            type(ticks().getLast(), KeyCode.SPACE);
            assertTrue(save.isDisabled(), "there is nothing to save");
            type(ticks().getLast(), KeyCode.ENTER);
            assertFalse(ticks().getLast().isSelected(), "Enter does not tick");
            type(ticks().getLast(), KeyCode.SPACE);
            assertFalse(save.isDisabled());
            type(ticks().getLast(), KeyCode.ENTER);
        }, () -> real.askWhatToSave(unsaved).orElseThrow()));
    }

    @Test
    void escapeKeepsTheAppOpen() throws Exception {
        assertTrue(answered(() -> type(ticks().getFirst(), KeyCode.ESCAPE), () -> real.askWhatToSave(unsaved)).isEmpty());
    }

    @Test
    void showsErrors() throws Exception {
        answered(() -> answer(ButtonData.OK_DONE), () -> {
            real.showError("Title", "What went wrong");
            return null;
        });
        assertEquals("What went wrong", content);
    }

    @ParameterizedTest
    @CsvSource({"YES, true", "CANCEL_CLOSE, false"})
    void asksBeforeStoppingARender(ButtonData button, boolean expected) throws Exception {
        assertEquals(expected, answered(() -> answer(button), real::askToStopRender));
        assertTrue(content.contains("all finished tiles are kept"));
    }

    @Test
    void listsTheControls() throws Exception {
        answered(() -> answer(ButtonData.CANCEL_CLOSE), () -> {
            real.showControls(List.of(new FractalControls.InputHelp("Add a root", "Double-click an empty place")));
            return null;
        });
    }

    private static void type(Node target, KeyCode key) {
        for (EventType<KeyEvent> type : List.of(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED)) {
            Event.fireEvent(target, new KeyEvent(type, "", "", key, false, false, false, false));
        }
    }

    private static List<CheckBox> ticks() {
        return dialog().lookupAll(".check-box").stream().map(CheckBox.class::cast).toList();
    }

    private static List<DialogPane> dialogs() {
        return Window.getWindows().stream().map(window -> window.getScene().getRoot())
                .filter(DialogPane.class::isInstance).map(DialogPane.class::cast).toList();
    }

    private static DialogPane dialog() {
        return dialogs().getFirst();
    }

    private void answer(ButtonData button) {
        DialogPane dialog = dialog();
        content = dialog.getContentText();
        dialog.getButtonTypes().stream().filter(type -> type.getButtonData() == button).findFirst()
                .ifPresent(type -> dialog.lookupButton(type).fireEvent(new javafx.event.ActionEvent()));
    }
}

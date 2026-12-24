package lu.unreal.newtonfractals.app;

import javafx.application.Platform;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.DialogPane;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The dialogs of the app itself. Those for choosing files belong to Windows and are only tested by hand. */
class WindowDialogsTest extends WindowTest {

    private final WindowDialogs real = new WindowDialogs(() -> stage);
    private String content;

    @ParameterizedTest
    @CsvSource({"YES, SAVE", "NO, DISCARD", "CANCEL_CLOSE, CANCEL"})
    void asksAboutUnsavedChanges(ButtonData button, Dialogs.UnsavedChanges expected) throws Exception {
        assertEquals(expected, Fx.call(() -> {
            Platform.runLater(() -> answer(button)); // runs while the dialog waits
            return real.askAboutUnsavedChanges("a.json");
        }));
        assertTrue(content.contains("a.json"));
    }

    @Test
    void showsErrors() throws Exception {
        Fx.run(() -> {
            Platform.runLater(() -> answer(ButtonData.OK_DONE));
            real.showError("Title", "What went wrong");
        });
        assertEquals("What went wrong", content);
    }

    @ParameterizedTest
    @CsvSource({"YES, true", "CANCEL_CLOSE, false"})
    void asksBeforeStoppingARender(ButtonData button, boolean expected) throws Exception {
        assertEquals(expected, Fx.call(() -> {
            Platform.runLater(() -> answer(button));
            return real.askToStopRender();
        }));
        assertTrue(content.contains("all finished tiles are kept"));
    }

    @Test
    void listsTheControls() throws Exception {
        Fx.run(() -> {
            Platform.runLater(() -> answer(ButtonData.CANCEL_CLOSE));
            real.showControls(List.of(new FractalControls.InputHelp("Add a root", "Double-click an empty place")));
        });
    }

    private void answer(ButtonData button) {
        DialogPane dialog = Window.getWindows().stream().map(window -> window.getScene().getRoot())
                .filter(DialogPane.class::isInstance).map(DialogPane.class::cast).findFirst().orElseThrow();
        content = dialog.getContentText();
        dialog.getButtonTypes().stream().filter(type -> type.getButtonData() == button).findFirst()
                .ifPresent(type -> dialog.lookupButton(type).fireEvent(new javafx.event.ActionEvent()));
    }
}

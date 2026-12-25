package lu.unreal.fractals.app;

import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.input.KeyCode;
import javafx.stage.WindowEvent;
import lu.unreal.fractals.scene.ImageSize;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.OptionalInt;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The marks of unsaved scenes in the Fractal section, and closing the window. */
class UnsavedMarksTest extends WindowTest {

    @SuppressWarnings("unchecked")
    private ComboBox<FractalModule> chooser() {
        return find("#fractal", ComboBox.class);
    }

    private List<Hyperlink> links() {
        return view.scene().getRoot().lookupAll("#also-unsaved .hyperlink").stream().map(Hyperlink.class::cast).toList();
    }

    private List<String> alsoUnsaved() {
        Node line = find("#also-unsaved", Node.class);
        assertEquals(line.isVisible(), line.isManaged());
        assertEquals(line.isVisible(), !links().isEmpty());
        return links().stream().map(Hyperlink::getText).toList();
    }

    private ListView<?> list() {
        return (ListView<?>) ((ComboBoxListViewSkin<?>) chooser().getSkin()).getPopupContent();
    }

    /** Every row of the open list as text. */
    private List<String> rows() {
        ListView<?> list = list();
        list.applyCss();
        list.layout();
        return list.lookupAll(".list-cell").stream().map(ListCell.class::cast).filter(cell -> !cell.isEmpty())
                .sorted((one, other) -> one.getIndex() - other.getIndex())
                .map(cell -> ((Node) cell).lookupAll(".label").stream().map(label -> ((Label) label).getText())
                        .filter(text -> !text.isEmpty()).collect(Collectors.joining(" | "))).toList();
    }

    @Test
    void theLineNamesTheOthersAndShowsThem() throws Exception {
        Fx.run(() -> {
            layout();
            assertEquals(List.of(), alsoUnsaved());
            newton.moveRoot(1, 2, 2);
            layout();
            assertEquals(List.of(), alsoUnsaved(), "the one being shown is in the title of the window");
            chooser().setValue(MandelbrotModule.INSTANCE);
            layout();
            assertEquals(List.of("Newton"), alsoUnsaved());
            new MandelbrotModel(model).moveTo(0.1, 0.1);
            chooser().setValue(NovaModule.INSTANCE);
            layout();
            assertEquals(List.of("Newton", "Mandelbrot / Julia"), alsoUnsaved());

            Hyperlink link = links().getLast();
            assertTrue(link.isFocusTraversable());
            link.requestFocus();
            hold(link, KeyCode.SPACE, false, false);
            release(link, KeyCode.SPACE);
            layout();
            assertEquals(MandelbrotModule.INSTANCE, model.module());
            assertSame(chooser(), view.scene().getFocusOwner());
            assertEquals(List.of("Newton"), alsoUnsaved());
            links().getFirst().fire();
            layout();
            assertEquals(NewtonModule.INSTANCE, model.module());
            assertEquals(List.of("Mandelbrot / Julia"), alsoUnsaved());
        });
    }

    @Test
    void theOpenListSaysWhatIsUnsaved(@TempDir Path folder) throws Exception {
        Fx.run(() -> {
            layout();
            newton.moveRoot(1, 2, 2);
            String longName = "a-name-that-is-much-too-long-for-the-space-in-the-list-of-fractals.json";
            dialogs.file = folder.resolve(longName);
            assertTrue(view.document().save());
            chooser().setValue(MandelbrotModule.INSTANCE);
            new MandelbrotModel(model).moveTo(0.1, 0.1);
            layout();
            double width = chooser().getWidth();
            chooser().show();
            assertEquals(List.of("Newton | " + longName, "Nova", "Mandelbrot / Julia | * not saved yet"), rows());
            assertEquals(width, list().getWidth(), "the long name is shortened");
            assertTrue(list().lookupAll(".scroll-bar").stream().noneMatch(Node::isVisible));
            model.undo();
            assertEquals("Mandelbrot / Julia", rows().getLast());
            chooser().hide();
            layout();
            assertEquals(width, chooser().getWidth());
            assertEquals("Mandelbrot / Julia", ((ListCell<?>) chooser().lookup(".list-cell")).getText(), "only the name");
        });
    }

    /** Both questions come one after the other, and the second one can still keep the app open. */
    @Test
    void stayingBecauseOfARenderLosesNothing() throws Exception {
        Fx.run(() -> {
            newton.moveRoot(1, 2, 2);
            chooser().setValue(MandelbrotModule.INSTANCE);
            new MandelbrotModel(model).moveTo(0.1, 0.1);
            model.setOutputSize(new ImageSize(20_000, 20_000));
            view.exports().start(new ExportModel.Request(new RenderFolders.Choice(renderFolder, "long", "", null),
                    model.state().renderSettings(OptionalInt.empty()), model.state().coloringWithParts()));
            SceneState shown = model.state();
            for (Dialogs.UnsavedChanges answer : List.of(Dialogs.UnsavedChanges.CANCEL, Dialogs.UnsavedChanges.DISCARD)) {
                dialogs.calls.clear();
                dialogs.answer = answer;
                stage.fireEvent(new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST));
                assertTrue(stage.isShowing());
                assertEquals(answer == Dialogs.UnsavedChanges.CANCEL ? 1 : 2, dialogs.calls.size(), dialogs.calls.toString());
                assertEquals(shown, model.state());
                assertEquals(List.of("* not saved yet", "", "* not saved yet"),
                        view.document().filesProperty().get().stream().map(SceneFile::mark).toList());
            }
            assertEquals("stop render", dialogs.calls.getLast());
            assertFalse(view.exports().status().toString().isEmpty());
            view.exports().cancel();
        });
    }
}

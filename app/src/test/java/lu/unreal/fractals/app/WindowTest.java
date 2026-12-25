package lu.unreal.fractals.app;

import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.Labeled;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.TitledPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.input.ScrollEvent;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Opens the real window for each test. Events are made by hand and sent directly to a node, so the tests do not depend on
 * the real mouse, on which window is in front, or on how fast the preview is.
 */
@Timeout(value = 120, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
abstract class WindowTest {

    final ExplorerModel model;
    /** Only for a scene with a Newton fractal. */
    final NewtonModel newton;
    final FakeDialogs dialogs = new FakeDialogs();
    final FakeFileViewer files = new FakeFileViewer();
    @TempDir
    Path renderFolder;
    UserSettings settings;
    ExplorerView view;
    PreviewPane pane;
    Stage stage;

    WindowTest() {
        this(new ExplorerModel());
    }

    WindowTest(ExplorerModel model) {
        this.model = model;
        newton = new NewtonModel(model);
    }

    @BeforeEach
    void open() throws Exception {
        Fx.run(() -> {
            settings = UserSettings.temporary(renderFolder);
            view = new ExplorerView(model, settings, dialogs, files);
            pane = view.previewPane();
            stage = new Stage();
            view.attachTo(stage);
            stage.show();
        });
        waitForFinalPicture();
    }

    @AfterEach
    void close() throws Exception {
        Fx.run(() -> {
            stage.close();
            view.close();
        });
        Fx.run(() -> { }); // what was left for later
        Fx.assertNothingUncaught();
    }

    /** A window for tools, which neither reads nor writes the settings of the user. */
    static ExplorerView createView(ExplorerModel model) {
        return createView(model, Path.of("build", "tool-renders").toAbsolutePath());
    }

    static ExplorerView createView(ExplorerModel model, Path folder) {
        return new ExplorerView(model, UserSettings.temporary(folder), null, new FakeFileViewer());
    }

    RootHandles handles() {
        return ((NewtonControls) view.controls()).handles();
    }

    void waitForFinalPicture() throws Exception {
        Fx.waitFor("the final picture is shown", () -> {
            PaintedFrame frame = view.preview().frameProperty().get();
            return frame != null && frame.isFinal() && frame.request().equals(model.previewRequestProperty().get())
                    && frame.coloring() == model.sceneColoring();
        });
    }

    /** Call this and the following methods on the JavaFX thread. */
    <T extends Node> T find(String selector, Class<T> type) {
        Node node = view.scene().getRoot().lookup(selector);
        assertNotNull(node, selector);
        return type.cast(node);
    }

    MenuItem menuItem(String menu, String text) {
        return find(".menu-bar", MenuBar.class).getMenus().stream().filter(each -> each.getText().equals(menu))
                .flatMap(each -> each.getItems().stream()).filter(item -> text.equals(item.getText())).findFirst().orElseThrow();
    }

    NumberField field(String id) {
        return find("#" + id, NumberField.class);
    }

    /** Shows the content of a section in the sidebar, whose controls cannot get the focus otherwise. */
    void unfold(String section) {
        find("#section-" + section, TitledPane.class).setExpanded(true);
        layout();
    }

    String text(String selector) {
        return switch (find(selector, Node.class)) {
            case Labeled label -> label.getText();
            case TextInputControl field -> field.getText();
            default -> throw new AssertionError(selector);
        };
    }

    static boolean has(Node node, String pseudoClass) {
        return node.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals(pseudoClass));
    }

    /** Applies styles and positions, as JavaFX does before every screen update. */
    void layout() {
        view.scene().getRoot().applyCss();
        view.scene().getRoot().layout();
    }

    void scroll(double x, double y, double horizontal, double vertical) {
        Point2D scene = pane.localToScene(x, y);
        Event.fireEvent(pane, new ScrollEvent(ScrollEvent.SCROLL, scene.getX(), scene.getY(), 0, 0, horizontal != 0, false,
                false, false, false, false, horizontal, vertical, horizontal, vertical,
                ScrollEvent.HorizontalTextScrollUnits.NONE, 0, ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, pick(scene)));
    }

    void mouse(Node target, EventType<MouseEvent> type, double x, double y, int clicks, boolean shift, boolean still) {
        mouse(target, type, MouseButton.PRIMARY, x, y, clicks, shift, still);
    }

    void mouse(Node target, EventType<MouseEvent> type, MouseButton button, double x, double y, int clicks, boolean shift,
               boolean still) {
        Point2D scene = target.localToScene(x, y);
        boolean isDown = type != MouseEvent.MOUSE_RELEASED && type != MouseEvent.MOUSE_MOVED;
        Event.fireEvent(target, new MouseEvent(type, scene.getX(), scene.getY(), 0, 0, button, clicks, shift,
                false, false, false, isDown && button == MouseButton.PRIMARY, isDown && button == MouseButton.MIDDLE, false, false,
                false, still, pick(scene)));
    }

    void click(double x, double y, int clicks) {
        mouse(pane, MouseEvent.MOUSE_PRESSED, x, y, clicks, false, true);
        mouse(pane, MouseEvent.MOUSE_RELEASED, x, y, clicks, false, true);
    }

    void doubleClick(double x, double y) {
        click(x, y, 1);
        click(x, y, 2);
    }

    /** Presses at the first point and moves over all others before releasing. The points are x, y, x, y and so on. */
    void drag(Node target, double... points) {
        drag(target, MouseButton.PRIMARY, points);
    }

    void drag(Node target, MouseButton button, double... points) {
        mouse(target, MouseEvent.MOUSE_PRESSED, button, points[0], points[1], 1, false, true);
        for (int i = 2; i < points.length; i += 2) {
            mouse(target, MouseEvent.MOUSE_DRAGGED, button, points[i], points[i + 1], 1, false, false);
        }
        mouse(target, MouseEvent.MOUSE_RELEASED, button, points[points.length - 2], points[points.length - 1], 1, false, false);
    }

    /** Event coordinates are relative to the picked node when an event is created by hand. */
    private PickResult pick(Point2D scene) {
        return new PickResult(view.scene().getRoot(), scene.getX(), scene.getY());
    }

    void press(Node target, KeyCode key) {
        press(target, key, false, false);
    }

    /** Presses a key and releases it. The control that had the focus may be gone by then. */
    void press(Node target, KeyCode key, boolean control, boolean shift) {
        hold(target, key, control, shift);
        Event.fireEvent(view.scene().getRoot(), new KeyEvent(KeyEvent.KEY_RELEASED, "", "", key, shift, control, false, false));
    }

    void release(Node target, KeyCode key) {
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", key, false, false, false, false));
    }

    /** As often as this is called, the key repeats. */
    void hold(Node target, KeyCode key, boolean control, boolean shift) {
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", key, shift, control, false, false));
    }

    /** Opens the popup of a color button, types a code and closes it. */
    void chooseColor(String button, String hex) {
        ColorButton color = find(button, ColorButton.class);
        color.fire();
        ((NumberField) color.popup().getScene().getRoot().lookup("#color-hex")).setText(hex);
        color.popup().hide();
    }

    /** Types into a field at the cursor, replacing the selection. */
    void type(TextInputControl field, String characters) {
        for (char character : characters.toCharArray()) {
            String text = String.valueOf(character);
            Event.fireEvent(field, new KeyEvent(KeyEvent.KEY_TYPED, text, "", KeyCode.UNDEFINED, false, false, false, false));
        }
    }
}

package lu.unreal.fractals.app;

import javafx.application.Platform;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuButton;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.transform.Transform;
import javafx.stage.Stage;
import javafx.stage.Window;

import lu.unreal.fractals.coloring.ColorListSetting;
import lu.unreal.fractals.coloring.ColorModel;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.mandelbrot.MandelbrotFractal;
import lu.unreal.fractals.fractal.newton.NewtonFractal;
import lu.unreal.fractals.fractal.newton.NovaFractal;
import lu.unreal.fractals.fractal.newton.Root;
import lu.unreal.fractals.scene.FrameShape;
import lu.unreal.fractals.scene.ImageSize;
import lu.unreal.fractals.scene.Quality;

import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.OptionalInt;
import java.util.Random;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Saves pictures of the real window, to look at by hand. Run it with {@code gradlew :app:windowPictures}. */
final class WindowPicture {

    public static void main(String[] args) throws Exception {
        File directory = new File(args[0]);
        directory.mkdirs();
        if (args.length > 1 && args[1].equals("nova")) { // the rest takes much longer
            saveNova(directory);
            System.exit(0);
        }
        if (args.length > 1 && args[1].equals("status")) {
            saveStatus(directory);
            System.exit(0);
        }
        if (args.length > 1 && args[1].equals("newton-map")) {
            saveNewtonMap(directory);
            System.exit(0);
        }
        if (args.length > 1 && args[1].equals("polar")) {
            savePolar(directory);
            System.exit(0);
        }
        if (args.length > 1 && args[1].equals("dragging")) {
            saveDragging(directory);
            System.exit(0);
        }
        if (args.length > 1 && args[1].equals("unsaved")) {
            saveUnsaved(directory);
            System.exit(0);
        }
        if (args.length > 1 && args[1].equals("copying")) {
            saveCopying(directory);
            System.exit(0);
        }
        if (args.length > 1 && args[1].equals("arranging")) {
            saveArranging(directory);
            System.exit(0);
        }
        save(new File(directory, "start.png"), model -> { }, (model, view) -> { });
        save(new File(directory, "zoomed.png"), model -> {
            model.setFrameShape(FrameShape.SQUARE);
            model.setPreviewQuality(new Quality(100, 3));
            model.zoomAt(500, 300, 6);
        }, (model, view) -> {
            CanvasGeometry geometry = model.geometry();
            view.previewPane().showZoomRectangle(new Rectangle2D(300, 200, 180, 90),
                    geometry.place(geometry.zoomTo(300, 200, 480, 290)));
            model.setViewport(model.viewport().zoomAt(0.1, 0.1, 1e15));
            ((TextField) view.scene().lookup("#height")).setText("abc");
        });
        save(new File(directory, "eight-roots.png"), model -> {
            NewtonModel newton = addFiveRoots(model);
            newton.setFactor(0.8, 0.45);
            newton.selectRoot(6);
        }, (model, view) -> ((NewtonControls) view.controls()).handles().setHovered(2));
        for (ColorModel colorModel : NewtonFractal.INSTANCE.colorModels()) {
            BiConsumer<ExplorerModel, ExplorerView> scrollDown =
                    (model, view) -> ((ScrollPane) view.scene().lookup("#sections")).setVvalue(1);
            save(new File(directory, "colors-" + colorModel.id() + "-start.png"),
                    model -> model.setColorModel(colorModel), scrollDown);
            save(new File(directory, "colors-" + colorModel.id() + "-eight-roots.png"), model -> {
                addFiveRoots(model).setFactor(0.8, 0.45);
                model.setColorModel(colorModel);
                model.handlesVisibleProperty().set(false);
            }, scrollDown);
        }
        save(new File(directory, "no-roots.png"), model -> {
            for (int id = 1; id <= 3; id++) {
                new NewtonModel(model).removeRoot(id);
            }
        }, (model, view) -> { });
        save(new File(directory, "sixty-four-roots.png"), model -> {
            NewtonModel newton = new NewtonModel(model);
            while (newton.addRootInView()) {
                newton.selectRoot(RootList.NONE);
            }
            newton.selectRoot(40);
        }, (model, view) -> ((ScrollPane) view.scene().lookup("#sections")).setVvalue(1));
        save(new File(directory, "sixty-four-roots-list.png"), model -> new NewtonModel(model).addRandomRoots(61, new Random(1)),
                (model, view) -> new NewtonModel(model).selectRoot(64)); // shows the end of the list
        saveArranging(directory);
        savePolar(directory);
        saveDragging(directory);
        saveUnsaved(directory);
        saveCopying(directory);
        saveNewtonMap(directory);
        saveMandelbrot(directory);
        saveJulia(directory);
        saveNova(directory);
        saveStatus(directory);
        saveColorPopup(new File(directory, "color-popup.png"), 0x2A9D8F);
        saveColorPopup(new File(directory, "color-popup-palette.png"), 0xFF8000);
        saveExport(directory);
        System.exit(0);
    }

    /** The panel "Arrange roots" with every pattern, for a few roots and for a long list. */
    private static void saveArranging(File directory) throws Exception {
        for (RootPattern.Kind kind : RootPattern.Kind.values()) {
            save(new File(directory, "arrange-" + kind.name().toLowerCase(Locale.ROOT) + ".png"),
                    model -> addFiveRoots(model), (model, view) -> arrange(view, kind));
        }
        save(new File(directory, "arrange-new-roots.png"), model -> { }, (model, view) -> {
            arrange(view, RootPattern.Kind.CIRCLE);
            ((RadioButton) view.scene().lookup("#arrange-new")).fire();
            ((TextField) view.scene().lookup("#arrange-radius")).setText("1.75");
            ((TextField) view.scene().lookup("#arrange-count")).setText("99"); // too many
        });
        save(new File(directory, "arrange-sixty-four.png"), model -> new NewtonModel(model).addRandomRoots(61, new Random(1)),
                (model, view) -> arrange(view, RootPattern.Kind.SPIRAL));
    }

    /** The list of roots with distances and angles. */
    private static void savePolar(File directory) throws Exception {
        save(new File(directory, "polar-newton.png"), model -> addFiveRoots(model), (model, view) -> {
            arrange(view, RootPattern.Kind.CIRCLE);
            ((Button) view.scene().lookup("#arrange-apply")).fire();
            showPolar(view);
            ((ScrollPane) view.scene().lookup("#sections")).setVvalue(0);
        });
        save(new File(directory, "polar-newton-random.png"), model -> new NewtonModel(model).addRandomRoots(61, new Random(1)),
                (model, view) -> showPolar(view));
        save(new File(directory, "polar-newton-map.png"), model -> new NewtonModel(model).showOtherSide(),
                (model, view) -> {
                    showPolar(view);
                    ((ComboBox<?>) view.scene().lookup("#map-of")).show();
                });
        save(new File(directory, "polar-nova.png"), model -> showNova(model).showOtherSide(), (model, view) -> {
            showPolar(view);
            ((ScrollPane) view.scene().lookup("#sections")).setVvalue(0.4);
        });
    }

    /** The grid during a drag, on pictures as different as possible. */
    private static void saveDragging(File directory) throws Exception {
        for (Notation notation : Notation.values()) {
            String name = "drag-" + notation.name().toLowerCase(Locale.ROOT);
            save(new File(directory, name + ".png"), model -> addFiveRoots(model),
                    (model, view) -> dragRoot(model, view, notation, 1, 0.64, -0.37, false));
            save(new File(directory, name + "-snapped.png"), model -> addFiveRoots(model),
                    (model, view) -> dragRoot(model, view, notation, 1, 0.64, -0.37, true));
            save(new File(directory, name + "-far.png"), model -> {
                new NewtonModel(model).moveRoot(1, 1.7012, 0.2034);
                model.setViewport(new Viewport(1.7, 0.2, 0.01));
            }, (model, view) -> dragRoot(model, view, notation, 1, 1.7027, 0.2011, false));
            save(new File(directory, name + "-beside-zero.png"), model -> {
                new NewtonModel(model).moveRoot(1, 3.2, 1.1);
                model.setViewport(new Viewport(4, 1.5, 4));
            }, (model, view) -> dragRoot(model, view, notation, 1, 3.7, 1.4, false));
            save(new File(directory, name + "-far-snapped.png"), model -> {
                new NewtonModel(model).moveRoot(1, 1.7012, 0.2034);
                model.setViewport(new Viewport(1.7, 0.2, 0.01));
            }, (model, view) -> dragRoot(model, view, notation, 1, 1.7027, 0.2011, true));
            save(new File(directory, name + "-deep.png"), model -> {
                new NewtonModel(model).moveRoot(1, -0.71234567, 0.61234567);
                model.setViewport(new Viewport(-0.71234567, 0.61234567, 1e-9));
            }, (model, view) -> dragRoot(model, view, notation, 1, -0.7123456698, 0.6123456702, false));
            save(new File(directory, name + "-zero-just-outside.png"), model -> {
                new NewtonModel(model).moveRoot(1, 2.6, 0.3);
                model.setViewport(new Viewport(2.5, 0.2, 4));
            }, (model, view) -> dragRoot(model, view, notation, 1, 2.8, 0.7, false));
            // White without an edge, and black.
            for (int rgb : new int[]{0xFFFFFF, 0x000000}) {
                save(new File(directory, name + (rgb == 0 ? "-dark.png" : "-light.png")), model -> {
                    NewtonModel newton = new NewtonModel(model);
                    model.setColorModel(model.coloring().models().getFirst());
                    for (int id = 1; id <= 3; id++) {
                        newton.setRootColor(id, rgb);
                    }
                }, (model, view) -> dragRoot(model, view, notation, 1, 1.23, 0.41, false));
            }
            save(new File(directory, name + "-map.png"), model -> showMapOfThird(model),
                    (model, view) -> dragRoot(model, view, notation, 3, 0.4, 0.9, false));
        }
    }

    /** The button stays down. */
    private static void dragRoot(ExplorerModel model, ExplorerView view, Notation notation, int id, double re, double im,
                                 boolean shift) {
        ((ToggleButton) view.scene().lookup("#notation-" + notation.name().toLowerCase(Locale.ROOT))).fire();
        Root from = new NewtonModel(model).roots().find(id).orElseThrow().position();
        drag(model, view, MouseEvent.MOUSE_PRESSED, from.re(), from.im(), false);
        drag(model, view, MouseEvent.MOUSE_DRAGGED, re, im, shift);
        view.scene().getRoot().applyCss();
        view.scene().getRoot().layout();
    }

    private static void drag(ExplorerModel model, ExplorerView view, EventType<MouseEvent> type, double re, double im,
                             boolean shift) {
        PreviewPane pane = view.previewPane();
        Point2D place = pane.localToScene(model.geometry().x(re), model.geometry().y(im));
        Event.fireEvent(pane, new MouseEvent(type, place.getX(), place.getY(), 0, 0, MouseButton.PRIMARY, 1, shift, false, false,
                false, true, false, false, false, false, type == MouseEvent.MOUSE_PRESSED,
                new PickResult(view.scene().getRoot(), place.getX(), place.getY())));
    }

    /** The button for copying the roots of the other fractal, before and after. */
    private static void saveCopying(File directory) throws Exception {
        for (boolean isCopied : new boolean[]{false, true}) {
            save(new File(directory, "copy-roots-" + (isCopied ? "after" : "before") + ".png"), model -> {
                new NewtonModel(model).moveRoot(1, 1.5, 0.5);
                showNova(model).showOtherSide();
            }, (model, view) -> {
                if (isCopied) {
                    ((Button) view.scene().lookup("#copy-roots")).fire();
                }
                ((ScrollPane) view.scene().lookup("#sections")).setVvalue(0.45);
            });
        }
    }

    /** The marks of unsaved scenes, and the question before the app closes. */
    private static void saveUnsaved(File directory) throws Exception {
        Path files = Files.createTempDirectory(directory.toPath(), "scenes-");
        ExplorerModel model = new ExplorerModel();
        FakeDialogs answers = new FakeDialogs();
        ExplorerView view = Fx.call(() -> new ExplorerView(model, UserSettings.temporary(files), answers, new FakeFileViewer()));
        Stage stage = Fx.call(() -> {
            Stage created = new Stage();
            view.attachTo(created);
            created.show();
            new NewtonModel(model).moveRoot(1, 1.5, 0.5);
            answers.file = files.resolve("a-spiral-with-eight-roots-and-a-very-long-name-for-a-file.json");
            view.document().saveAs();
            new NewtonModel(model).moveRoot(1, 1.5, 0.6);
            showMandelbrot(model);
            new MandelbrotModel(model).moveTo(-0.1, 0.7);
            showNova(model).moveRoot(1, 1.5, 0.7);
            answers.file = files.resolve("flower.json");
            view.document().saveAs();
            return created;
        });
        waitForPicture(model, view);
        write(new File(directory, "unsaved-line.png"), stage.getScene());
        write(new File(directory, "unsaved-list.png"), Fx.call(() -> {
            ComboBox<?> chooser = (ComboBox<?>) view.scene().lookup("#fractal");
            chooser.show();
            return ((ComboBoxListViewSkin<?>) chooser.getSkin()).getPopupContent().getScene();
        }));
        Fx.run(() -> {
            ((ComboBox<?>) view.scene().lookup("#fractal")).hide();
            new NovaModel(model).moveRoot(1, 1.5, 0.8);
        });
        Platform.runLater(() -> new WindowDialogs(() -> stage).askWhatToSave(
                view.document().filesProperty().get().stream().filter(SceneFile::isUnsaved).toList()));
        Fx.waitFor("the question is shown", () -> question() != null);
        write(new File(directory, "unsaved-question.png"), Fx.call(() -> question().getScene()));
        Fx.run(() -> {
            question().getScene().getWindow().hide();
            stage.close();
            view.close();
        });
    }

    /** Null if there is none. */
    private static DialogPane question() {
        return Window.getWindows().stream().map(window -> window.getScene().getRoot()).filter(DialogPane.class::isInstance)
                .map(DialogPane.class::cast).findFirst().orElse(null);
    }

    private static void showPolar(ExplorerView view) {
        ((ToggleButton) view.scene().lookup("#notation-polar")).fire();
        view.scene().getRoot().applyCss();
        view.scene().getRoot().layout();
    }

    @SuppressWarnings("unchecked")
    private static void arrange(ExplorerView view, RootPattern.Kind kind) {
        ((Button) view.scene().lookup("#arrange-roots")).fire();
        ((ComboBox<RootPattern.Kind>) view.scene().lookup("#arrange-pattern")).setValue(kind);
        view.scene().getRoot().applyCss();
        view.scene().getRoot().layout();
    }

    private static void saveMandelbrot(File directory) throws Exception {
        save(new File(directory, "mandelbrot.png"), WindowPicture::showMandelbrot, (model, view) -> { });
        double[][] places = {{-0.7453, 0.1127, 0.01}, {-0.7436438870371587, 0.13182590420531198, 1e-6}, {-1.7548776662466927, 0, 0.05}};
        String[] names = {"valley", "deep", "small-copy"};
        for (int i = 0; i < places.length; i++) {
            Viewport place = new Viewport(places[i][0], places[i][1], places[i][2]);
            save(new File(directory, "mandelbrot-" + names[i] + ".png"), model -> {
                showMandelbrot(model);
                model.setPreviewQuality(new Quality(5000, 2));
                model.setViewport(place);
            }, (model, view) -> { });
        }
        // Every other palette at the same place, to compare them.
        ColorModel byPalette = MandelbrotFractal.INSTANCE.colorModels().getFirst();
        ColorListSetting colors = (ColorListSetting) byPalette.settings().getFirst();
        for (int i = 1; i < colors.readyMade().size(); i++) {
            List<Integer> chosen = colors.readyMade().get(i).colors();
            save(new File(directory, "mandelbrot-palette-" + (i + 1) + ".png"), model -> {
                showMandelbrot(model);
                model.setPreviewQuality(new Quality(2000, 2));
                model.setViewport(new Viewport(-0.7453, 0.1127, 0.01));
                model.setColorSetting(byPalette, colors, chosen);
            }, (model, view) -> { });
        }
        save(new File(directory, "mandelbrot-grayscale.png"), model -> {
            showMandelbrot(model);
            model.setColorModel(model.coloring().models().getLast());
        }, (model, view) -> { });
        savePaletteMenu(new File(directory, "mandelbrot-palette-menu.png"));
    }

    /** The status bar on all sides, with the longest texts, and the names of the handles. */
    private static void saveStatus(File directory) throws Exception {
        save(new File(directory, "status-newton.png"), model -> addFiveRoots(model), (model, view) -> {
            Root last = new NewtonModel(model).roots().positions().getLast();
            hover(model, view, last.re(), last.im());
        });
        save(new File(directory, "status-newton-map.png"), model -> {
            showMapOfThird(model).moveTo(-0.123456789, -2.123456789);
            model.setViewport(new Viewport(-0.1, -2.1, 0.0001));
        }, (model, view) -> hover(model, view, -0.10002, -2.10002));
        save(new File(directory, "status-newton-map-black.png"), model -> showMapOfThird(model).moveTo(-1, 2),
                (model, view) -> hover(model, view, 0, 2.95));
        save(new File(directory, "status-nova-map.png"), model -> showNova(model).moveTo(-0.123456789, -0.123456789),
                (model, view) -> hover(model, view, 0.7, 0.5));
        save(new File(directory, "status-nova.png"), model -> showNova(model).open(-0.123456789, -0.123456789),
                (model, view) -> hover(model, view, -0.9, -0.9));
        save(new File(directory, "status-mandelbrot.png"), model -> {
            showMandelbrot(model);
            model.setPreviewQuality(new Quality(5000, 2));
            model.setViewport(new Viewport(-0.7436438870371587, 0.13182590420531198, 1e-6));
        }, (model, view) -> hover(model, view, -0.7436438870371587, 0.13182590420531198));
        save(new File(directory, "status-julia.png"), model -> {
            showMandelbrot(model);
            new MandelbrotModel(model).open(-0.123456789, -0.745123456);
        }, (model, view) -> hover(model, view, 0, 0));
    }

    /** Puts the pointer on the marked point. */
    private static void hover(MarkedPoint c, ExplorerView view) {
        hover(c.explorer(), view, c.re(), c.im());
    }

    private static void hover(ExplorerModel model, ExplorerView view, double re, double im) {
        CanvasGeometry geometry = model.geometry();
        PreviewPane pane = view.previewPane();
        Point2D place = pane.localToScene(geometry.x(re), geometry.y(im));
        Event.fireEvent(pane, new MouseEvent(MouseEvent.MOUSE_MOVED, place.getX(), place.getY(), 0, 0, MouseButton.NONE,
                0, false, false, false, false, false, false, false, false, false, true,
                new PickResult(view.scene().getRoot(), place.getX(), place.getY())));
    }

    private static void saveNewtonMap(File directory) throws Exception {
        save(new File(directory, "newton-map.png"), model -> new NewtonModel(model).showOtherSide(), (model, view) -> { });
        save(new File(directory, "newton-map-mockup.png"), model -> showMapOfThird(model).moveTo(0, 2.95), (model, view) -> { });
        save(new File(directory, "newton-map-black.png"), model -> {
            showMapOfThird(model).moveTo(0, 2.95);
            model.setPreviewQuality(new Quality(1000, 2));
            model.setViewport(new Viewport(0, 2.95, 0.2));
        }, (model, view) -> { });
        save(new File(directory, "newton-map-black-picture.png"), model -> showMapOfThird(model).open(0, 2.95),
                (model, view) -> { });
        save(new File(directory, "newton-map-eight-roots.png"), model -> {
            NewtonModel newton = addFiveRoots(model);
            newton.selectRoot(4);
            newton.showOtherSide();
        }, (model, view) -> { });
        save(new File(directory, "newton-map-other-factor.png"), model -> {
            NewtonModel newton = showMapOfThird(model);
            newton.setFactor(1.3, 0);
        }, (model, view) -> { });
        save(new File(directory, "newton-map-two-roots.png"), model -> {
            NewtonModel newton = new NewtonModel(model);
            newton.removeRoot(3);
            newton.showOtherSide();
        }, (model, view) -> { });
        save(new File(directory, "newton-small-map.png"), model -> new NewtonModel(model).selectRoot(2), (model, view) -> {
            ((TitledPane) view.scene().lookup("#section-newton-map")).setExpanded(true);
            view.scene().getRoot().layout();
            ((ScrollPane) view.scene().lookup("#sections")).setVvalue(0.6);
        });
    }

    /** With the others at -1 and 1, as in the mockup of the design. */
    private static NewtonModel showMapOfThird(ExplorerModel model) {
        NewtonModel newton = new NewtonModel(model);
        newton.moveRoot(1, -1, 0);
        newton.moveRoot(2, 1, 0);
        newton.selectRoot(3);
        newton.showOtherSide();
        return newton;
    }

    private static void saveNova(File directory) throws Exception {
        save(new File(directory, "nova-map.png"), WindowPicture::showNova, (model, view) -> hover(new NovaModel(model), view));
        for (PointSection.Known known : NovaControls.KNOWN) {
            String name = known.name().toLowerCase(Locale.ROOT).replace(' ', '-');
            save(new File(directory, "nova-" + name + ".png"), model -> showNova(model).open(known.re(), known.im()),
                    (model, view) -> hover(new NovaModel(model), view));
        }
        save(new File(directory, "nova-map-small-copy.png"), model -> {
            showNova(model);
            model.setPreviewQuality(new Quality(2000, 2));
            model.setViewport(new Viewport(-0.66, 0, 0.05));
        }, (model, view) -> { });
        save(new File(directory, "nova-map-other-factor.png"), model -> showNova(model).setFactor(0.8, 0.45),
                (model, view) -> {
                    ((TitledPane) view.scene().lookup("#section-nova-factor")).setExpanded(true);
                    view.scene().getRoot().layout();
                    ((ScrollPane) view.scene().lookup("#sections")).setVvalue(0.55);
                });
        save(new File(directory, "nova-other-factor.png"), model -> {
            NovaModel nova = showNova(model);
            nova.setFactor(1.6, 0);
            nova.showOtherSide();
            nova.selectRoot(2);
        }, (model, view) -> { });
        save(new File(directory, "nova-map-free-start.png"), model -> {
            NovaModel nova = showNova(model);
            nova.setFactor(1.3, 0);
            nova.startAt(0.5, 0.25);
        }, (model, view) -> { });
        for (ColorModel colorModel : NovaFractal.INSTANCE.colorModels()) {
            save(new File(directory, "nova-map-" + colorModel.id() + ".png"), model -> {
                showNova(model);
                model.setColorModel(colorModel);
            }, (model, view) -> ((ScrollPane) view.scene().lookup("#sections")).setVvalue(1));
        }
    }

    private static NovaModel showNova(ExplorerModel model) {
        model.chooseFractal(NovaModule.INSTANCE, SceneState.startingWith(NovaModule.INSTANCE.start()));
        return new NovaModel(model);
    }

    /** Both sides of the pair. The small pictures are waited for, too. */
    private static void saveJulia(File directory) throws Exception {
        save(new File(directory, "julia-map.png"), WindowPicture::showMandelbrot,
                (model, view) -> hover(new MandelbrotModel(model), view));
        for (PointSection.Known known : MandelbrotControls.KNOWN) {
            String name = known.name().toLowerCase(Locale.ROOT).replace(' ', '-');
            save(new File(directory, "julia-" + name + ".png"), model -> {
                showMandelbrot(model);
                model.setPreviewQuality(new Quality(1000, 2));
                new MandelbrotModel(model).open(known.re(), known.im());
                model.setPreviewQuality(new Quality(1000, 2));
            }, (model, view) -> { });
        }
        save(new File(directory, "julia-zoomed-map.png"), model -> {
            showMandelbrot(model);
            model.setViewport(new Viewport(-0.7453, 0.1127, 0.01));
            new MandelbrotModel(model).open(-0.7463, 0.1102);
        }, (model, view) -> { });
    }

    private static void savePaletteMenu(File file) throws Exception {
        ExplorerModel model = new ExplorerModel();
        ExplorerView view = Fx.call(() -> WindowTest.createView(model));
        Stage stage = Fx.call(() -> {
            Stage created = new Stage();
            created.setScene(view.scene());
            created.show();
            showMandelbrot(model);
            view.scene().getRoot().applyCss();
            view.scene().getRoot().layout();
            for (int i = 0; i < 3; i++) {
                ((Button) view.scene().lookup("#palette-colors-add")).fire();
            }
            return created;
        });
        waitForPicture(model, view);
        write(new File(file.getParentFile(), "mandelbrot-eight-colors.png"), view.scene());
        Scene menu = Fx.call(() -> {
            palette(view).show();
            return palette(view).getItems().getFirst().getParentPopup().getScene();
        });
        write(file, menu);
        Fx.run(() -> {
            stage.close();
            view.close();
        });
    }

    private static void showMandelbrot(ExplorerModel model) {
        model.chooseFractal(MandelbrotModule.INSTANCE, SceneState.startingWith(MandelbrotModule.INSTANCE.start()));
    }

    private static MenuButton palette(ExplorerView view) {
        return (MenuButton) view.scene().lookup("#palette-colors");
    }

    private static void saveColorPopup(File file, int rgb) throws Exception {
        ExplorerModel model = new ExplorerModel();
        ExplorerView view = Fx.call(() -> WindowTest.createView(model));
        Stage stage = Fx.call(() -> {
            Stage created = new Stage();
            created.setScene(view.scene());
            created.show();
            new NewtonModel(model).setRootColor(1, rgb);
            return created;
        });
        waitForPicture(model, view);
        Scene popup = Fx.call(() -> {
            ColorButton button = (ColorButton) view.scene().lookup("#root-1-color");
            button.fire();
            return button.popup().getScene();
        });
        write(new File(file.getParentFile(), "with-" + file.getName()), view.scene());
        write(file, popup);
        Fx.run(() -> {
            stage.close();
            view.close();
        });
    }

    /** The dialogs for the final render, and the panel that shows its progress. */
    private static void saveExport(File directory) throws Exception {
        Path renders = Files.createTempDirectory(directory.toPath(), "renders-");
        ExplorerModel model = new ExplorerModel();
        ExplorerView view = Fx.call(() -> WindowTest.createView(model, renders));
        Stage stage = Fx.call(() -> {
            Stage created = new Stage();
            view.attachTo(created);
            created.show();
            addFiveRoots(model);
            model.setOutputSize(new ImageSize(3840, 2160));
            return created;
        });
        waitForPicture(model, view);
        Fx.run(() -> ((Button) view.scene().lookup("#export-image")).fire());
        Fx.waitFor("the folder was checked", () -> !((Button) dialog("export-dialog").lookup("#export-start")).isDisabled());
        waitForPicture(model, view);
        write(new File(directory, "export-frame.png"), stage.getScene());
        write(new File(directory, "export-dialog.png"), dialog("export-dialog").getScene());
        Fx.run(() -> {
            selectUnit(PrintSize.Unit.CENTIMETERS);
            model.setOutputSize(new ImageSize(30000, 60000));
            ((TextField) dialog("export-dialog").lookup("#export-folder-name")).setText("a:b");
        });
        write(new File(directory, "export-dialog-problem.png"), dialog("export-dialog").getScene());
        Fx.run(() -> {
            ((TextField) dialog("export-dialog").lookup("#export-folder-name")).setText("");
            model.setOutputSize(new ImageSize(7087, 4724));
        });
        Fx.waitFor("the folder was checked", () -> !((Button) dialog("export-dialog").lookup("#export-start")).isDisabled());
        Fx.run(() -> ((Button) dialog("export-dialog").lookup("#export-start")).fire());
        Fx.waitFor("some tiles are finished", () -> view.exports().status().done() > 60);
        write(new File(directory, "job-running.png"), stage.getScene());
        Fx.run(() -> view.exports().pause());
        Fx.waitFor("it is paused", () -> !view.exports().isBusy());
        write(new File(directory, "job-paused.png"), stage.getScene());
        Fx.run(() -> view.exports().cancel());
        write(new File(directory, "job-cancelled.png"), stage.getScene());

        Fx.run(() -> {
            model.setOutputSize(new ImageSize(600, 400));
            view.exports().start(new ExportModel.Request(new RenderFolders.Choice(renders, "eight-roots", "", null),
                    model.state().renderSettings(OptionalInt.of(300)), model.state().coloringWithParts()));
        });
        Fx.waitFor("the image is finished", () -> !view.exports().isBusy());
        write(new File(directory, "job-finished.png"), stage.getScene());
        Fx.run(() -> openRender(view));
        Fx.waitFor("the renders are listed", () -> ((ListView<?>) dialog("open-render-dialog").lookup("#render-list"))
                .getItems().size() == 2);
        write(new File(directory, "open-render.png"), dialog("open-render-dialog").getScene());
        Fx.run(() -> {
            stage.close();
            view.close();
        });
    }

    @SuppressWarnings("unchecked")
    private static void selectUnit(PrintSize.Unit unit) {
        ((ComboBox<PrintSize.Unit>) dialog("export-dialog").lookup("#export-unit")).setValue(unit);
    }

    private static void openRender(ExplorerView view) {
        ((MenuBar) view.scene().lookup(".menu-bar")).getMenus().getFirst().getItems().stream()
                .filter(item -> "Open render...".equals(item.getText())).findFirst().orElseThrow().fire();
    }

    private static DialogPane dialog(String id) {
        return (DialogPane) Window.getWindows().stream().map(window -> window.getScene().getRoot())
                .filter(root -> id.equals(root.getId())).findFirst().orElseThrow();
    }

    private static NewtonModel addFiveRoots(ExplorerModel model) {
        NewtonModel newton = new NewtonModel(model);
        double[] positions = {1.9, 0.4, 0.3, 1.2, -1.2, 0.9, -0.4, -0.5, 0.9, -1.1};
        for (int i = 0; i < positions.length; i += 2) {
            newton.addRoot(new Root(positions[i], positions[i + 1]));
        }
        return newton;
    }

    private static void save(File file, Consumer<ExplorerModel> prepare, BiConsumer<ExplorerModel, ExplorerView> decorate)
            throws Exception {
        ExplorerModel model = new ExplorerModel();
        ExplorerView view = Fx.call(() -> WindowTest.createView(model));
        Stage stage = Fx.call(() -> {
            Stage created = new Stage();
            created.setScene(view.scene());
            created.show();
            prepare.accept(model);
            return created;
        });
        waitForPicture(model, view);
        Fx.run(() -> decorate.accept(model, view));
        write(file, view.scene());
        Fx.run(() -> {
            stage.close();
            view.close();
        });
    }

    private static void waitForPicture(ExplorerModel model, ExplorerView view) throws Exception {
        Fx.waitFor("the picture is final", () -> {
            PaintedFrame frame = view.preview().frameProperty().get();
            return frame != null && frame.isFinal() && frame.request().equals(model.previewRequestProperty().get())
                    && frame.coloring() == model.sceneColoring();
        });
        if (Fx.call(view::controls) instanceof MandelbrotControls controls) {
            Fx.waitFor("the small picture is final", () -> controls.otherSide().isFinal());
        } else if (Fx.call(view::controls) instanceof NovaControls controls) {
            Fx.waitFor("the small picture is final", () -> controls.otherSide().isFinal());
        } else if (Fx.call(view::controls) instanceof NewtonControls controls && new NewtonModel(model).isMapShown()) {
            Fx.waitFor("the small picture is final", () -> controls.otherSide().isFinal());
        }
    }

    private static void write(File file, Scene scene) throws Exception {
        Thread.sleep(300); // for the layout of a window that has just changed
        BufferedImage picture = Fx.call(() -> {
            SnapshotParameters parameters = new SnapshotParameters();
            Window window = scene.getWindow();
            parameters.setTransform(Transform.scale(window.getOutputScaleX(), window.getOutputScaleY()));
            return copy(scene.getRoot().snapshot(parameters, null));
        });
        ImageIO.write(picture, "png", file);
        System.out.println(file);
    }

    private static BufferedImage copy(WritableImage image) {
        BufferedImage copy = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < copy.getHeight(); y++) {
            for (int x = 0; x < copy.getWidth(); x++) {
                copy.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            }
        }
        return copy;
    }
}

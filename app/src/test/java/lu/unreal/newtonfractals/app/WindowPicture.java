package lu.unreal.newtonfractals.app;

import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.image.WritableImage;
import javafx.scene.transform.Transform;
import javafx.stage.Stage;
import javafx.stage.Window;

import lu.unreal.newtonfractals.coloring.ColorListSetting;
import lu.unreal.newtonfractals.coloring.ColorModel;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.mandelbrot.MandelbrotFractal;
import lu.unreal.newtonfractals.fractal.newton.NewtonFractal;
import lu.unreal.newtonfractals.fractal.newton.Root;
import lu.unreal.newtonfractals.scene.FrameShape;
import lu.unreal.newtonfractals.scene.ImageSize;
import lu.unreal.newtonfractals.scene.Quality;

import java.util.List;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.OptionalInt;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Saves pictures of the real window, to look at by hand. Run it with {@code gradlew :app:windowPictures}. */
final class WindowPicture {

    public static void main(String[] args) throws Exception {
        File directory = new File(args[0]);
        directory.mkdirs();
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
        saveMandelbrot(directory);
        saveColorPopup(new File(directory, "color-popup.png"), 0x2A9D8F);
        saveColorPopup(new File(directory, "color-popup-palette.png"), 0xFF8000);
        saveExport(directory);
        System.exit(0);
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

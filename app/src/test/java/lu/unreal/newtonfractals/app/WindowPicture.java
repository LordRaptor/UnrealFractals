package lu.unreal.newtonfractals.app;

import javafx.geometry.Rectangle2D;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.image.WritableImage;
import javafx.scene.transform.Transform;
import javafx.stage.Stage;

import lu.unreal.newtonfractals.coloring.ColorModel;
import lu.unreal.newtonfractals.fractal.newton.NewtonFractal;
import lu.unreal.newtonfractals.fractal.newton.Root;
import lu.unreal.newtonfractals.scene.FrameShape;
import lu.unreal.newtonfractals.scene.Quality;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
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
            addFiveRoots(model);
            model.setFactor(0.8, 0.45);
            model.selectRoot(6);
        }, (model, view) -> view.previewPane().rootHandles().setHovered(2));
        for (ColorModel colorModel : NewtonFractal.INSTANCE.colorModels()) {
            BiConsumer<ExplorerModel, ExplorerView> scrollDown =
                    (model, view) -> ((ScrollPane) view.scene().lookup(".sidebar")).setVvalue(1);
            save(new File(directory, "colors-" + colorModel.id() + "-start.png"),
                    model -> model.setColorModel(colorModel), scrollDown);
            save(new File(directory, "colors-" + colorModel.id() + "-eight-roots.png"), model -> {
                addFiveRoots(model);
                model.setFactor(0.8, 0.45);
                model.setColorModel(colorModel);
                model.handlesVisibleProperty().set(false);
            }, scrollDown);
        }
        save(new File(directory, "no-roots.png"), model -> {
            for (int id = 1; id <= 3; id++) {
                model.removeRoot(id);
            }
        }, (model, view) -> { });
        save(new File(directory, "sixty-four-roots.png"), model -> {
            while (model.addRootInView()) {
                model.selectRoot(RootList.NONE);
            }
            model.selectRoot(40);
        }, (model, view) -> ((ScrollPane) view.scene().lookup(".sidebar")).setVvalue(1));
        System.exit(0);
    }

    private static void addFiveRoots(ExplorerModel model) {
        double[] positions = {1.9, 0.4, 0.3, 1.2, -1.2, 0.9, -0.4, -0.5, 0.9, -1.1};
        for (int i = 0; i < positions.length; i += 2) {
            model.addRoot(new Root(positions[i], positions[i + 1]));
        }
    }

    private static void save(File file, Consumer<ExplorerModel> prepare, BiConsumer<ExplorerModel, ExplorerView> decorate)
            throws Exception {
        ExplorerModel model = new ExplorerModel();
        ExplorerView view = Fx.call(() -> new ExplorerView(model));
        Stage stage = Fx.call(() -> {
            Stage created = new Stage();
            created.setScene(view.scene());
            created.show();
            prepare.accept(model);
            return created;
        });
        Fx.waitFor("the picture is final", () -> {
            PaintedFrame frame = view.preview().frameProperty().get();
            return frame != null && frame.isFinal() && frame.request().equals(model.previewRequestProperty().get())
                    && frame.coloring() == model.sceneColoring();
        });
        BufferedImage picture = Fx.call(() -> {
            decorate.accept(model, view);
            SnapshotParameters parameters = new SnapshotParameters();
            parameters.setTransform(Transform.scale(stage.getOutputScaleX(), stage.getOutputScaleY()));
            return copy(view.scene().getRoot().snapshot(parameters, null));
        });
        Fx.run(() -> {
            stage.close();
            view.close();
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

package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.engine.PreviewRequest;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileRegion;
import lu.unreal.newtonfractals.fractal.mandelbrot.MandelbrotFractal;
import lu.unreal.newtonfractals.scene.SceneCodec;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Opens scenes of the Mandelbrot set that were saved when it was new. They stand for the files of the users, so never save them
 * again with a newer version, and never adapt the pictures next to them.
 */
class SavedMandelbrotTest {

    private static final int WIDTH = 120;
    private static final int HEIGHT = 80;
    /** A last bit that differs on another computer can choose the next color of the 4096 that a palette is blended to. */
    private static final int TOLERANCE = 3;

    @ParameterizedTest
    @ValueSource(strings = {"mandelbrot-start", "mandelbrot-own-colors", "mandelbrot-deep", "mandelbrot-grayscale"})
    void aSceneGivesTheSamePictureAsWhenItWasSaved(String name) throws Exception {
        ExplorerModel model = new ExplorerModel();
        model.setCanvas(WIDTH, HEIGHT, 1);
        FakeDialogs dialogs = new FakeDialogs();
        dialogs.file = saved(name + ".json");
        new SceneDocument(model, dialogs, UserSettings.temporary(Path.of("renders"))).open();
        assertEquals(List.of("open in null"), dialogs.calls);

        PreviewRequest request = model.previewRequestProperty().get();
        TileData data = new TileData(request.kernel().channels(), WIDTH, HEIGHT);
        request.kernel().compute(new TileRegion(request.viewport().grid(WIDTH, HEIGHT), 0, 0, WIDTH, HEIGHT), data,
                Cancellation.NEVER);
        int[] actual = new int[WIDTH * HEIGHT];
        model.sceneColoring().forPicture(model.state().pictureSource()).color(data, actual);
        BufferedImage expected = ImageIO.read(saved(name + ".png").toFile());
        for (int i = 0; i < actual.length; i++) {
            for (int shift = 0; shift < 24; shift += 8) {
                assertEquals(expected.getRGB(i % WIDTH, i / WIDTH) >> shift & 0xFF, actual[i] >> shift & 0xFF, TOLERANCE,
                        i % WIDTH + ", " + i / WIDTH);
            }
        }
        assertEquals(Files.readString(dialogs.file).replace("\r\n", "\n"),
                new SceneCodec(List.of(MandelbrotFractal.INSTANCE)).write(model.state().toScene()));
    }

    private static Path saved(String name) throws Exception {
        return Path.of(SavedMandelbrotTest.class.getResource("saved/" + name).toURI());
    }
}

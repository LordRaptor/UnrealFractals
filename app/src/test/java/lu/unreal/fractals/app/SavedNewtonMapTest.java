package lu.unreal.fractals.app;

import lu.unreal.fractals.engine.Cancellation;
import lu.unreal.fractals.engine.PreviewRequest;
import lu.unreal.fractals.engine.TileData;
import lu.unreal.fractals.engine.TileRegion;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.newton.Root;
import lu.unreal.fractals.scene.Quality;
import lu.unreal.fractals.scene.SceneCodec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Opens scenes with the map of a root that were saved when that was new. As with {@link SavedMandelbrotTest}, never save them
 * again with a newer version, and never adapt the pictures. {@link SavedFilesTest} has those from before there was a map.
 */
class SavedNewtonMapTest {

    private static final int WIDTH = 120;
    private static final int HEIGHT = 80;
    /** See {@link SavedMandelbrotTest}. */
    private static final int TOLERANCE = 3;

    private final ExplorerModel model = new ExplorerModel();
    private final NewtonModel newton = new NewtonModel(model);

    private void open(String name) throws Exception {
        model.setCanvas(WIDTH, HEIGHT, 1);
        FakeDialogs dialogs = new FakeDialogs();
        dialogs.file = saved(name + ".json");
        new SceneDocument(model, dialogs, UserSettings.temporary(Path.of("renders"))).open();
        assertEquals(List.of("open in null"), dialogs.calls);
    }

    @ParameterizedTest
    @ValueSource(strings = {"newton-map-start", "newton-map-black", "newton-map-five-roots", "newton-with-map"})
    void aSceneGivesTheSamePictureAsWhenItWasSaved(String name) throws Exception {
        open(name);
        int[] actual = picture();
        BufferedImage expected = ImageIO.read(saved(name + ".png").toFile());
        for (int i = 0; i < actual.length; i++) {
            for (int shift = 0; shift < 24; shift += 8) {
                assertEquals(expected.getRGB(i % WIDTH, i / WIDTH) >> shift & 0xFF, actual[i] >> shift & 0xFF, TOLERANCE,
                        i % WIDTH + ", " + i / WIDTH);
            }
        }
        assertEquals(Files.readString(saved(name + ".json")).replace("\r\n", "\n"),
                new SceneCodec(model.modules().fractals()).write(model.state().toScene()));
    }

    /** Files from before there was a map stay as they are, to the last byte, also after a look at the map. */
    @ParameterizedTest
    @ValueSource(strings = {"start", "classic-periodic", "classic-smooth", "factor", "grayscale", "root-colors"})
    void olderFilesAreWrittenAgainAsTheyWere(String name) throws Exception {
        open(name);
        String before = Files.readString(saved(name + ".json")).replace("\r\n", "\n");
        assertEquals(before, new SceneCodec(model.modules().fractals()).write(model.state().toScene()));
        newton.showOtherSide();
        newton.showOtherSide();
        assertEquals(before, new SceneCodec(model.modules().fractals()).write(model.state().toScene()));
    }

    @Test
    void theOtherSideIsAsItWasLeft() throws Exception {
        open("newton-map-start");
        assertTrue(newton.isMapShown());
        assertEquals(new Root(1, 0), new Root(newton.re(), newton.im()));
        assertEquals(new Viewport(0, 0, 4), newton.otherSide().viewport());
        open("newton-map-black");
        assertEquals(3, newton.linkedNumber());
        assertEquals(new Root(0, 2.95), new Root(newton.re(), newton.im()));
        assertEquals(new Quality(4000, 3), model.state().finalQuality());
        newton.showOtherSide();
        assertEquals(new Viewport(0.25, 0.5, 3), model.viewport());
        assertEquals(new Quality(150, 2), model.state().previewQuality());
        open("newton-map-five-roots");
        assertEquals(4, newton.linkedNumber());
        assertEquals(new Root(0.5, 1.25), new Root(newton.re(), newton.im()));
        assertEquals(0x123456, newton.roots().colors().get(1));
        open("newton-with-map");
        assertFalse(newton.isMapShown());
        assertEquals(4, newton.linkedNumber());
        assertEquals(new Viewport(-0.5, 0, 6), newton.otherSide().viewport());
    }

    private int[] picture() {
        PreviewRequest request = model.previewRequestProperty().get();
        TileData data = new TileData(request.kernel().channels(), WIDTH, HEIGHT);
        request.kernel().compute(new TileRegion(request.viewport().grid(WIDTH, HEIGHT), 0, 0, WIDTH, HEIGHT), data,
                Cancellation.NEVER);
        int[] colors = new int[WIDTH * HEIGHT];
        model.sceneColoring().forPicture(model.state().pictureSource()).color(data, colors);
        return colors;
    }

    private static Path saved(String name) throws Exception {
        return Path.of(SavedNewtonMapTest.class.getResource("saved/" + name).toURI());
    }
}

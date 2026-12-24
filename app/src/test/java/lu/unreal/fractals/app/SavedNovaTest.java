package lu.unreal.fractals.app;

import lu.unreal.fractals.app.NovaContent.Point;
import lu.unreal.fractals.app.NovaContent.Start;
import lu.unreal.fractals.engine.Cancellation;
import lu.unreal.fractals.engine.PreviewRequest;
import lu.unreal.fractals.engine.TileData;
import lu.unreal.fractals.engine.TileRegion;
import lu.unreal.fractals.engine.Viewport;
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

/**
 * Opens scenes with Nova fractals that were saved when those were new. As with {@link SavedMandelbrotTest}, never save them
 * again with a newer version, and never adapt the pictures.
 */
class SavedNovaTest {

    private static final int WIDTH = 120;
    private static final int HEIGHT = 80;
    /** See {@link SavedMandelbrotTest}. */
    private static final int TOLERANCE = 3;

    private final ExplorerModel model = new ExplorerModel();

    private void open(String name) throws Exception {
        model.setCanvas(WIDTH, HEIGHT, 1);
        FakeDialogs dialogs = new FakeDialogs();
        dialogs.file = saved(name + ".json");
        new SceneDocument(model, dialogs, UserSettings.temporary(Path.of("renders"))).open();
        assertEquals(List.of("open in null"), dialogs.calls);
    }

    @ParameterizedTest
    @ValueSource(strings = {"nova-map-start", "nova-start", "nova-detail", "nova-map-free"})
    void aSceneGivesTheSamePictureAsWhenItWasSaved(String name) throws Exception {
        open(name);
        int[] actual = picture(model);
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

    @Test
    void theOtherSideIsAsItWasLeft() throws Exception {
        NovaModel nova = new NovaModel(model);
        open("nova-start");
        assertEquals(new Point(-0.46, 0.03), nova.content().c());
        assertEquals(Start.ofRoot(1), nova.content().start());
        assertEquals(new Viewport(-0.35, 0, 2), nova.otherSide().viewport());
        open("nova-map-start");
        assertEquals(new Point(-0.46, 0.03), nova.content().c());
        assertEquals(new Viewport(1, 0, 5), nova.otherSide().viewport());
        open("nova-detail");
        assertEquals(Start.ofRoot(2), nova.content().start());
        nova.showOtherSide();
        assertEquals(new Viewport(-0.25, 0.5, 0.75), model.viewport());
        assertEquals(new Quality(800, 2), model.state().previewQuality());
        assertEquals(new Quality(4000, 3), model.state().finalQuality());
        open("nova-map-free");
        assertEquals(Start.at(0.5, 0.25), nova.content().start());
        assertEquals(new Point(0.125, -0.5), nova.content().c());
    }

    private static int[] picture(ExplorerModel model) {
        PreviewRequest request = model.previewRequestProperty().get();
        TileData data = new TileData(request.kernel().channels(), WIDTH, HEIGHT);
        request.kernel().compute(new TileRegion(request.viewport().grid(WIDTH, HEIGHT), 0, 0, WIDTH, HEIGHT), data,
                Cancellation.NEVER);
        int[] colors = new int[WIDTH * HEIGHT];
        model.sceneColoring().forPicture(model.state().pictureSource()).color(data, colors);
        return colors;
    }

    private static Path saved(String name) throws Exception {
        return Path.of(SavedNovaTest.class.getResource("saved/" + name).toURI());
    }
}

package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.coloring.Coloring;
import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.engine.PreviewRequest;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileRegion;
import lu.unreal.newtonfractals.export.ImageExport;
import lu.unreal.newtonfractals.fractal.newton.NewtonFractal;
import lu.unreal.newtonfractals.scene.SceneCodec;
import lu.unreal.newtonfractals.storage.StoredRender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Opens scenes and a render that were saved on 2026-12-24, when the app only knew Newton fractals. They stand for the files
 * of the users, so never save them again with a newer version, and never adapt the pictures next to them.
 */
class SavedFilesTest {

    private static final int WIDTH = 120;
    private static final int HEIGHT = 80;
    /** Functions such as {@code Math.pow} may differ in the last bit on another computer, which can change the rounding. */
    private static final int TOLERANCE = 1;

    @TempDir
    Path folder;
    private final ExplorerModel model = new ExplorerModel();
    private final FakeDialogs dialogs = new FakeDialogs();
    private final SceneDocument document = new SceneDocument(model, dialogs, UserSettings.temporary(Path.of("renders")));

    @BeforeEach
    void setCanvas() {
        model.setCanvas(WIDTH, HEIGHT, 1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"start", "factor", "root-colors", "classic-periodic", "classic-smooth", "grayscale"})
    void aSceneGivesTheSamePictureAsWhenItWasSaved(String name) throws Exception {
        Path file = saved(name + ".json");
        dialogs.file = file;
        document.open();
        assertEquals(List.of("open in null"), dialogs.calls);
        assertSamePicture(saved(name + ".png"), preview());
        String written = new SceneCodec(List.of(NewtonFractal.INSTANCE)).write(model.state().toScene());
        assertEquals(Files.readString(file).replace("\r\n", "\n"), written);
    }

    @Test
    void aRenderCanBeListedExportedAndLoaded() throws Exception {
        Path render = folder.resolve("render");
        for (String name : List.of("render.json", "coloring.json", "render.lock", "tiles/0-0.tile")) {
            Path target = render.resolve(name);
            Files.createDirectories(target.getParent());
            Files.copy(saved("render/" + name), target);
        }
        StoredRenders renders =
                new StoredRenders(new Background(Runnable::run, Runnable::run), List.of(NewtonFractal.INSTANCE));
        renders.search(folder);
        StoredRenders.Entry entry = renders.entries().getFirst();
        assertEquals("Complete", entry.state());
        assertEquals("", entry.problem());
        assertTrue(StoredRenders.describe(entry).contains("4 roots, A = 0.9 - 0.2i"), StoredRenders.describe(entry));

        StoredRender stored = entry.render();
        assertNull(ImageExport.start(stored, entry.coloring(), "again.png", false, progress -> { }).completion().join()
                .cause());
        assertSamePicture(saved("render/by-root.png"), ImageIO.read(stored.imageDirectory().resolve("again.png").toFile()));

        assertTrue(document.openRender(stored.settings(), entry.coloring()));
        assertTrue(model.state().renderSettings(stored.settings().dpi()).calculatesSameAs(stored.settings()));
        Coloring colors = model.state().coloringWithRoots();
        assertEquals(entry.coloring(), colors);
    }

    /** What the preview calculates and shows for the scene in the model. */
    private BufferedImage preview() {
        PreviewRequest request = model.previewRequestProperty().get();
        TileData data = new TileData(request.kernel().channels(), WIDTH, HEIGHT);
        request.kernel().compute(new TileRegion(request.viewport().grid(WIDTH, HEIGHT), 0, 0, WIDTH, HEIGHT), data,
                Cancellation.NEVER);
        int[] argb = new int[WIDTH * HEIGHT];
        model.sceneColoring().forPicture(model.state().pictureSource()).color(data, argb);
        BufferedImage picture = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        picture.setRGB(0, 0, WIDTH, HEIGHT, argb, 0, WIDTH);
        return picture;
    }

    private static void assertSamePicture(Path expectedFile, BufferedImage actual) throws IOException {
        BufferedImage expected = ImageIO.read(expectedFile.toFile());
        assertEquals(expected.getWidth(), actual.getWidth());
        assertEquals(expected.getHeight(), actual.getHeight());
        for (int y = 0; y < expected.getHeight(); y++) {
            for (int x = 0; x < expected.getWidth(); x++) {
                for (int shift = 0; shift < 24; shift += 8) {
                    assertEquals(expected.getRGB(x, y) >> shift & 0xFF, actual.getRGB(x, y) >> shift & 0xFF, TOLERANCE,
                            expectedFile.getFileName() + " at " + x + ", " + y);
                }
            }
        }
    }

    private static Path saved(String name) throws URISyntaxException {
        return Path.of(SavedFilesTest.class.getResource("saved/" + name).toURI());
    }
}

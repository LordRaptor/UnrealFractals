package lu.unreal.newtonfractals.app;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The committed files, which are made by {@link AppIcon}. */
class AppIconsTest {

    private static BufferedImage image(int size) throws Exception {
        return ImageIO.read(Objects.requireNonNull(AppIcons.class.getResource("icon/icon-" + size + ".png")));
    }

    @Test
    void everySizeHasTransparentCornersAndAnOpaqueCenter() throws Exception {
        for (int size : AppIcons.SIZES) {
            BufferedImage image = image(size);
            assertEquals(size, image.getWidth());
            assertEquals(size, image.getHeight());
            assertTrue(image.getRGB(0, 0) >>> 24 < 100);
            assertEquals(255, image.getRGB(size / 2, size / 2) >>> 24);
        }
    }

    @Test
    void theWindowsFileHasTheSamePictures() throws Exception {
        byte[] content = Files.readAllBytes(Path.of("src/icon/icon.ico"));
        ByteBuffer file = ByteBuffer.wrap(content).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(1, file.getShort(2));
        assertEquals(AppIcons.SIZES.size(), file.getShort(4));
        List<Integer> sizes = new ArrayList<>();
        for (int i = 0; i < AppIcons.SIZES.size(); i++) {
            int entry = 6 + 16 * i;
            int size = file.get(entry) == 0 ? 256 : file.get(entry);
            if (size < 0) {
                size += 256;
            }
            sizes.add(size);
            int offset = file.getInt(entry + 12);
            BufferedImage expected = image(size);
            if (size == 256) {
                BufferedImage actual = ImageIO.read(new ByteArrayInputStream(content, offset, file.getInt(entry + 8)));
                assertEquals(expected.getRGB(90, 60), actual.getRGB(90, 60));
                continue;
            }
            assertEquals(size, file.getInt(offset + 4));
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    assertEquals(expected.getRGB(x, y), file.getInt(offset + 40 + 4 * ((size - 1 - y) * size + x)));
                }
            }
        }
        assertEquals(AppIcons.SIZES, sizes);
    }
}

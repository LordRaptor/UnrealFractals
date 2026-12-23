package lu.unreal.newtonfractals.export;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.OptionalInt;
import java.util.Random;
import java.util.function.IntUnaryOperator;
import java.util.zip.Adler32;
import java.util.zip.CRC32;
import java.util.zip.InflaterInputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PngWriterTest {

    private static final Random RANDOM = new Random(3);

    private record Chunk(String type, byte[] data) {
    }

    @ParameterizedTest
    @CsvSource({"1, 1, 1", "1, 50, 7", "50, 1, 1", "3, 5, 2", "301, 199, 32", "64, 64, 64", "1000, 700, 341"})
    void otherProgramsReadTheSamePixels(int width, int height, int stripRows) throws IOException {
        List<IntUnaryOperator> pictures = List.of(
                i -> RANDOM.nextInt(), // cannot be compressed
                i -> 0xFF336699,
                i -> i % width / 3 << 16 | i / width << 8 | (i % width + i / width) / 2, // each filter is useful somewhere
                i -> i % width * (i / width) / 50 % 2 == 0 ? 0xFFFFFF : 0);
        for (IntUnaryOperator picture : pictures) {
            int[] pixels = new int[width * height];
            Arrays.setAll(pixels, picture);
            byte[] file = write(pixels, width, height, stripRows, OptionalInt.empty());
            assertTrue(file.length <= PngWriter.maxFileBytes(width, height));
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(file));
            assertEquals(width, image.getWidth());
            assertEquals(height, image.getHeight());
            Arrays.setAll(pixels, i -> pixels[i] | 0xFF000000);
            assertArrayEquals(pixels, image.getRGB(0, 0, width, height, null, 0, width));
            // Checks that the data is one valid zlib stream, including its checksum at the end.
            byte[] rows = new InflaterInputStream(new ByteArrayInputStream(data(chunks(file)))).readAllBytes();
            assertEquals((3 * width + 1) * height, rows.length);
        }
    }

    @Test
    void hasTheChunksInTheRightOrder() throws IOException {
        List<Chunk> chunks = chunks(write(new int[6], 3, 2, 1, OptionalInt.of(300)));
        assertEquals(List.of("IHDR", "sRGB", "pHYs", "IDAT", "IDAT", "IDAT", "IDAT", "IEND"),
                chunks.stream().map(Chunk::type).toList());
        assertArrayEquals(new byte[] {0, 0, 0, 3, 0, 0, 0, 2, 8, 2, 0, 0, 0}, chunks.getFirst().data());
        assertEquals(ByteBuffer.allocate(9).putInt(11811).putInt(11811).put((byte) 1).flip(),
                ByteBuffer.wrap(chunks.get(2).data()));
        assertTrue(chunks(write(new int[6], 3, 2, 1, OptionalInt.empty())).stream()
                .noneMatch(chunk -> chunk.type().equals("pHYs")));
    }

    @Test
    void filtersMakeGradientsSmall() throws IOException {
        int[] pixels = new int[500 * 500];
        Arrays.setAll(pixels, i -> i % 500 / 2 << 16 | i / 500 / 2 << 8 | (i % 500 + i / 500) / 4);
        int size = write(pixels, 500, 500, 250, OptionalInt.empty()).length;
        assertTrue(size < 10_000, "bytes: " + size);
    }

    @Test
    void combinesChecksums() {
        for (int first : new int[] {0, 1, 5, 70_000}) {
            for (int second : new int[] {0, 1, 65_520, 65_521, 200_000}) {
                byte[] bytes = new byte[first + second];
                RANDOM.nextBytes(bytes);
                Arrays.fill(bytes, 0, first / 2, (byte) -1);
                assertEquals(adler(bytes, 0, bytes.length), PngWriter.combineAdler(adler(bytes, 0, first),
                        adler(bytes, first, second), second), first + " and " + second);
            }
        }
    }

    @Test
    void neverEndsAnIncompleteImage() throws IOException {
        PngWriter png = new PngWriter(new ByteArrayOutputStream(), 2, 3, OptionalInt.empty());
        png.append(PngWriter.compress(new int[4], 0, 2, 2, true, false));
        assertThrows(IllegalStateException.class, png::finish);
        assertThrows(IllegalStateException.class, () -> png.append(PngWriter.compress(new int[8], 4, 2, 2, false, true)));
    }

    private static byte[] write(int[] pixels, int width, int height, int stripRows, OptionalInt dpi) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        PngWriter png = new PngWriter(out, width, height, dpi);
        for (int row = 0; row < height; row += stripRows) {
            int rows = Math.min(stripRows, height - row);
            png.append(PngWriter.compress(pixels, row * width, width, rows, row == 0, row + rows == height));
        }
        png.finish();
        return out.toByteArray();
    }

    private static int adler(byte[] bytes, int offset, int length) {
        Adler32 adler = new Adler32();
        adler.update(bytes, offset, length);
        return (int) adler.getValue();
    }

    private static byte[] data(List<Chunk> chunks) {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        chunks.stream().filter(chunk -> chunk.type().equals("IDAT")).forEach(chunk -> data.writeBytes(chunk.data()));
        return data.toByteArray();
    }

    /** Also checks the signature and all checksums. */
    private static List<Chunk> chunks(byte[] file) {
        ByteBuffer in = ByteBuffer.wrap(file);
        assertEquals(0x89504E470D0A1A0AL, in.getLong());
        List<Chunk> chunks = new ArrayList<>();
        while (in.hasRemaining()) {
            byte[] data = new byte[in.getInt()];
            CRC32 crc = new CRC32();
            crc.update(file, in.position(), 4 + data.length);
            byte[] type = new byte[4];
            in.get(type).get(data);
            assertEquals((int) crc.getValue(), in.getInt());
            chunks.add(new Chunk(new String(type), data));
        }
        return chunks;
    }
}

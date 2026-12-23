package lu.unreal.newtonfractals.storage;

import lu.unreal.newtonfractals.engine.Channel;
import lu.unreal.newtonfractals.engine.SampleGrid;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileRegion;
import lu.unreal.newtonfractals.engine.Viewport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TileCodecTest {

    private static final List<Channel> CHANNELS = TestFractal.CHANNELS;
    private static final byte[] HASH = new Random(5).ints(32).collect(ByteArrayOutputStream::new,
            ByteArrayOutputStream::write, (a, b) -> { }).toByteArray();
    private static final SampleGrid GRID = new Viewport(0, 0, 4).grid(1100, 1100);
    private static final TileRegion REGION = new TileRegion(GRID, 512, 1024, 17, 5);
    private static final int FIRST_CHANNEL = TileCodec.HEADER_BYTES;

    @TempDir
    Path directory;

    @ParameterizedTest
    @CsvSource({"1, 1", "1, 76", "512, 1", "76, 76", "512, 512"})
    void everyValueSurvives(int width, int height) throws IOException {
        TileRegion region = new TileRegion(GRID, 0, 512, width, height);
        for (TileData data : List.of(random(width, height), extremes(width, height), new TileData(CHANNELS, width, height))) {
            byte[] file = encode(region, data);
            TileData read = new TileData(CHANNELS, width, height);
            assertTrue(TileCodec.decode(file, HASH, region, CHANNELS, read));
            assertSameValues(data, read);
            assertTrue(looksFinished(file, region));
            assertTrue(file.length <= TileCodec.maxFileBytes(region, CHANNELS));
            assertArrayEquals(file, encode(region, data), "the same values give the same file");
        }
    }

    @Test
    void hasTheDocumentedLayout() {
        ByteBuffer file = ByteBuffer.wrap(encode(REGION, random(17, 5))).order(ByteOrder.LITTLE_ENDIAN);
        byte[] magic = new byte[4];
        file.get(magic);
        assertArrayEquals(new byte[] {'F', 'X', 'T', 'L'}, magic);
        assertEquals(1, file.getInt());
        byte[] hash = new byte[32];
        file.get(hash);
        assertArrayEquals(HASH, hash);
        assertEquals(List.of(512, 1024, 17, 5, 5),
                List.of(file.getInt(), file.getInt(), file.getInt(), file.getInt(), file.getInt()));
        for (int type = 0; type < 5; type++) {
            assertEquals(type, file.get());
            byte[] compressed = new byte[file.getInt()];
            int crc = file.getInt();
            file.get(compressed);
            assertEquals(crc(compressed), crc);
        }
        assertFalse(file.hasRemaining());
    }

    @Test
    void readsOnlySomeChannels() {
        TileData data = random(17, 5);
        TileData read = new TileData(List.of(TestFractal.DOUBLE, TestFractal.SHORT), 17, 5);
        assertTrue(TileCodec.decode(encode(REGION, data), HASH, REGION, CHANNELS, read));
        assertArrayEquals(data.doubles(TestFractal.DOUBLE), read.doubles(TestFractal.DOUBLE));
        assertArrayEquals(data.shorts(TestFractal.SHORT), read.shorts(TestFractal.SHORT));
    }

    @Test
    void rejectsEveryTruncatedFile() throws IOException {
        byte[] file = encode(REGION, random(17, 5));
        for (int length = 0; length < file.length; length++) {
            byte[] part = Arrays.copyOf(file, length);
            assertFalse(decode(part), "length " + length);
            if (length % 10 == 0 || length > file.length - 3) {
                assertFalse(looksFinished(part, REGION), "length " + length);
            }
        }
        byte[] longer = Arrays.copyOf(file, file.length + 1);
        assertFalse(decode(longer));
        assertFalse(looksFinished(longer, REGION));
    }

    /** Also for channels that nobody asked for. */
    @Test
    void rejectsEveryChangedBit() {
        byte[] file = encode(REGION, random(17, 5));
        TileData some = new TileData(List.of(TestFractal.BYTE), 17, 5);
        for (int bit = 0; bit < file.length * 8; bit++) {
            file[bit / 8] ^= (byte) (1 << bit % 8);
            assertFalse(TileCodec.decode(file, HASH, REGION, CHANNELS, some), "bit " + bit);
            file[bit / 8] ^= (byte) (1 << bit % 8);
        }
        assertTrue(decode(file));
    }

    @Test
    void rejectsTheTileOfAnotherPlaceOrRender() throws IOException {
        byte[] file = encode(REGION, random(17, 5));
        TileData out = new TileData(CHANNELS, 17, 5);
        byte[] otherHash = HASH.clone();
        otherHash[31]++;
        assertFalse(TileCodec.decode(file, otherHash, REGION, CHANNELS, out));
        assertFalse(TileCodec.decode(file, HASH, new TileRegion(GRID, 0, 1024, 17, 5), CHANNELS, out));
        assertFalse(TileCodec.decode(file, HASH, new TileRegion(GRID, 512, 1024, 5, 17), CHANNELS,
                new TileData(CHANNELS, 5, 17)));
        assertFalse(looksFinished(file, new TileRegion(GRID, 512, 512, 17, 5)));
        assertFalse(TileCodec.decode(file, HASH, REGION, CHANNELS.reversed(), out));
        assertFalse(TileCodec.decode(file, HASH, REGION, CHANNELS.subList(0, 4), new TileData(CHANNELS.subList(0, 4), 17, 5)));
    }

    @Test
    void survivesHostileLengths() throws IOException {
        byte[] file = encode(REGION, random(17, 5));
        for (int length : new int[] {-1, Integer.MIN_VALUE, Integer.MAX_VALUE, 1 << 30, 0, 200}) {
            byte[] hostile = file.clone();
            ByteBuffer.wrap(hostile).order(ByteOrder.LITTLE_ENDIAN).putInt(FIRST_CHANNEL + 1, length);
            assertFalse(decode(hostile), "length " + length);
            assertFalse(looksFinished(hostile, REGION), "length " + length);
        }
    }

    /** The checksum is right, but the data gives too many or too few bytes. */
    @Test
    void rejectsDataOfTheWrongLength() throws IOException {
        assertTrue(decode(withFirstChannel(deflate(new byte[17 * 5]))));
        assertFalse(decode(withFirstChannel(deflate(new byte[17 * 5 + 1]))));
        assertFalse(decode(withFirstChannel(deflate(new byte[17 * 5 - 1]))));
        assertFalse(decode(withFirstChannel(deflate(new byte[100_000]))));
        assertFalse(decode(withFirstChannel(new byte[0])));
        assertFalse(decode(withFirstChannel(new byte[] {1, 2, 3})));
        byte[] exact = deflate(new byte[17 * 5]);
        assertFalse(decode(withFirstChannel(Arrays.copyOf(exact, exact.length + 3))));
        assertFalse(decode(withFirstChannel(Arrays.copyOf(exact, exact.length - 1))));
    }

    private static byte[] withFirstChannel(byte[] compressed) {
        byte[] file = encode(REGION, new TileData(CHANNELS, 17, 5));
        int oldLength = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN).getInt(FIRST_CHANNEL + 1);
        int rest = FIRST_CHANNEL + TileCodec.CHANNEL_HEADER_BYTES + oldLength;
        return ByteBuffer.allocate(file.length - oldLength + compressed.length).order(ByteOrder.LITTLE_ENDIAN)
                .put(file, 0, FIRST_CHANNEL + 1).putInt(compressed.length).putInt(crc(compressed)).put(compressed)
                .put(file, rest, file.length - rest).array();
    }

    private static byte[] deflate(byte[] bytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (DeflaterOutputStream deflater = new DeflaterOutputStream(out)) {
            deflater.write(bytes);
        }
        return out.toByteArray();
    }

    private static int crc(byte[] bytes) {
        CRC32 crc = new CRC32();
        crc.update(bytes);
        return (int) crc.getValue();
    }

    private static byte[] encode(TileRegion region, TileData data) {
        ByteBuffer file = TileCodec.encode(HASH, region, data);
        byte[] bytes = new byte[file.remaining()];
        file.get(bytes);
        return bytes;
    }

    private static boolean decode(byte[] file) {
        return TileCodec.decode(file, HASH, REGION, CHANNELS, new TileData(CHANNELS, 17, 5));
    }

    private boolean looksFinished(byte[] file, TileRegion region) throws IOException {
        Path path = Files.write(directory.resolve("tile"), file);
        try (SeekableByteChannel channel = Files.newByteChannel(path)) {
            return TileCodec.looksFinished(channel, HASH, region, CHANNELS);
        }
    }

    private static TileData random(int width, int height) {
        TileData data = new TileData(CHANNELS, width, height);
        Random random = new Random(1);
        random.nextBytes(data.bytes(TestFractal.BYTE));
        for (int i = 0; i < width * height; i++) {
            data.shorts(TestFractal.SHORT)[i] = (short) random.nextInt();
            data.ints(TestFractal.INT)[i] = random.nextInt();
            data.floats(TestFractal.FLOAT)[i] = Float.intBitsToFloat(random.nextInt());
            data.doubles(TestFractal.DOUBLE)[i] = random.nextGaussian();
        }
        return data;
    }

    private static TileData extremes(int width, int height) {
        float[] floats = {Float.NaN, -0f, Float.NEGATIVE_INFINITY, Float.MIN_VALUE, Float.MAX_VALUE};
        double[] doubles = {-0.0, Double.NaN, Double.MIN_VALUE, Double.POSITIVE_INFINITY, -Double.MAX_VALUE};
        int[] ints = {Integer.MIN_VALUE, -1, 0, 1, Integer.MAX_VALUE};
        TileData data = new TileData(CHANNELS, width, height);
        for (int i = 0; i < width * height; i++) {
            data.bytes(TestFractal.BYTE)[i] = (byte) (i % 2 == 0 ? -128 : 127);
            data.shorts(TestFractal.SHORT)[i] = (short) ints[i % 5];
            data.ints(TestFractal.INT)[i] = ints[i % 5];
            data.floats(TestFractal.FLOAT)[i] = floats[i % 5];
            data.doubles(TestFractal.DOUBLE)[i] = doubles[i % 5];
        }
        return data;
    }

    private static void assertSameValues(TileData expected, TileData actual) {
        assertArrayEquals(expected.bytes(TestFractal.BYTE), actual.bytes(TestFractal.BYTE));
        assertArrayEquals(expected.shorts(TestFractal.SHORT), actual.shorts(TestFractal.SHORT));
        assertArrayEquals(expected.ints(TestFractal.INT), actual.ints(TestFractal.INT));
        // These compare bits, so that -0 is not 0.
        assertTrue(Arrays.equals(expected.floats(TestFractal.FLOAT), actual.floats(TestFractal.FLOAT)));
        assertTrue(Arrays.equals(expected.doubles(TestFractal.DOUBLE), actual.doubles(TestFractal.DOUBLE)));
    }
}

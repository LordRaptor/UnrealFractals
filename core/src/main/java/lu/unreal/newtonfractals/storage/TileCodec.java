package lu.unreal.newtonfractals.storage;

import lu.unreal.newtonfractals.engine.Channel;
import lu.unreal.newtonfractals.engine.ChannelType;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileRegion;

import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SeekableByteChannel;
import java.util.Arrays;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * The format of a tile file. All numbers are little-endian:
 *
 * <pre>
 * 4 bytes   magic, "FXTL"
 * int       format version
 * 32 bytes  hash of the calculation settings
 * int x 4   position (x, y) and size (width, height) in samples
 * int       number of channels; then for each of them
 *   byte    type: 0 byte, 1 short, 2 int, 3 float, 4 double
 *   int     length of the compressed data
 *   int     CRC-32 of the compressed data
 *   data    compressed with Deflate, in the zlib format
 * </pre>
 *
 * <p>Values of more than one byte are transposed before compression: first the lowest byte of every value, then the
 * second one, and so on. Then each byte is replaced by its difference from the one before. Neighbouring values have
 * similar high bytes, so this makes files much smaller and also faster to write, see {@code docs/benchmarks/export.md}.
 */
final class TileCodec {

    /** Samples per side of a tile, except at the right and bottom edges. */
    static final int TILE_SIZE = 512;

    static final int VERSION = 1;
    private static final int MAGIC = 'F' | 'X' << 8 | 'T' << 16 | 'L' << 24;
    private static final int HASH_BYTES = 32;
    static final int HEADER_BYTES = 4 + 4 + HASH_BYTES + 4 * 4 + 4;
    static final int CHANNEL_HEADER_BYTES = 1 + 4 + 4;

    /** Higher levels save only a few percent and take much longer. */
    private static final int DEFLATE_LEVEL = 2;

    private TileCodec() {
    }

    /** The largest number of bytes that Deflate can turn this many bytes into. */
    static long maxCompressedBytes(long bytes) {
        return bytes + bytes / 1000 + 64;
    }

    static long maxFileBytes(TileRegion region, List<Channel> channels) {
        long bytes = HEADER_BYTES;
        for (Channel channel : channels) {
            bytes += CHANNEL_HEADER_BYTES
                    + maxCompressedBytes((long) region.width() * region.height() * channel.type().bytes());
        }
        return bytes;
    }

    private static ByteBuffer header(byte[] hash, TileRegion region, int channelCount) {
        return ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN).putInt(MAGIC).putInt(VERSION).put(hash)
                .putInt(region.x()).putInt(region.y()).putInt(region.width()).putInt(region.height())
                .putInt(channelCount).flip();
    }

    /** The complete file. The same values always give the same bytes. */
    static ByteBuffer encode(byte[] hash, TileRegion region, TileData data) {
        List<Channel> channels = data.channels();
        int size = HEADER_BYTES;
        ByteBuffer[] compressed = new ByteBuffer[channels.size()];
        for (int i = 0; i < compressed.length; i++) {
            compressed[i] = compress(toBytes(data, channels.get(i)));
            size = Math.addExact(size, CHANNEL_HEADER_BYTES + compressed[i].remaining());
        }
        ByteBuffer file = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
        file.put(header(hash, region, compressed.length));
        for (int i = 0; i < compressed.length; i++) {
            file.put(typeCode(channels.get(i).type())).putInt(compressed[i].remaining()).putInt(crc(compressed[i]))
                    .put(compressed[i]);
        }
        return file.flip();
    }

    /**
     * Checks everything except the data itself: whether this is a file for this tile, and whether it has the right length.
     * Much faster than {@link #decode}.
     */
    static boolean looksFinished(SeekableByteChannel file, byte[] hash, TileRegion region, List<Channel> channels)
            throws IOException {
        try {
            if (!read(file, HEADER_BYTES).equals(header(hash, region, channels.size()))) {
                return false;
            }
            for (Channel channel : channels) {
                int length = readLength(read(file, CHANNEL_HEADER_BYTES), region, channel);
                if (length < 0) {
                    return false;
                }
                file.position(file.position() + length);
            }
            return file.position() == file.size();
        } catch (EOFException e) {
            return false;
        }
    }

    private static ByteBuffer read(SeekableByteChannel file, int length) throws IOException {
        ByteBuffer buffer = ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN);
        while (buffer.hasRemaining()) {
            if (file.read(buffer) < 0) {
                throw new EOFException();
            }
        }
        return buffer.flip();
    }

    /** Reads the type and the length of a channel; -1 if they are impossible. */
    private static int readLength(ByteBuffer file, TileRegion region, Channel channel) {
        if (file.get() != typeCode(channel.type())) {
            return -1;
        }
        int length = file.getInt();
        long max = maxCompressedBytes((long) region.width() * region.height() * channel.type().bytes());
        return length <= max ? length : -1; // negative lengths are also impossible
    }

    /**
     * Reads a file, which may be damaged in any way. Never needs more memory than {@code out} and one channel.
     *
     * @param channels all channels of the fractal
     * @param out      receives the values of its own channels, which can be only some of all channels. The data of the others is
     *                 checked, but not decompressed
     * @return false if the file is not valid; the content of {@code out} is then undefined
     */
    static boolean decode(byte[] content, byte[] hash, TileRegion region, List<Channel> channels, TileData out) {
        ByteBuffer file = ByteBuffer.wrap(content).order(ByteOrder.LITTLE_ENDIAN);
        if (file.remaining() < HEADER_BYTES
                || !file.slice(0, HEADER_BYTES).equals(header(hash, region, channels.size()))) {
            return false;
        }
        file.position(HEADER_BYTES);
        ByteBuffer[] compressed = new ByteBuffer[channels.size()];
        for (int i = 0; i < compressed.length; i++) {
            if (file.remaining() < CHANNEL_HEADER_BYTES) {
                return false;
            }
            int length = readLength(file, region, channels.get(i));
            int crc = file.getInt();
            if (length < 0 || length > file.remaining()) {
                return false;
            }
            compressed[i] = file.slice(file.position(), length);
            if (crc(compressed[i]) != crc) {
                return false;
            }
            file.position(file.position() + length);
        }
        if (file.hasRemaining()) {
            return false;
        }
        for (Channel channel : out.channels()) {
            byte[] bytes = new byte[region.width() * region.height() * channel.type().bytes()];
            if (!decompress(compressed[channels.indexOf(channel)], bytes)) {
                return false;
            }
            fromBytes(bytes, out, channel);
        }
        return true;
    }

    private static ByteBuffer compress(byte[] bytes) {
        byte[] out = new byte[Math.toIntExact(maxCompressedBytes(bytes.length))];
        Deflater deflater = new Deflater(DEFLATE_LEVEL);
        try {
            deflater.setInput(bytes);
            deflater.finish();
            int length = deflater.deflate(out);
            if (!deflater.finished()) {
                throw new AssertionError("Compressed data is larger than possible");
            }
            return ByteBuffer.wrap(Arrays.copyOf(out, length));
        } finally {
            deflater.end();
        }
    }

    /** Succeeds only if the data gives exactly as many bytes as expected. */
    private static boolean decompress(ByteBuffer compressed, byte[] out) {
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(compressed.duplicate());
            int length = 0;
            while (length < out.length) {
                int count = inflater.inflate(out, length, out.length - length);
                if (count == 0) {
                    return false;
                }
                length += count;
            }
            // The end of the stream, with its checksum, may still have to be read.
            return inflater.inflate(new byte[1]) == 0 && inflater.finished() && inflater.getRemaining() == 0;
        } catch (DataFormatException e) {
            return false;
        } finally {
            inflater.end();
        }
    }

    private static int crc(ByteBuffer data) {
        CRC32 crc = new CRC32();
        crc.update(data.duplicate());
        return (int) crc.getValue();
    }

    private static byte typeCode(ChannelType type) {
        return switch (type) {
            case BYTE -> 0;
            case SHORT -> 1;
            case INT -> 2;
            case FLOAT -> 3;
            case DOUBLE -> 4;
        };
    }

    private static byte[] toBytes(TileData data, Channel channel) {
        int valueBytes = channel.type().bytes();
        if (channel.type() == ChannelType.BYTE) {
            return data.bytes(channel);
        }
        byte[] plain = new byte[data.width() * data.height() * valueBytes];
        ByteBuffer buffer = ByteBuffer.wrap(plain).order(ByteOrder.LITTLE_ENDIAN);
        switch (channel.type()) {
            case SHORT -> buffer.asShortBuffer().put(data.shorts(channel));
            case INT -> buffer.asIntBuffer().put(data.ints(channel));
            case FLOAT -> buffer.asFloatBuffer().put(data.floats(channel));
            case DOUBLE -> buffer.asDoubleBuffer().put(data.doubles(channel));
            case BYTE -> throw new AssertionError();
        }
        byte[] transposed = new byte[plain.length];
        int next = 0;
        byte before = 0;
        for (int place = 0; place < valueBytes; place++) {
            for (int i = place; i < plain.length; i += valueBytes) {
                byte value = plain[i];
                transposed[next++] = (byte) (value - before);
                before = value;
            }
        }
        return transposed;
    }

    /** The inverse of {@link #toBytes}. */
    private static void fromBytes(byte[] bytes, TileData data, Channel channel) {
        int valueBytes = channel.type().bytes();
        if (channel.type() == ChannelType.BYTE) {
            System.arraycopy(bytes, 0, data.bytes(channel), 0, bytes.length);
            return;
        }
        byte[] plain = new byte[bytes.length];
        int next = 0;
        byte value = 0;
        for (int place = 0; place < valueBytes; place++) {
            for (int i = place; i < plain.length; i += valueBytes) {
                value += bytes[next++];
                plain[i] = value;
            }
        }
        ByteBuffer buffer = ByteBuffer.wrap(plain).order(ByteOrder.LITTLE_ENDIAN);
        switch (channel.type()) {
            case SHORT -> buffer.asShortBuffer().get(data.shorts(channel));
            case INT -> buffer.asIntBuffer().get(data.ints(channel));
            case FLOAT -> buffer.asFloatBuffer().get(data.floats(channel));
            case DOUBLE -> buffer.asDoubleBuffer().get(data.doubles(channel));
            case BYTE -> throw new AssertionError();
        }
    }
}

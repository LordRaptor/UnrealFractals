package lu.unreal.newtonfractals.export;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.OptionalInt;
import java.util.zip.Adler32;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

/**
 * Writes a PNG with 8 bits each for red, green and blue, from top to bottom, without ever having the whole image in memory.
 *
 * <p>The rows are given as strips. {@link #compress} does the expensive part of a strip and does not depend on other strips,
 * so that several threads can do it at once; {@link #append} then writes them in order. The compressed strips simply follow
 * each other in one zlib stream, because each one ends at a full byte.
 */
final class PngWriter {

    private static final byte[] SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final byte TRUE_COLOR = 2;
    private static final byte PERCEPTUAL = 0;
    private static final byte PER_METER = 1;
    private static final double METERS_PER_INCH = 0.0254;
    /** Deflate with a window of 32 KB; the second byte has a rough hint of the level and a checksum. */
    private static final byte[] ZLIB_HEADER = {0x78, (byte) 0x9C};
    private static final int ADLER_BASE = 65521;
    private static final int BYTES_PER_PIXEL = 3;

    static final int DEFLATE_LEVEL = 6;

    /** Some rows, ready to be written. */
    record Strip(int rows, boolean last, byte[] data, int length, long uncompressedLength, int adler) {
    }

    private final OutputStream out;
    private final int height;
    private int rowsWritten;
    /** Checksum of all rows so far. */
    private int adler = 1;

    /** Writes everything that comes before the rows. The stream should be buffered. */
    PngWriter(OutputStream out, int width, int height, OptionalInt dpi) throws IOException {
        this.out = out;
        this.height = height;
        out.write(SIGNATURE);
        writeChunk("IHDR", ByteBuffer.allocate(13).putInt(width).putInt(height)
                .put((byte) 8).put(TRUE_COLOR).put((byte) 0).put((byte) 0).put((byte) 0).array());
        writeChunk("sRGB", new byte[] {PERCEPTUAL});
        if (dpi.isPresent()) {
            int perMeter = (int) Math.round(dpi.getAsInt() / METERS_PER_INCH);
            writeChunk("pHYs", ByteBuffer.allocate(9).putInt(perMeter).putInt(perMeter).put(PER_METER).array());
        }
        writeChunk("IDAT", ZLIB_HEADER);
    }

    /** An upper bound for the size of a file. */
    static long maxFileBytes(int width, int height) {
        long bytes = (1L + (long) BYTES_PER_PIXEL * width) * height;
        return bytes + bytes / 1000 + 100L * height + 1000;
    }

    /** Bytes per row before compression. */
    static int rowBytes(int width) {
        return 1 + BYTES_PER_PIXEL * width;
    }

    /**
     * Filters and compresses some rows. Can be called by several threads at once.
     *
     * @param pixels colors as 0xRRGGBB, row by row without gaps; the highest byte is ignored
     * @param offset the first pixel of the strip. Unless it is the top of the image, {@code pixels} must also contain the row
     *               before it
     * @param top    whether the strip is at the top of the image
     * @param last   whether the strip is at the bottom of the image
     */
    static Strip compress(int[] pixels, int offset, int width, int rows, boolean top, boolean last) {
        int rowBytes = rowBytes(width);
        byte[] filtered = new byte[Math.multiplyExact(rows, rowBytes)];
        RowFilter filter = new RowFilter(width * BYTES_PER_PIXEL);
        if (!top) {
            filter.setPrevious(pixels, offset - width);
        }
        for (int row = 0; row < rows; row++) {
            filter.apply(pixels, offset + row * width, filtered, row * rowBytes);
        }
        Adler32 checksum = new Adler32();
        checksum.update(filtered);
        Deflater deflater = new Deflater(DEFLATE_LEVEL, true);
        try {
            // More than Deflate can ever need, including the marker at the end of a strip.
            byte[] compressed = new byte[Math.addExact(filtered.length, filtered.length / 1000 + 100)];
            deflater.setInput(filtered);
            if (last) {
                deflater.finish();
            }
            int length = deflater.deflate(compressed, 0, compressed.length,
                    last ? Deflater.NO_FLUSH : Deflater.SYNC_FLUSH);
            if (length == compressed.length) {
                throw new AssertionError("Compressed data is larger than possible");
            }
            return new Strip(rows, last, compressed, length, filtered.length, (int) checksum.getValue());
        } finally {
            deflater.end();
        }
    }

    /** Writes the next strip. */
    void append(Strip strip) throws IOException {
        rowsWritten += strip.rows;
        if (rowsWritten > height || strip.last != (rowsWritten == height)) {
            throw new IllegalStateException("Wrong strip after " + rowsWritten + " of " + height + " rows");
        }
        writeChunk("IDAT", strip.data, strip.length);
        adler = combineAdler(adler, strip.adler, strip.uncompressedLength);
    }

    /** Writes the end of the file, but does not close the stream. */
    void finish() throws IOException {
        if (rowsWritten != height) {
            throw new IllegalStateException("Only " + rowsWritten + " of " + height + " rows were written");
        }
        writeChunk("IDAT", ByteBuffer.allocate(4).putInt(adler).array());
        writeChunk("IEND", new byte[0]);
    }

    private void writeChunk(String type, byte[] data) throws IOException {
        writeChunk(type, data, data.length);
    }

    private void writeChunk(String type, byte[] data, int length) throws IOException {
        byte[] typeBytes = type.getBytes(StandardCharsets.US_ASCII);
        CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(data, 0, length);
        writeInt(length);
        out.write(typeBytes);
        out.write(data, 0, length);
        writeInt((int) crc.getValue());
    }

    private void writeInt(int value) throws IOException {
        out.write(ByteBuffer.allocate(4).putInt(value).array());
    }

    /**
     * The Adler-32 checksum of two pieces of data after each other. It consists of a = 1 + the sum of all bytes in the lower
     * half, and b = the sum of a after each byte in the upper half, both modulo {@link #ADLER_BASE}.
     */
    static int combineAdler(int first, int second, long secondLength) {
        long a1 = first & 0xFFFF;
        long a2 = second & 0xFFFF;
        long b1 = first >>> 16;
        long b2 = second >>> 16;
        long a = (a1 + a2 - 1 + ADLER_BASE) % ADLER_BASE;
        // Without the first piece, a would have started at 1 instead of a1 for each byte of the second one.
        long b = (b1 + b2 + (a1 - 1 + ADLER_BASE) % ADLER_BASE * (secondLength % ADLER_BASE)) % ADLER_BASE;
        return (int) (b << 16 | a);
    }
}

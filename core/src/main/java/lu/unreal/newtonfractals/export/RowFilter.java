package lu.unreal.newtonfractals.export;

/**
 * Replaces the bytes of a row by differences to its neighbours, which compress better. For each row, it takes the filter of the
 * PNG format that gives the smallest differences, as the PNG specification recommends.
 */
final class RowFilter {

    private static final int BYTES_PER_PIXEL = 3;
    private static final int NONE = 0;
    private static final int SUB = 1;
    private static final int UP = 2;
    private static final int AVERAGE = 3;
    private static final int PAETH = 4;

    /** The rows with a pixel of zeros in front, which stands for what is left of the image. */
    private byte[] previous;
    private byte[] current;
    private final byte[][] candidates;

    RowFilter(int rowBytes) {
        previous = new byte[BYTES_PER_PIXEL + rowBytes];
        current = new byte[BYTES_PER_PIXEL + rowBytes];
        candidates = new byte[PAETH + 1][rowBytes];
    }

    /** Sets the row above the next one. Before the first row of an image, it counts as zeros. */
    void setPrevious(int[] pixels, int offset) {
        unpack(pixels, offset, previous);
    }

    /** Writes the type of the filter and the filtered row. */
    void apply(int[] pixels, int offset, byte[] out, int outOffset) {
        unpack(pixels, offset, current);
        int best = NONE;
        long bestSum = Long.MAX_VALUE;
        for (int type = NONE; type <= PAETH; type++) {
            long sum = filter(type, current, previous, candidates[type]);
            if (sum < bestSum) {
                bestSum = sum;
                best = type;
            }
        }
        out[outOffset] = (byte) best;
        System.arraycopy(candidates[best], 0, out, outOffset + 1, candidates[best].length);
        byte[] swap = previous;
        previous = current;
        current = swap;
    }

    private static void unpack(int[] pixels, int offset, byte[] row) {
        for (int i = BYTES_PER_PIXEL; i < row.length; i += BYTES_PER_PIXEL) {
            int color = pixels[offset++];
            row[i] = (byte) (color >> 16);
            row[i + 1] = (byte) (color >> 8);
            row[i + 2] = (byte) color;
        }
    }

    /** Returns the sum of the differences, regardless of their sign. */
    private static long filter(int type, byte[] row, byte[] above, byte[] out) {
        switch (type) {
            case NONE -> System.arraycopy(row, BYTES_PER_PIXEL, out, 0, out.length);
            case SUB -> {
                for (int i = 0; i < out.length; i++) {
                    out[i] = (byte) (row[i + BYTES_PER_PIXEL] - row[i]);
                }
            }
            case UP -> {
                for (int i = 0; i < out.length; i++) {
                    out[i] = (byte) (row[i + BYTES_PER_PIXEL] - above[i + BYTES_PER_PIXEL]);
                }
            }
            case AVERAGE -> {
                for (int i = 0; i < out.length; i++) {
                    int average = (row[i] & 0xFF) + (above[i + BYTES_PER_PIXEL] & 0xFF) >> 1;
                    out[i] = (byte) (row[i + BYTES_PER_PIXEL] - average);
                }
            }
            case PAETH -> {
                for (int i = 0; i < out.length; i++) {
                    int left = row[i] & 0xFF;
                    int up = above[i + BYTES_PER_PIXEL] & 0xFF;
                    int upLeft = above[i] & 0xFF;
                    int toLeft = Math.abs(up - upLeft);
                    int toUp = Math.abs(left - upLeft);
                    int toUpLeft = Math.abs(left + up - 2 * upLeft);
                    int nearest = toLeft <= toUp && toLeft <= toUpLeft ? left : toUp <= toUpLeft ? up : upLeft;
                    out[i] = (byte) (row[i + BYTES_PER_PIXEL] - nearest);
                }
            }
            default -> throw new IllegalArgumentException("Unknown filter " + type);
        }
        long sum = 0;
        for (byte value : out) {
            sum += Math.abs(value);
        }
        return sum;
    }
}

package lu.unreal.newtonfractals.engine;

import java.util.List;

/** The channel values of one tile. The sample at (column, row) of the tile is at index {@code row * width + column}. */
public final class TileData {

    private final List<Channel> channels;
    private final int width;
    private final int height;
    private final Object[] arrays;

    public TileData(List<Channel> channels, int width, int height) {
        if (width < 1 || height < 1) {
            throw new IllegalArgumentException("Size must be at least 1x1: " + width + "x" + height);
        }
        this.channels = List.copyOf(channels);
        this.width = width;
        this.height = height;
        int size = Math.multiplyExact(width, height);
        arrays = this.channels.stream().map(c -> allocate(c.type(), size)).toArray();
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public List<Channel> channels() {
        return channels;
    }

    public byte[] bytes(Channel channel) {
        return (byte[]) array(channel, ChannelType.BYTE);
    }

    public short[] shorts(Channel channel) {
        return (short[]) array(channel, ChannelType.SHORT);
    }

    public int[] ints(Channel channel) {
        return (int[]) array(channel, ChannelType.INT);
    }

    public float[] floats(Channel channel) {
        return (float[]) array(channel, ChannelType.FLOAT);
    }

    public double[] doubles(Channel channel) {
        return (double[]) array(channel, ChannelType.DOUBLE);
    }

    private Object array(Channel channel, ChannelType type) {
        int index = channels.indexOf(channel);
        if (index < 0 || channel.type() != type) {
            throw new IllegalArgumentException("No " + type + " channel " + channel + " in " + channels);
        }
        return arrays[index];
    }

    private static Object allocate(ChannelType type, int size) {
        return switch (type) {
            case BYTE -> new byte[size];
            case SHORT -> new short[size];
            case INT -> new int[size];
            case FLOAT -> new float[size];
            case DOUBLE -> new double[size];
        };
    }
}

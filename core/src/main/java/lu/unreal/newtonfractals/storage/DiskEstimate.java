package lu.unreal.newtonfractals.storage;

import lu.unreal.newtonfractals.engine.Channel;
import lu.unreal.newtonfractals.engine.ChannelType;
import lu.unreal.newtonfractals.engine.SampleGrid;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * How much space the tiles of a render need. Images come on top.
 *
 * @param maxTileBytes more is impossible. Newton fractals usually need about a quarter of it
 * @param freeBytes    what this user can still write to the disk
 */
public record DiskEstimate(long maxTileBytes, long freeBytes) {

    /** Space that a file can waste on usual file systems. */
    private static final int CLUSTER_BYTES = 4096;

    /** @param directory of the render; does not have to exist */
    public static DiskEstimate of(RenderSettings settings, Path directory) throws IOException {
        List<Channel> channels = settings.definition().createKernel(settings.quality().iterationLimit()).channels();
        Path existing = directory.toAbsolutePath().normalize();
        while (!Files.exists(existing)) {
            existing = existing.getParent();
            if (existing == null) {
                throw new IOException("There is no disk for " + directory);
            }
        }
        return new DiskEstimate(maxTileBytes(settings.grid(), channels), Files.getFileStore(existing).getUsableSpace());
    }

    static long maxTileBytes(SampleGrid grid, List<Channel> channels) {
        long samples = (long) grid.width() * grid.height();
        long tiles = (long) Math.ceilDiv(grid.width(), TileCodec.TILE_SIZE) * Math.ceilDiv(grid.height(), TileCodec.TILE_SIZE);
        long bytesPerSample = channels.stream().map(Channel::type).mapToLong(ChannelType::bytes).sum();
        long extraPerTile = CLUSTER_BYTES + TileCodec.HEADER_BYTES
                + channels.size() * (TileCodec.CHANNEL_HEADER_BYTES + TileCodec.maxCompressedBytes(0));
        return samples * bytesPerSample + samples * bytesPerSample / 1000 + tiles * extraPerTile;
    }

    /** Whether the render fits in any case. If not, it may still fit after compression. */
    public boolean surelyFits() {
        return maxTileBytes <= freeBytes;
    }
}

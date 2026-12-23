package lu.unreal.newtonfractals.storage;

import lu.unreal.newtonfractals.engine.Channel;
import lu.unreal.newtonfractals.engine.Tile;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileRegion;
import lu.unreal.newtonfractals.files.AtomicFiles;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.regex.Pattern;

/** The tile files of one render. */
final class TileStore {

    private static final Pattern FILE_NAME = Pattern.compile("[0-9]+-[0-9]+\\.tile");

    private final Path directory;
    private final byte[] hash;
    private final List<Channel> channels;

    TileStore(Path directory, byte[] hash, List<Channel> channels) {
        this.directory = directory;
        this.hash = hash;
        this.channels = channels;
    }

    List<Channel> channels() {
        return channels;
    }

    /** Named after the column and row of the tile. */
    Path file(TileRegion region) {
        return directory.resolve(region.x() / TileCodec.TILE_SIZE + "-" + region.y() / TileCodec.TILE_SIZE + ".tile");
    }

    void createDirectory() throws IOException {
        Files.createDirectories(directory);
    }

    /** Only while no other job uses the directory. */
    void deleteLeftovers() throws IOException {
        AtomicFiles.deleteLeftovers(directory, FILE_NAME, Duration.ZERO);
    }

    /**
     * Replaces the file of the tile. A power failure can damage it even afterwards; the checksums show that, and waiting for
     * the disk after every tile would be slow.
     */
    void write(Tile tile) throws IOException {
        ByteBuffer content = TileCodec.encode(hash, tile.region(), tile.data());
        AtomicFiles.write(file(tile.region()), false,
                out -> out.write(content.array(), content.arrayOffset(), content.limit()));
    }

    /** A quick check that does not notice damaged data. */
    boolean looksFinished(TileRegion region) {
        try (SeekableByteChannel file = Files.newByteChannel(file(region))) {
            return TileCodec.looksFinished(file, hash, region, channels);
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Reads and checks a tile completely.
     *
     * @param out receives the values of its channels, which can be only some of those in the file
     * @return false if there is no valid tile; the content of {@code out} is then undefined
     */
    boolean read(TileRegion region, TileData out) throws IOException {
        long max = TileCodec.maxFileBytes(region, channels);
        byte[] content;
        try (InputStream in = Files.newInputStream(file(region))) {
            content = in.readNBytes(Math.toIntExact(max) + 1);
        } catch (NoSuchFileException e) {
            return false;
        }
        return content.length <= max && TileCodec.decode(content, hash, region, channels, out);
    }
}

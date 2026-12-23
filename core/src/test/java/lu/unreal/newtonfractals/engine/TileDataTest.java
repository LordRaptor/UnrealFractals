package lu.unreal.newtonfractals.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TileDataTest {

    private static final Channel BYTES = new Channel("b", ChannelType.BYTE);
    private static final Channel SHORTS = new Channel("s", ChannelType.SHORT);
    private static final Channel INTS = new Channel("i", ChannelType.INT);
    private static final Channel FLOATS = new Channel("f", ChannelType.FLOAT);
    private static final Channel DOUBLES = new Channel("d", ChannelType.DOUBLE);

    private final TileData data = new TileData(List.of(BYTES, SHORTS, INTS, FLOATS, DOUBLES), 3, 2);

    @Test
    void holdsOneValuePerSample() {
        assertEquals(6, data.bytes(BYTES).length);
        assertEquals(6, data.shorts(SHORTS).length);
        assertEquals(6, data.ints(INTS).length);
        assertEquals(6, data.floats(FLOATS).length);
        assertEquals(6, data.doubles(DOUBLES).length);
    }

    @Test
    void returnsTheSameArrayEveryTime() {
        assertSame(data.floats(FLOATS), data.floats(FLOATS));
    }

    @Test
    void rejectsWrongTypeAndUnknownChannel() {
        assertThrows(IllegalArgumentException.class, () -> data.floats(BYTES));
        assertThrows(IllegalArgumentException.class, () -> data.bytes(new Channel("other", ChannelType.BYTE)));
    }

    @Test
    void knowsBytesPerValue() {
        assertEquals(List.of(1, 2, 4, 4, 8), data.channels().stream().map(c -> c.type().bytes()).toList());
    }
}

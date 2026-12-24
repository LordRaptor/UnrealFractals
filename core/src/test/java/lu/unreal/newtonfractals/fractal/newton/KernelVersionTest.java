package lu.unreal.newtonfractals.fractal.newton;

import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.engine.Channel;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileRegion;
import lu.unreal.newtonfractals.engine.Viewport;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.ByteBuffer;
import java.util.List;
import java.util.zip.CRC32;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Notices when the kernel calculates other values than before.
 *
 * <p>These tiles need only basic arithmetic and square roots, whose results Java specifies exactly, so the checksums are the
 * same on every computer. {@code Math.hypot}, which the kernel uses for extreme values, may differ in the last bit; that
 * path is not covered here.
 */
class KernelVersionTest {

    private static final int SIZE = 96;

    @ParameterizedTest
    @CsvSource({"1, 0, 4059553596", "0.7, 0, 674523129", "0.9, 0.4, 735456698", "2.1, 0, 2948108592"})
    void calculatesTheSameAsEver(double aRe, double aIm, long expected) {
        List<Root> roots = List.of(new Root(1, 0), new Root(-0.5, 0.75), new Root(-0.5, -0.75), new Root(0.3, 1.9));
        NewtonKernel kernel = new NewtonKernel(new NewtonParameters(roots, aRe, aIm, 60, 1e-6));
        TileData data = new TileData(kernel.channels(), SIZE, SIZE);
        kernel.compute(new TileRegion(new Viewport(0.013, -0.027, 4.1).grid(SIZE, SIZE), 0, 0, SIZE, SIZE), data,
                Cancellation.NEVER);
        assertEquals(expected, checksum(data), "The kernel calculates other values than before. If that is intended, raise "
                + "NewtonFractal.kernelVersion(), so that stored renders are not continued with values that do not fit, and "
                + "then put the new checksum here");
        assertEquals(1, NewtonFractal.INSTANCE.kernelVersion(), "The checksums belong to this version");
    }

    private static long checksum(TileData data) {
        ByteBuffer bytes = ByteBuffer.allocate(SIZE * SIZE * 15);
        for (Channel channel : List.of(NewtonKernel.ROOT, NewtonKernel.ITERATIONS, NewtonKernel.Z_RE, NewtonKernel.Z_IM,
                NewtonKernel.MAX_ABS)) {
            for (int i = 0; i < SIZE * SIZE; i++) {
                switch (channel.type()) {
                    case BYTE -> bytes.put(data.bytes(channel)[i]);
                    case SHORT -> bytes.putShort(data.shorts(channel)[i]);
                    case FLOAT -> bytes.putFloat(data.floats(channel)[i]);
                    default -> throw new AssertionError(channel);
                }
            }
        }
        CRC32 checksum = new CRC32();
        checksum.update(bytes.flip());
        return checksum.getValue();
    }
}

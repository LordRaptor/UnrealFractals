package lu.unreal.newtonfractals.fractal.newton;

import lu.unreal.newtonfractals.coloring.ColorModel;
import lu.unreal.newtonfractals.coloring.SettingValues;
import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.engine.Channel;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileRegion;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.FractalDefinition;

import java.util.List;

/** Values to be colored in tests. */
final class Samples {

    /** The roots of z^3 - 1. */
    static final List<Root> THREE_ROOTS =
            List.of(new Root(1, 0), new Root(-0.5, Math.sqrt(0.75)), new Root(-0.5, -Math.sqrt(0.75)));

    /** Simple roots and A = 1, which is what most tests need. */
    static final FractalDefinition<NewtonFormula> PLAIN = definition(THREE_ROOTS, 1, 0);

    private Samples() {
    }

    static FractalDefinition<NewtonFormula> definition(List<Root> roots, double aRe, double aIm) {
        return new FractalDefinition<>(NewtonFractal.INSTANCE,
                new NewtonFormula(roots, aRe, aIm, NewtonParameters.DEFAULT_EPSILON));
    }

    /** One sample. The tile has only the channels that the model says it reads. */
    static int color(ColorModel model, SettingValues values, int root, int iterations, double zRe, double zIm, double maxAbs) {
        TileData data = new TileData(model.channels(), 1, 1);
        for (Channel channel : model.channels()) {
            switch (channel.name()) {
                case "root" -> data.bytes(channel)[0] = (byte) root;
                case "iterations" -> data.shorts(channel)[0] = (short) iterations;
                case "zRe" -> data.floats(channel)[0] = (float) zRe;
                case "zIm" -> data.floats(channel)[0] = (float) zIm;
                case "maxAbs" -> data.floats(channel)[0] = (float) maxAbs;
                default -> throw new AssertionError(channel);
            }
        }
        int[] argb = new int[1];
        model.createColoring(values, PLAIN).color(data, argb);
        return argb[0];
    }

    static TileData calculate(NewtonParameters parameters, int size) {
        NewtonKernel kernel = new NewtonKernel(parameters);
        TileData data = new TileData(kernel.channels(), size, size);
        kernel.compute(new TileRegion(Viewport.DEFAULT.grid(size, size), 0, 0, size, size), data, Cancellation.NEVER);
        return data;
    }

    static int brightness(int argb) {
        return Math.max(argb >> 16 & 0xFF, Math.max(argb >> 8 & 0xFF, argb & 0xFF));
    }
}

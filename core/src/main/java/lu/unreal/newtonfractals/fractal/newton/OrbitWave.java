package lu.unreal.newtonfractals.fractal.newton;

import java.util.function.DoubleUnaryOperator;

/**
 * The brightness of the classic models: {@code (1 - cos(speed * maxAbs)) / 2}, which draws rings where orbits went far away.
 * A table replaces the cosine; its steps are smaller than those between two colors.
 */
final class OrbitWave {

    private static final int STEPS = 4096;

    private OrbitWave() {
    }

    /** What {@link #index} is based on: periods per unit of distance. */
    static double frequency(double speed) {
        return speed / (2 * Math.PI);
    }

    /** One value for every index. The operator receives the brightness from 0 to 1. */
    static float[] table(DoubleUnaryOperator value) {
        float[] table = new float[STEPS + 1];
        for (int i = 0; i <= STEPS; i++) {
            table[i] = (float) value.applyAsDouble((1 - Math.cos(2 * Math.PI * i / STEPS)) / 2);
        }
        return table;
    }

    /** Works for every distance, although beyond about 1e15 a {@code double} cannot tell the parts of a wave apart. */
    static int index(float maxAbs, double frequency) {
        double phase = maxAbs * frequency;
        return (int) ((phase - Math.floor(phase)) * STEPS + 0.5);
    }
}

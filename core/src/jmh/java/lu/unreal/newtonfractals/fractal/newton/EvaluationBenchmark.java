package lu.unreal.newtonfractals.fractal.newton;

import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.engine.SampleGrid;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileKernel;
import lu.unreal.newtonfractals.engine.TileRegion;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Compares ways to evaluate p / p', on one thread, for a 128x128 tile covering the default view. */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
public class EvaluationBenchmark {

    private static final int SIZE = 128;

    /** Everything one kernel needs, so that each benchmark runs in its own JVM with a single kernel type. */
    private static final class Work {

        final TileKernel kernel;
        final TileData data;
        final TileRegion region = new TileRegion(new SampleGrid(0, 0, 4.0 / SIZE, SIZE, SIZE), 0, 0, SIZE, SIZE);

        Work(TileKernel kernel) {
            this.kernel = kernel;
            data = new TileData(kernel.channels(), SIZE, SIZE);
        }

        TileData run() {
            kernel.compute(region, data, Cancellation.NEVER);
            return data;
        }
    }

    @State(Scope.Thread)
    public static class ByMethod {

        @Param({"sum", "product", "horner"})
        String method;
        @Param({"3", "5", "8", "16", "32"})
        int degree;
        Work work;

        @Setup
        public void setUp() {
            NewtonParameters parameters = parameters(degree, 1, 0);
            work = new Work(switch (method) {
                case "sum" -> new NewtonKernel(parameters);
                case "product" -> new ProductFormKernel(parameters);
                case "horner" -> new HornerKernel(parameters);
                default -> throw new IllegalArgumentException(method);
            });
        }
    }

    @State(Scope.Thread)
    public static class Others {

        final Work cubic = new Work(new UnrolledCubicKernel(parameters(3, 1, 0)));
        // Loops chosen by hand with A = 1, so that all three do exactly the same steps.
        final Work realA = new Work(new NewtonKernel(parameters(8, 1, 0), NewtonKernel.Loop.REAL_A));
        final Work complexA = new Work(new NewtonKernel(parameters(8, 1, 0), NewtonKernel.Loop.COMPLEX_A));
    }

    @Benchmark
    public TileData unitA(ByMethod state) {
        return state.work.run();
    }

    @Benchmark
    public TileData unrolledCubic(Others state) {
        return state.cubic.run();
    }

    @Benchmark
    public TileData realADegree8(Others state) {
        return state.realA.run();
    }

    @Benchmark
    public TileData complexADegree8(Others state) {
        return state.complexA.run();
    }

    static NewtonParameters parameters(int degree, double aRe, double aIm) {
        List<Root> roots = new ArrayList<>();
        for (int k = 0; k < degree; k++) {
            double angle = 2 * Math.PI * k / degree;
            roots.add(new Root(Math.cos(angle), Math.sin(angle)));
        }
        return new NewtonParameters(roots, aRe, aIm, 100, NewtonParameters.DEFAULT_EPSILON);
    }
}

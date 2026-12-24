package lu.unreal.fractals.fractal.mandelbrot;

import lu.unreal.fractals.engine.TileKernel;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;

import java.util.concurrent.TimeUnit;

/** As {@link MandelbrotBenchmark}, for the start view of several Julia sets. */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
public class JuliaBenchmark {

    /** Sets that need different things. */
    public enum Shape {
        /** Nothing is inside, but much is close to the set. */
        SPIRALS(-0.8, 0.156),
        /** Large areas inside, with a cycle of 3. */
        RABBIT(-0.1226, 0.7449),
        /** Large areas inside, where the orbits settle so slowly that no cycle is found in time. */
        SAN_MARCO(-0.75, 0);

        final JuliaFractal.Parameter c;

        Shape(double re, double im) {
            c = new JuliaFractal.Parameter(re, im);
        }
    }

    @Param
    Shape shape;

    @Param({"1000", "5000"})
    int limit;

    private Workers workers;

    @Setup
    public void setUp() {
        workers = new Workers();
    }

    @TearDown
    public void tearDown() {
        workers.close();
    }

    @Benchmark
    public int withShortcut() throws Exception {
        return calculate(new JuliaKernel(shape.c.re(), shape.c.im(), limit));
    }

    @Benchmark
    public int withoutShortcut() throws Exception {
        return calculate(new PlainKernel(shape.c, limit));
    }

    private int calculate(TileKernel kernel) throws Exception {
        return workers.calculate(kernel, JuliaFractal.INSTANCE.startViewport());
    }
}

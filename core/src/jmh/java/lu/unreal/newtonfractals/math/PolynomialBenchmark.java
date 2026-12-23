package lu.unreal.newtonfractals.math;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

import java.util.concurrent.TimeUnit;

/** Baseline for the prototype polynomial evaluation that the Newton kernel will replace. */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class PolynomialBenchmark {

    @Param({"3", "8"})
    int degree;

    Complex point = new Complex(0.7, 0.4);
    Complex out = new Complex(0, 0);
    ComplexPolynomial polynomial;

    @Setup
    public void setUp() {
        Complex[] roots = new Complex[degree];
        for (int k = 0; k < degree; k++) {
            double angle = 2 * Math.PI * k / degree;
            roots[k] = new Complex(Math.cos(angle), Math.sin(angle));
        }
        polynomial = ComplexPolynomial.createFromRoots(roots);
    }

    @Benchmark
    public Complex evaluate() {
        polynomial.evaluate(point, out);
        return out;
    }
}

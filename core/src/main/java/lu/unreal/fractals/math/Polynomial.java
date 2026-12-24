package lu.unreal.fractals.math;

public interface Polynomial {

    Polynomial derivative();

    void evaluate(Complex x, Complex out);
}

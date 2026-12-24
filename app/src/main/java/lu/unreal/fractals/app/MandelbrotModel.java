package lu.unreal.fractals.app;

import lu.unreal.fractals.app.ExplorerModel.Limit;
import lu.unreal.fractals.fractal.mandelbrot.JuliaFractal.Parameter;

/** The rules for changing c. Has no state of its own, as {@link NewtonModel}. */
record MandelbrotModel(ExplorerModel explorer) implements MarkedPoint {

    MandelbrotContent content() {
        return (MandelbrotContent) explorer.stateOf(module()).design().content();
    }

    @Override
    public MandelbrotModule module() {
        return MandelbrotModule.INSTANCE;
    }

    @Override
    public boolean isMapShown() {
        return content().isMap();
    }

    @Override
    public double re() {
        return content().c().re();
    }

    @Override
    public double im() {
        return content().c().im();
    }

    @Override
    public boolean moveTo(double re, double im) {
        if (!Parameter.isAllowed(re, im)) {
            return explorer.refuse(Limit.RANGE);
        }
        explorer.changeContent(content().withC(new Parameter(re, im)));
        return true;
    }

    @Override
    public boolean open(double re, double im) {
        if (!Parameter.isAllowed(re, im)) {
            return explorer.refuse(Limit.RANGE);
        }
        explorer.showOtherSide(content().withC(new Parameter(re, im)));
        return true;
    }
}

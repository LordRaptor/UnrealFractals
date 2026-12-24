package lu.unreal.fractals.app;

/** The rules for changing a Newton fractal. */
final class NewtonModel extends RootsModel {

    NewtonModel(ExplorerModel explorer) {
        super(explorer);
    }

    @Override
    NewtonModule module() {
        return NewtonModule.INSTANCE;
    }

    @Override
    NewtonContent content() {
        return (NewtonContent) super.content();
    }
}

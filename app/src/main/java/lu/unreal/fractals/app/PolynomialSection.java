package lu.unreal.fractals.app;

import javafx.application.Platform;
import javafx.scene.control.TextArea;
import lu.unreal.fractals.math.Complex;
import lu.unreal.fractals.math.ComplexPolynomial;

/** The expanded polynomial, as text that can be selected and copied. Long ones can be scrolled. */
final class PolynomialSection {

    private final RootsModel rootsModel;
    private final TextArea text = new TextArea();
    private RootList shown;

    PolynomialSection(RootsModel rootsModel) {
        this.rootsModel = rootsModel;
        text.setId("polynomial");
        text.setEditable(false);
        text.setWrapText(true);
        text.setPrefRowCount(3);
        // While dragging, the roots can change many times before the screen is updated. This runs once per update.
        Runnable update = this::update;
        text.sceneProperty().subscribe((before, after) -> {
            if (before != null) {
                before.removePreLayoutPulseListener(update);
            }
            if (after != null) {
                after.addPreLayoutPulseListener(update);
            }
        });
        rootsModel.explorer().stateProperty().subscribe(state -> Platform.requestNextPulse());
    }

    TextArea node() {
        return text;
    }

    private void update() {
        RootList roots = rootsModel.roots();
        if (roots.equals(shown)) {
            return;
        }
        shown = roots;
        String polynomial = describe(roots);
        if (!polynomial.equals(text.getText())) { // keeps a selection if nothing changed
            text.setText(polynomial);
        }
    }

    static String describe(RootList roots) {
        if (roots.isEmpty()) {
            return "There are no roots.";
        }
        ComplexPolynomial polynomial = ComplexPolynomial.createFromRoots(roots.positions().stream()
                .map(root -> new Complex(root.re(), root.im())).toArray(Complex[]::new));
        return polynomial.isFinite() ? polynomial.toString() : "The coefficients are too large to be shown.";
    }
}

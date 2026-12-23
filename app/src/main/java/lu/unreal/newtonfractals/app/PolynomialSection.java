package lu.unreal.newtonfractals.app;

import javafx.application.Platform;
import javafx.scene.control.TextArea;
import javafx.scene.layout.VBox;
import lu.unreal.newtonfractals.math.Complex;
import lu.unreal.newtonfractals.math.ComplexPolynomial;

/** The expanded polynomial, as text that can be selected and copied. Long ones can be scrolled. */
final class PolynomialSection {

    private final ExplorerModel model;
    private final TextArea text = new TextArea();
    private final VBox node = Settings.section("Polynomial", text);
    private RootList shown;

    PolynomialSection(ExplorerModel model) {
        this.model = model;
        text.setId("polynomial");
        text.setEditable(false);
        text.setWrapText(true);
        text.setPrefRowCount(3);
        // While dragging, the roots can change many times before the screen is updated. This runs once per update.
        Runnable update = this::update;
        node.sceneProperty().subscribe((before, after) -> {
            if (before != null) {
                before.removePreLayoutPulseListener(update);
            }
            if (after != null) {
                after.addPreLayoutPulseListener(update);
            }
        });
        model.stateProperty().subscribe(state -> Platform.requestNextPulse());
    }

    VBox node() {
        return node;
    }

    private void update() {
        RootList roots = model.roots();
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

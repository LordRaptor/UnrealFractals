package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.newton.Root;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RootListTest {

    private static final Root HERE = new Root(1, 1);

    private final RootList three = RootList.of(List.of(new Root(1, 0), new Root(2, 0), new Root(3, 0)));

    @Test
    void addingAndRemovingKeepsTheColorsOfTheOthers() {
        List<Integer> colors = three.colors();
        RootList changed = three.remove(2).add(HERE);
        assertEquals(colors.get(0), changed.colors().get(0));
        assertEquals(colors.get(2), changed.colors().get(1));
        assertEquals(3, changed.find(3).orElseThrow().position().re());
        assertEquals(colors.get(1), changed.colors().get(2), "the first free color");
        assertEquals(List.of(1, 3, 4), changed.entries().stream().map(RootEntry::id).toList());
    }

    @Test
    void sixtyFourRootsAllHaveDifferentColorsAndIds() {
        RootList list = RootList.of(List.of());
        while (!list.isFull()) {
            list = list.add(HERE);
        }
        assertEquals(64, list.entries().size());
        assertEquals(64, new HashSet<>(list.colors()).size());
        assertEquals(64, list.entries().stream().map(RootEntry::id).distinct().count());
        assertEquals(64, list.highestMultiplicity());
    }

    @Test
    void countsRootsAtTheSamePlace() {
        RootList list = three.add(new Root(1, -0.0)).add(new Root(0, 1));
        assertEquals(2, list.multiplicity(new Root(1, 0)));
        assertEquals(1, list.multiplicity(new Root(0, 1)));
        assertEquals(2, list.highestMultiplicity());
        assertEquals(0, RootList.of(List.of()).highestMultiplicity());
    }

    // The canvas is 800 x 400 with 100 units per 1, so that (0, 0) is at (400, 200).
    private final CanvasGeometry geometry =
            new CanvasGeometry(Viewport.DEFAULT, AspectRatio.MATCH_WINDOW, 800, 400, 1.5);

    private int hit(RootList roots, int selected, double x, double y) {
        return RootHitTest.find(roots.entries(), selected, geometry, x, y);
    }

    @Test
    void findsAHandleAlsoALittleOutsideOfIt() {
        assertEquals(1, hit(three, 0, 500, 200));
        assertEquals(1, hit(three, 0, 510, 210));
        assertEquals(0, hit(three, 0, 516, 200));
        assertEquals(0, hit(RootList.of(List.of()), 0, 500, 200));
    }

    @Test
    void theSelectedOrTopmostHandleWins() {
        RootList same = RootList.of(List.of(HERE, HERE, HERE));
        assertEquals(3, hit(same, 0, 500, 100));
        assertEquals(1, hit(same, 1, 500, 100));
        assertEquals(2, hit(same, 2, 512, 100));
        assertEquals(3, hit(same, 0, 512, 100));
    }

    @Test
    void closeHandlesCanBothBeReached() {
        RootList close = RootList.of(List.of(new Root(0, 0), new Root(0.12, 0)));
        assertEquals(1, hit(close, 0, 400, 200));
        assertEquals(2, hit(close, 1, 412, 200));
        assertEquals(1, hit(close, 0, 390, 200), "the nearest one outside of both");
        assertEquals(2, hit(close, 1, 422, 200));
        assertEquals(1, hit(close, 1, 406, 200), "both are visible here, and the selected one is on top");
    }

    @Test
    void theHintTellsWhetherRootsAttract() {
        assertTrue(new Factor(1, 0).attractionHint(1).startsWith("Simple roots attract"));
        assertTrue(new Factor(0, 0).attractionHint(1).startsWith("Simple roots do not attract"));
        assertTrue(new Factor(2, 0).attractionHint(1).startsWith("Simple roots do not attract"));
        assertTrue(new Factor(1, 1.01).attractionHint(1).startsWith("Simple roots do not attract"));
        String[] both = new Factor(3, 0).attractionHint(2).split("\n");
        assertEquals("Simple roots do not attract: |1 − A| is 2.00.", both[0]);
        assertEquals("2-fold roots attract: |1 − A/2| is 0.50.", both[1]);
        assertTrue(new Factor(1.9999, 0).attractionHint(1).endsWith("just below 1."));
    }

    @Test
    void describesThePolynomial() {
        assertEquals("z³ − 6z² + 11z − 6", PolynomialSection.describe(three));
        assertEquals("There are no roots.", PolynomialSection.describe(RootList.of(List.of())));
        assertEquals("The coefficients are too large to be shown.",
                PolynomialSection.describe(RootList.of(java.util.Collections.nCopies(64, new Root(1e9, 1e9)))));
    }
}

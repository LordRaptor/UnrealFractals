package lu.unreal.fractals.app;

import lu.unreal.fractals.app.Dialogs.UnsavedChanges;
import lu.unreal.fractals.app.ExplorerModel.Limit;
import lu.unreal.fractals.app.RootPattern.Field;
import lu.unreal.fractals.app.RootPattern.Kind;
import lu.unreal.fractals.coloring.ColorModel;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.newton.Root;
import lu.unreal.fractals.storage.RenderSettings;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Arranging roots as a trial: what it does, what it leaves alone, and everything that ends it. Without a window. */
class RootArrangingTest {

    private static final RootArrangement CROSS = all(RootPattern.of(Kind.CIRCLE).with(Field.RADIUS, 2));
    private static final Viewport ELSEWHERE = new Viewport(0.5, 0.25, 2);

    @TempDir
    Path folder;
    private final ExplorerModel model = new ExplorerModel();
    private final NewtonModel newton = new NewtonModel(model);
    private final NovaModel nova = new NovaModel(model);
    private final FakeDialogs dialogs = new FakeDialogs();
    private final UserSettings settings = UserSettings.temporary(Path.of("renders"));
    private final SceneDocument document = new SceneDocument(model, dialogs, settings);
    private SceneState start;

    @BeforeEach
    void withFourRoots() {
        newton.addRoot(new Root(1, 1));
        model.load(model.state());
        start = model.state();
        assertFalse(model.canUndoProperty().get());
    }

    private static RootArrangement all(RootPattern pattern) {
        return new RootArrangement(pattern, false, 1);
    }

    private static RootArrangement added(RootPattern pattern, int count) {
        return new RootArrangement(pattern, true, count);
    }

    private void tryCross() {
        assertTrue(newton.tryArrangement(CROSS));
        assertTrue(model.trialProperty().get());
        assertIsCross();
    }

    private void assertIsCross() {
        assertEquals(List.of(new Root(2, 0), new Root(0, 2), new Root(-2, 0), new Root(0, -2)), newton.roots().positions());
    }

    private void assertUndoGoesBackTo(SceneState expected) {
        model.undo();
        assertEquals(expected, model.state());
        assertFalse(model.canUndoProperty().get());
    }

    private void choose(FractalModule module) {
        model.chooseFractal(module, settings.newScene(module.start()));
    }

    @Test
    void allRootsMoveInTheirOrderAndKeepIdsAndColors() {
        newton.setRootColor(2, 0x123456);
        List<Integer> colors = newton.roots().colors();
        tryCross();
        assertEquals(colors, newton.roots().colors());
        assertEquals(List.of(1, 2, 3, 4), newton.roots().entries().stream().map(RootEntry::id).toList());
        assertEquals(newton.roots().positions(), newton.content().roots().positions());
    }

    @Test
    void newRootsLeaveTheOthersAloneAndPatternsCanBeCombined() {
        List<Root> before = newton.roots().positions();
        newton.tryArrangement(added(RootPattern.of(Kind.LINE), 2));
        assertEquals(6, newton.roots().entries().size());
        newton.tryArrangement(added(RootPattern.of(Kind.LINE), 3));
        assertEquals(7, newton.roots().entries().size(), "instead of the trial before, not in addition");
        assertEquals(before, newton.roots().positions().subList(0, 4));
        assertEquals(7, newton.roots().colors().stream().distinct().count());
        model.applyTrial();
        newton.tryArrangement(added(RootPattern.of(Kind.CIRCLE), 5));
        assertEquals(12, newton.roots().entries().size());
        assertEquals(12, newton.roots().entries().stream().map(RootEntry::id).distinct().count());
    }

    @Test
    void applyIsOneStep() {
        for (double radius = 1; radius < 2; radius += 0.25) {
            newton.tryArrangement(all(RootPattern.of(Kind.CIRCLE).with(Field.RADIUS, radius)));
        }
        tryCross();
        SceneState seen = model.state();
        model.applyTrial();
        assertFalse(model.trialProperty().get());
        assertEquals(seen, model.state());
        assertUndoGoesBackTo(start);
        model.redo();
        assertEquals(seen, model.state());
    }

    @Test
    void cancelLeavesNothingBehind() {
        tryCross();
        model.cancelTrial();
        assertFalse(model.trialProperty().get());
        assertEquals(start, model.state());
        assertFalse(model.canUndoProperty().get());
    }

    @Test
    void applyWithoutAnyEffectLeavesNothingToUndo() {
        tryCross();
        model.applyTrial();
        model.undo();
        assertTrue(model.canRedoProperty().get());
        model.redo();
        SceneState cross = model.state();
        tryCross();
        model.applyTrial();
        assertUndoGoesBackTo(start);
        model.redo();
        assertEquals(cross, model.state());
    }

    @Test
    void viewAndColoringAreStepsOfTheirOwnAndSurviveCancel() {
        ColorModel other = model.coloring().models().getLast();
        tryCross();
        model.setViewport(ELSEWHERE);
        model.setColorModel(other);
        assertTrue(model.trialProperty().get());
        assertIsCross();
        model.cancelTrial();
        assertEquals(start.design().withViewport(ELSEWHERE).withColoring(model.coloring()), model.state().design());
        assertEquals(other, model.coloring().model());
        model.undo();
        assertEquals(ELSEWHERE, model.viewport());
        assertUndoGoesBackTo(start);
    }

    @Test
    void afterApplyTheRootsAreTheLastStep() {
        tryCross();
        model.setViewport(ELSEWHERE);
        model.applyTrial();
        assertIsCross();
        model.undo();
        assertEquals(start.design().withViewport(ELSEWHERE), model.state().design());
        assertUndoGoesBackTo(start);
    }

    /** The wheel over the small map also changes the content, but only what is seen of it. */
    @Test
    void lookingAroundOnTheOtherSideDoesNotEndTheTrial() {
        tryCross();
        FractalContent.OtherSide map = newton.content().otherSide();
        model.changeContent(newton.content().withOtherSide(new FractalContent.OtherSide(map.definition(), ELSEWHERE)));
        assertTrue(model.trialProperty().get());
        assertTrue(newton.tryArrangement(all(RootPattern.of(Kind.LINE))));
        assertEquals(ELSEWHERE, newton.content().otherViewport());
        model.cancelTrial();
        assertEquals(ELSEWHERE, newton.content().otherViewport());
        assertEquals(start.design().content(), newton.content().withViewOf(start.design().content()));
        assertUndoGoesBackTo(start);
    }

    @Test
    void theRootOfTheMapCanBeChosenDuringTheTrial() {
        newton.selectRoot(2);
        newton.showOtherSide();
        newton.tryArrangement(added(RootPattern.of(Kind.LINE), 2));
        newton.selectRoot(3);
        assertTrue(model.trialProperty().get());
        newton.selectRoot(6);
        assertTrue(newton.tryArrangement(added(RootPattern.of(Kind.CIRCLE), 2)));
        assertEquals(6, newton.selectedRoot());
        model.cancelTrial();
        assertEquals(3, newton.selectedRoot(), "root 6 is gone");
        assertEquals(4, newton.roots().entries().size());
    }

    @Test
    void undoDuringATrialOnlyCancelsIt() {
        newton.setFactor(2, 0);
        SceneState before = model.state();
        tryCross();
        model.undo();
        assertFalse(model.trialProperty().get());
        assertEquals(before, model.state());
        assertUndoGoesBackTo(start);
    }

    @Test
    void whatWasUndoneBeforeATrialCanBeRedoneAfterCancel() {
        newton.setFactor(2, 0);
        SceneState later = model.state();
        model.undo();
        tryCross();
        assertTrue(model.canUndoProperty().get());
        assertFalse(model.canRedoProperty().get());
        model.redo();
        assertIsCross();
        model.cancelTrial();
        assertTrue(model.canRedoProperty().get());
        model.redo();
        assertEquals(later, model.state());
    }

    /** Each of them is then a second step, after that of the trial. */
    @Test
    void everythingElseThatChangesTheSceneAppliesTheTrialFirst() {
        Map<String, Runnable> changes = new LinkedHashMap<>();
        changes.put("move", () -> newton.moveRoot(1, 3, 3));
        changes.put("color", () -> newton.setRootColor(1, 0x123456));
        changes.put("remove", () -> newton.removeRoot(1));
        changes.put("add", () -> newton.addRoot(new Root(3, 3)));
        changes.put("random", () -> newton.addRandomRoots(3, new Random(1)));
        changes.put("factor", () -> newton.setFactor(2, 0));
        changes.put("epsilon", () -> newton.setEpsilon(1e-3));
        changes.put("side", newton::showOtherSide);
        changes.put("open", () -> newton.open(3, 3));
        changes.put("fractal", () -> choose(NovaModule.INSTANCE));
        changes.forEach((name, change) -> {
            tryCross();
            SceneState seen = model.state();
            change.run();
            assertFalse(model.trialProperty().get(), name);
            assertNotEquals(seen, model.state(), name);
            model.undo();
            assertEquals(seen, model.state(), name);
            assertUndoGoesBackTo(start);
        });
    }

    @Test
    void aDragThatMovesARootAppliesTheTrial() {
        tryCross();
        SceneState seen = model.state();
        model.beginGesture();
        assertTrue(model.trialProperty().get(), "nothing has changed yet");
        newton.moveRoot(1, 3, 3);
        newton.moveRoot(1, 4, 4);
        model.endGesture();
        assertFalse(model.trialProperty().get());
        model.undo();
        assertEquals(seen, model.state());
        assertUndoGoesBackTo(start);
    }

    @Test
    void whatCannotBeChangedDoesNotEndTheTrial() {
        tryCross();
        assertFalse(newton.moveRoot(1, 1e300, 0));
        assertFalse(newton.setFactor(1e300, 0));
        newton.setFactor(1, 0);
        newton.removeRoot(RootList.NONE);
        choose(NewtonModule.INSTANCE);
        assertTrue(model.trialProperty().get());
    }

    @Test
    void aRefusedArrangementKeepsTheLastOne() {
        tryCross();
        SceneState seen = model.state();
        assertFalse(newton.tryArrangement(added(RootPattern.of(Kind.CIRCLE), 61)));
        assertEquals(RootsModel.TOO_MANY_ROOTS, model.limitProperty().get());
        assertFalse(newton.tryArrangement(all(RootPattern.of(Kind.CIRCLE).with(Field.RADIUS, 1e12))));
        assertEquals(Limit.RANGE, model.limitProperty().get());
        for (Field center : List.of(Field.CENTER_RE, Field.CENTER_IM)) {
            assertFalse(newton.tryArrangement(all(RootPattern.of(Kind.LINE).with(center, 1e300))));
        }
        assertEquals(seen, model.state());
        assertTrue(newton.tryArrangement(added(RootPattern.of(Kind.CIRCLE), 60)));
        assertEquals(Limit.NONE, model.limitProperty().get());
    }

    @Test
    void theReasonOfARefusalIsGoneWithTheTrial() {
        for (Runnable end : List.<Runnable>of(model::applyTrial, model::cancelTrial)) {
            tryCross();
            assertFalse(newton.tryArrangement(all(RootPattern.of(Kind.CIRCLE).with(Field.RADIUS, 1e12))));
            assertEquals(Limit.RANGE, model.limitProperty().get());
            end.run();
            assertEquals(Limit.NONE, model.limitProperty().get());
        }
    }

    /** Also if the user then wants to keep the scene. */
    @Test
    void loadingTheSceneOfARenderAppliesTheTrialFirst() {
        RenderSettings render = model.state().renderSettings(OptionalInt.empty());
        tryCross();
        dialogs.answer = UnsavedChanges.CANCEL;
        assertFalse(document.openRender(render, model.coloring()));
        assertFalse(model.trialProperty().get());
        assertIsCross();
        assertUndoGoesBackTo(start);
    }

    @Test
    void anArrangementIsFittedToTheNumberOfRoots() {
        RootList none = new RootList(List.of(), 0);
        RootList full = RootList.of(RootPattern.of(Kind.CIRCLE).places(64));
        RootList almostFull = RootList.of(RootPattern.of(Kind.CIRCLE).places(62));
        assertTrue(CROSS.fitting(none).isNew(), "there is nothing to move");
        assertFalse(CROSS.fitting(almostFull).isNew());
        assertFalse(added(CROSS.pattern(), 5).fitting(full).isNew(), "there is no space");
        assertEquals(added(CROSS.pattern(), 2), added(CROSS.pattern(), 5).fitting(almostFull));
    }

    @Test
    void savingUsesWhatIsSeen() throws Exception {
        tryCross();
        dialogs.file = folder.resolve("cross.json");
        assertTrue(document.save());
        assertFalse(model.trialProperty().get());
        assertFalse(document.isModified());
        assertTrue(Files.exists(dialogs.file));
        newton.moveRoot(1, 3, 3);
        dialogs.answer = UnsavedChanges.DISCARD;
        document.open();
        assertIsCross();
    }

    @Test
    void whateverMayReplaceTheSceneAppliesTheTrialFirst() {
        dialogs.answer = UnsavedChanges.CANCEL;
        dialogs.file = null;
        for (Runnable action : List.<Runnable>of(document::newScene, document::open, document::mayLeave, document::saveAs)) {
            tryCross();
            action.run();
            assertFalse(model.trialProperty().get());
            assertIsCross();
            assertUndoGoesBackTo(start);
        }
        tryCross();
        model.load(start);
        assertFalse(model.trialProperty().get());
        assertEquals(start, model.state());
        assertFalse(model.canUndoProperty().get());
    }

    @Test
    void anAppliedTrialGoesAlongToNovaAndACancelledOneDoesNot() {
        tryCross();
        choose(NovaModule.INSTANCE);
        assertEquals(CROSS.applyTo(((RootsContent) start.design().content()).roots()), nova.roots());
        model.undo();
        assertUndoGoesBackTo(start);

        tryCross();
        model.cancelTrial();
        choose(NovaModule.INSTANCE);
        assertEquals(((RootsContent) start.design().content()).roots(), nova.roots());
    }

    /** The trial of one fractal must not look like one of the other. */
    @Test
    void onlyTheFractalBeingShownCanBeArranged() {
        choose(NovaModule.INSTANCE);
        SceneState seen = model.state();
        assertFalse(newton.tryArrangement(CROSS));
        assertFalse(model.trialProperty().get());
        assertEquals(seen, model.state());
        assertTrue(nova.tryArrangement(CROSS));
        assertEquals(((RootsContent) start.design().content()).roots(), newton.roots());
        assertEquals(newton.roots(), newton.rootsWithoutTrial());
        assertEquals(newton.roots(), nova.rootsWithoutTrial());
    }

    @Test
    void onBothSidesOfNovaTheOtherValuesStay() {
        choose(NovaModule.INSTANCE);
        nova.startAtRoot(2);
        for (int side = 0; side < 2; side++) {
            NovaContent before = nova.content();
            assertTrue(nova.tryArrangement(CROSS));
            assertEquals(before, nova.content().withRoots(before.roots()));
            nova.moveTo(0.25, 0.25);
            assertFalse(model.trialProperty().get(), "c is part of the scene");
            model.undo();
            model.undo();
            assertEquals(before, nova.content());
            nova.showOtherSide();
        }
    }

    @Test
    void withoutRootsNewOnesCanBeArranged() {
        List.of(1, 2, 3, 4).forEach(newton::removeRoot);
        SceneState empty = model.state();
        assertTrue(newton.tryArrangement(CROSS.fitting(newton.roots())));
        assertEquals(1, newton.roots().entries().size());
        model.setViewport(ELSEWHERE);
        model.cancelTrial();
        assertEquals(empty.design().withViewport(ELSEWHERE), model.state().design());
        model.undo();
        assertEquals(empty, model.state());
    }
}

package lu.unreal.fractals.app;

import lu.unreal.fractals.app.Dialogs.UnsavedChanges;
import lu.unreal.fractals.app.NovaContent.Start;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.newton.Root;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Newton and Nova keep their own roots, and copying them on demand. Without a window. */
class RootCopyTest {

    private static final FractalModule NEWTON = NewtonModule.INSTANCE;
    private static final FractalModule NOVA = NovaModule.INSTANCE;
    private static final FractalModule MANDELBROT = MandelbrotModule.INSTANCE;
    private static final int BLUE = 0x0000FF;

    @TempDir
    Path folder;
    private final ExplorerModel model = new ExplorerModel();
    private final NewtonModel newton = new NewtonModel(model);
    private final NovaModel nova = new NovaModel(model);
    private final FakeDialogs dialogs = new FakeDialogs();
    private final UserSettings settings = UserSettings.temporary(Path.of("renders"));
    private final SceneDocument document = new SceneDocument(model, dialogs, settings);

    private void choose(FractalModule module) {
        model.chooseFractal(module, settings.newScene(module.start()));
    }

    /** In the order of the chooser: Newton, Nova, Mandelbrot. */
    private List<String> marks() {
        return document.filesProperty().get().stream().map(SceneFile::mark).toList();
    }

    private static void assertSameRoots(RootsModel expected, RootsModel actual) {
        assertEquals(expected.roots().positions(), actual.roots().positions());
        assertEquals(expected.roots().colors(), actual.roots().colors());
        assertEquals(expected.factor(), actual.factor());
        assertFalse(actual.canCopyRoots());
        assertFalse(expected.canCopyRoots());
    }

    private void changeRoots(RootsModel roots) {
        roots.removeRoot(2);
        roots.addRoot(new Root(0.25, 1.5));
        roots.setRootColor(1, BLUE);
        roots.setFactor(0.9, 0.1);
    }

    // Every fractal has its own

    @Test
    void switchingChangesNothing() {
        for (List<FractalModule> way : List.of(List.of(NEWTON, NOVA), List.of(NOVA, NEWTON))) {
            FractalModule from = way.getFirst();
            FractalModule to = way.getLast();
            RootsModel roots = from == NEWTON ? newton : nova;
            choose(from);
            document.newScene();
            List<Runnable> changes = List.of(() -> { }, () -> changeRoots(roots), model::undo, () -> {
                model.undo();
                model.redo();
            }, () -> {
                dialogs.file = folder.resolve(from.displayName() + ".json");
                assertTrue(document.saveAs());
            }, () -> roots.moveRoot(1, 7, 7), () -> {
                dialogs.answer = UnsavedChanges.DISCARD;
                document.open();
            }, document::newScene);
            for (Runnable change : changes) {
                change.run();
                SceneState own = model.state();
                SceneState other = model.stateOf(to);
                choose(to);
                assertEquals(other.design(), model.state().design(), "change " + changes.indexOf(change));
                assertEquals(to.start(), model.content());
                assertEquals(own, model.stateOf(from));
                choose(from);
                assertEquals(own, model.state());
                assertEquals(other.design(), model.stateOf(to).design());
                model.undo();
                model.undo();
                assertEquals(own, model.state());
            }
        }
    }

    // Copying

    @Test
    void copiesTheRootsTheirColorsAndA() {
        changeRoots(newton);
        newton.setEpsilon(1e-3);
        choose(NOVA);
        for (int side = 0; side < 2; side++) {
            nova.moveTo(0.25, 0.5);
            nova.setEpsilon(1e-5);
            model.setViewport(new Viewport(0, 0, 0.5));
            SceneState before = model.state();
            SceneState source = model.stateOf(NEWTON);
            assertTrue(nova.canCopyRoots());
            nova.copyRoots();
            assertSameRoots(newton, nova);
            NovaContent now = nova.content();
            assertEquals(before.withDesign(before.design().withContent(now)), model.state());
            NovaContent was = (NovaContent) before.design().content();
            assertEquals(was.c(), now.c());
            assertEquals(1e-5, now.epsilon());
            assertEquals(was.otherViewport(), now.otherViewport());
            assertEquals(source, model.stateOf(NEWTON));
            model.undo();
            assertEquals(before, model.state(), "one step");
            nova.showOtherSide();
        }
    }

    @Test
    void copiesFromNovaToo() {
        choose(NOVA);
        changeRoots(nova);
        nova.moveTo(0.25, 0.5);
        choose(NEWTON);
        assertEquals(NOVA, newton.rootsSource().orElseThrow());
        newton.copyRoots();
        assertSameRoots(nova, newton);
        assertEquals(NewtonContent.START.epsilon(), newton.epsilon());
    }

    @Test
    void aFractalThatWasNotShownYetHasItsStartRoots() {
        assertFalse(newton.canCopyRoots());
        changeRoots(newton);
        assertTrue(newton.canCopyRoots());
        newton.copyRoots();
        assertEquals(NewtonContent.START.roots().positions(), newton.roots().positions());
        assertEquals(Factor.ONE, newton.factor());
        assertFalse(newton.canCopyRoots());
        assertEquals(List.of(NEWTON), model.shownModules());
    }

    @Test
    void nothingHappensWhileAnotherFractalIsShown() {
        changeRoots(newton);
        choose(NOVA);
        SceneState before = model.stateOf(NEWTON);
        newton.copyRoots();
        assertEquals(before, model.stateOf(NEWTON));
        assertEquals(NOVA, model.module());
    }

    @Test
    void withoutChangesThereIsNoStep() {
        choose(NOVA);
        nova.copyRoots();
        model.undo();
        assertEquals(NEWTON, model.module());
    }

    @Test
    void theOrderOfTheRootsCounts() {
        newton.removeRoot(1);
        newton.addRoot(new Root(1, 0));
        newton.setRootColor(4, newton.roots().colors().getFirst());
        choose(NOVA);
        assertTrue(nova.canCopyRoots());
        nova.copyRoots();
        assertSameRoots(newton, nova);
        assertEquals(Start.ofRoot(1), nova.content().start(), "it is only at another place in the list");
    }

    // The same root, or another one

    /** A root at the same position stays the same one, and every other is new, whatever its id is in the other fractal. */
    @Test
    void whatIsAboutARootStaysWithItOrBeginsAgain() {
        newton.moveRoot(2, 5, 5);
        choose(NOVA);
        nova.showOtherSide();
        nova.startAtRoot(3);
        nova.selectRoot(3);
        nova.copyRoots();
        assertEquals(Start.ofRoot(3), nova.content().start());
        assertEquals(3, nova.selectedRoot());
        assertEquals(List.of(1, 4, 3), nova.roots().entries().stream().map(RootEntry::id).toList());
        model.undo();

        nova.startAtRoot(2);
        nova.selectRoot(2);
        nova.copyRoots();
        assertEquals(Start.ofRoot(1), nova.content().start(), "the first one");
        assertEquals(RootList.NONE, nova.selectedRoot());
        model.undo();
        assertEquals(Start.ofRoot(2), nova.content().start());
        assertEquals(RootList.NONE, nova.selectedRoot());
        model.redo();
        assertEquals(new Root(5, 5), nova.roots().find(4).orElseThrow().position());
        assertEquals(5, addedId(nova));
    }

    private static int addedId(RootsModel roots) {
        roots.addRoot(new Root(9, 9));
        return roots.roots().entries().getLast().id();
    }

    @Test
    void theMapOfARootIsAboutTheSameOneOrTheFirst() {
        choose(NOVA);
        nova.moveRoot(2, 5, 5);
        choose(NEWTON);
        for (int root = 1; root <= 3; root++) {
            newton.selectRoot(root);
            newton.showOtherSide();
            NewtonContent before = newton.content();
            newton.copyRoots();
            assertTrue(newton.isMapShown());
            assertEquals(root == 2 ? 1 : root, newton.selectedRoot());
            model.undo();
            assertEquals(before, newton.content());
            assertEquals(root, newton.selectedRoot());
            newton.showOtherSide();
        }
    }

    /** Several at one place are not all the same one. */
    @Test
    void rootsAtTheSamePositionStayDifferent() {
        newton.moveRoot(2, 1, 0);
        newton.moveRoot(3, 1, 0);
        choose(NOVA);
        nova.copyRoots();
        assertEquals(List.of(1, 4, 5), nova.roots().entries().stream().map(RootEntry::id).toList());
        assertEquals(3, nova.roots().highestMultiplicity());
    }

    @Test
    void noRootsCanBeCopied() {
        List.of(1, 2, 3).forEach(newton::removeRoot);
        choose(NOVA);
        nova.copyRoots();
        assertTrue(nova.roots().isEmpty());
        assertFalse(nova.canCopyRoots());
        model.undo();
        assertEquals(NovaContent.START, nova.content());
    }

    // With everything else

    @Test
    void undoAndRedoWorkAfterSwitching() {
        changeRoots(newton);
        choose(NOVA);
        nova.copyRoots();
        NovaContent copied = nova.content();
        choose(NEWTON);
        newton.moveRoot(1, 8, 8);
        choose(MANDELBROT);
        for (int i = 0; i < 3; i++) {
            model.undo();
        }
        assertEquals(copied, model.content());
        model.undo();
        assertEquals(NovaContent.START, model.content());
        for (int i = 0; i < 4; i++) {
            model.redo();
        }
        assertEquals(MANDELBROT, model.module());
        assertEquals(copied, nova.content());
        assertEquals(new Root(8, 8), newton.roots().positions().getFirst());
    }

    @Test
    void aTrialIsAppliedFirst() {
        changeRoots(newton);
        choose(NOVA);
        assertTrue(nova.tryArrangement(RootArrangement.START.withPattern(RootPattern.of(RootPattern.Kind.LINE))));
        SceneState seen = model.state();
        nova.copyRoots();
        assertFalse(model.trialProperty().get());
        assertSameRoots(newton, nova);
        model.undo();
        assertEquals(seen, model.state());
        model.undo();
        assertEquals(NovaContent.START, model.content());
    }

    @Test
    void aCopyIsAChangeLikeAnyOther() {
        changeRoots(newton);
        choose(NOVA);
        assertEquals(List.of("* not saved yet", "", ""), marks());
        nova.copyRoots();
        assertEquals(List.of("* not saved yet", "* not saved yet", ""), marks());
        assertEquals("*Untitled - Unreal Fractals", document.titleProperty().get());
        assertFalse(document.mayLeave());
        assertEquals(List.of("unsaved [Nova: not saved yet, Newton: not saved yet]"), dialogs.calls);
        model.undo();
        assertEquals(List.of("* not saved yet", "", ""), marks());
        model.redo();

        // What only the copy has now is still marked.
        choose(NEWTON);
        dialogs.answer = UnsavedChanges.DISCARD;
        document.newScene();
        assertEquals(List.of("", "* not saved yet", ""), marks());
    }

    /** Neither does Nova have roots then that nobody asks about, nor any mark. */
    @Test
    void lookingAtTheOtherFractalTakesNothingThere() {
        newton.moveRoot(1, 2, 2);
        choose(NOVA);
        choose(NEWTON);
        dialogs.answer = UnsavedChanges.DISCARD;
        document.newScene();
        assertEquals(NovaContent.START, nova.content());
        assertEquals(List.of("", "", ""), marks());

        newton.moveRoot(1, 2, 2);
        choose(NOVA);
        model.undo();
        model.undo();
        assertEquals(NovaContent.START, nova.content());
        assertEquals(List.of("", "", ""), marks());
    }

    // Many steps

    /** What this test knows about the file of a fractal. The scene is what it is compared with. */
    private record Known(Path file, SceneState scene) {
    }

    /** The marks are kept up to date step by step. Here they are compared with what follows from the files and the scenes. */
    @Test
    void marksAreAlwaysWhatTheScenesSay() throws Exception {
        List<FractalModule> modules = model.modules().all();
        dialogs.answer = UnsavedChanges.DISCARD;
        for (int seed = 0; seed < 40; seed++) {
            Random random = new Random(seed);
            Path files = Files.createDirectory(folder.resolve("files-" + seed));
            Map<FractalModule, Known> known = new HashMap<>();
            modules.forEach(module -> model.load(SceneState.startingWith(module.start())));
            for (FractalModule module : modules) {
                choose(module);
                document.newScene();
                known.put(module, new Known(null, model.state()));
            }
            StringBuilder steps = new StringBuilder("seed " + seed + ":");
            for (int step = 0; step < 60; step++) {
                FractalModule shown = model.module();
                Map<FractalModule, SceneState> before = new HashMap<>();
                modules.forEach(module -> before.put(module, model.stateOf(module)));
                int action = random.nextInt(11);
                steps.append(' ').append(action);
                switch (action) {
                    case 0, 1 -> choose(modules.get(random.nextInt(3)));
                    case 2 -> model.undo();
                    case 3 -> model.redo();
                    case 4, 5 -> rootsOf(shown).copyRoots();
                    case 6 -> rootsOf(shown).moveRoot(1 + random.nextInt(3), random.nextInt(2), 0);
                    case 7 -> model.zoomAt(100, 100, random.nextBoolean() ? 20 : 0.05);
                    case 8 -> {
                        document.newScene();
                        known.put(shown, new Known(null, model.state()));
                    }
                    case 9 -> {
                        dialogs.file = files.resolve(shown.displayName().substring(0, 3) + ".json");
                        assertTrue(document.saveAs());
                        known.put(shown, new Known(dialogs.file, model.state()));
                    }
                    default -> {
                        if (known.get(shown).file() != null) {
                            dialogs.file = known.get(shown).file();
                            document.open();
                            known.put(shown, new Known(dialogs.file, model.state()));
                        }
                    }
                }
                assertEquals(modules.stream().map(module -> new SceneFile(module, known.get(module).file(),
                        isUnsaved(module, known.get(module)))).toList(), document.filesProperty().get(), steps.toString());
                for (FractalModule module : modules) {
                    if (module != shown && module != model.module()) {
                        assertEquals(before.get(module), model.stateOf(module), steps.toString());
                    }
                }
            }
        }
    }

    private RootsModel rootsOf(FractalModule shown) {
        return shown == NOVA ? nova : newton; // for the Mandelbrot set, nothing happens
    }

    private boolean isUnsaved(FractalModule module, Known known) {
        SceneState now = model.stateOf(module);
        return !now.equals(known.scene()) && (known.file() != null || !now.differsOnlyInViewOrExport(known.scene())
                || module.isViewWorthKeeping(known.scene(), now));
    }
}

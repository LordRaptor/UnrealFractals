package lu.unreal.newtonfractals.app;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HistoryTest {

    private final History<Integer> history = new History<>(0);

    @Test
    void undoesAndRedoesStepByStep() {
        history.change(1, null);
        history.change(2, null);
        assertTrue(history.undo());
        assertEquals(1, history.current());
        assertTrue(history.undo());
        assertEquals(0, history.current());
        assertFalse(history.undo());
        assertTrue(history.redo());
        assertTrue(history.redo());
        assertEquals(2, history.current());
        assertFalse(history.redo());
    }

    @Test
    void aNewChangeEndsRedo() {
        history.change(1, null);
        history.undo();
        history.change(2, null);
        assertFalse(history.canRedo());
        history.undo();
        assertEquals(0, history.current());
    }

    @Test
    void changesOfOneGroupAreOneStep() {
        history.change(1, "a");
        history.change(2, "a");
        history.change(3, "b");
        history.change(4, "a");
        history.undo();
        assertEquals(3, history.current());
        history.undo();
        assertEquals(2, history.current());
        history.undo();
        assertEquals(0, history.current());
        assertFalse(history.canUndo());
    }

    @Test
    void aFinishedStepIsNotContinued() {
        history.change(1, "a");
        history.finishStep();
        history.change(2, "a");
        history.undo();
        assertEquals(1, history.current());
        history.change(3, "a"); // neither is one that was undone
        history.undo();
        assertEquals(1, history.current());
    }

    @Test
    void nothingRemainsOfAStepThatEndsWhereItBegan() {
        history.change(0, null);
        assertFalse(history.canUndo());
        history.change(1, null);
        history.change(2, "a");
        history.change(1, "a");
        history.finishStep();
        history.undo();
        assertEquals(0, history.current());
        assertFalse(history.canUndo());
    }

    @Test
    void theNumberOfStepsIsLimited() {
        for (int i = 1; i <= 5000; i++) {
            history.change(i, null);
        }
        int steps = 0;
        while (history.undo()) {
            steps++;
        }
        assertEquals(1000, steps);
    }
}

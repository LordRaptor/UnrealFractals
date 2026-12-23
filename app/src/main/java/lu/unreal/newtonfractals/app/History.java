package lu.unreal.newtonfractals.app;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Undo and redo for an immutable state.
 *
 * <p>Changes that belong together, such as all movements of one drag, are made with the same <b>group</b> and are undone
 * in one step. A group ends with {@link #finishStep}, or with a change that does not belong to it.
 */
final class History<S> {

    private static final int MAX_STEPS = 1000;

    private final Deque<S> undo = new ArrayDeque<>();
    private final Deque<S> redo = new ArrayDeque<>();
    private S current;
    private Object group;

    History(S start) {
        current = start;
    }

    S current() {
        return current;
    }

    /** @param group what the change belongs to, or null if it is a step of its own */
    void change(S next, Object group) {
        if (next.equals(current)) {
            return;
        }
        if (group == null || !group.equals(this.group)) {
            finishStep();
            undo.push(current);
            if (undo.size() > MAX_STEPS) {
                undo.removeLast();
            }
            this.group = group;
        }
        current = next;
        redo.clear();
    }

    /** The next change is a new step, whatever its group. */
    void finishStep() {
        if (group != null && current.equals(undo.peek())) {
            undo.pop(); // everything ended up as it was before
        }
        group = null;
    }

    boolean canUndo() {
        return !undo.isEmpty();
    }

    boolean canRedo() {
        return !redo.isEmpty();
    }

    /** @return whether there was anything to undo */
    boolean undo() {
        finishStep();
        return move(undo, redo);
    }

    boolean redo() {
        finishStep();
        return move(redo, undo);
    }

    private boolean move(Deque<S> from, Deque<S> to) {
        if (from.isEmpty()) {
            return false;
        }
        to.push(current);
        current = from.pop();
        return true;
    }
}

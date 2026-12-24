package lu.unreal.fractals.app;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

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

    /**
     * Continues with another state, and forgets every older one that it replaces. The rest can still be reached with undo.
     * There is nothing to redo afterwards, as after any change.
     */
    void replace(S next, Predicate<S> replaced) {
        finishStep();
        undo.push(current);
        List<S> kept = new ArrayList<>(undo.size());
        for (S state : undo) {
            // Without what was in between, the same state can follow itself, and that would be a step that does nothing.
            if (!replaced.test(state) && (kept.isEmpty() || !kept.getLast().equals(state))) {
                kept.add(state);
            }
        }
        undo.clear();
        undo.addAll(kept);
        redo.clear();
        current = next;
    }

    /** Changes every state that can be reached, which is not a step. */
    void updateAll(UnaryOperator<S> change) {
        for (Deque<S> states : List.of(undo, redo)) {
            List<S> updated = states.stream().map(change).toList();
            states.clear();
            states.addAll(updated);
        }
        current = change.apply(current);
    }

    /** The next change is a new step, whatever its group. */
    void finishStep() {
        if (group != null && current.equals(undo.peek())) {
            undo.pop(); // everything ended up as it was before
        }
        group = null;
    }

    /** The newest state before the current one of which this is true, if there is any. */
    Optional<S> findLast(Predicate<S> wanted) {
        return undo.stream().filter(wanted).findFirst();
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

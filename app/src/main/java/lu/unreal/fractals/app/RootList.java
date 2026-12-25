package lu.unreal.fractals.app;

import lu.unreal.fractals.fractal.newton.ByRootModel;
import lu.unreal.fractals.fractal.newton.NewtonParameters;
import lu.unreal.fractals.fractal.newton.Root;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;

/**
 * The roots with their colors. Immutable: every change gives a new list.
 *
 * @param lastId the highest id that was ever used, so that no new root is taken for one that was deleted. This is not a
 *               difference between two lists
 */
record RootList(List<RootEntry> entries, int lastId) {

    /** The id of no root. */
    static final int NONE = ColoredPart.NONE;

    RootList {
        entries = List.copyOf(entries);
    }

    /** Gives every root one of the default colors. */
    static RootList of(List<Root> positions) {
        return of(positions, IntStream.range(0, positions.size()).mapToObj(ByRootModel::defaultColor).toList());
    }

    static RootList of(List<Root> positions, List<Integer> colors) {
        return new RootList(IntStream.range(0, positions.size())
                .mapToObj(i -> new RootEntry(i + 1, positions.get(i), colors.get(i))).toList(), positions.size());
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof RootList list && entries.equals(list.entries);
    }

    @Override
    public int hashCode() {
        return entries.hashCode();
    }

    boolean isEmpty() {
        return entries.isEmpty();
    }

    boolean isFull() {
        return entries.size() >= NewtonParameters.MAX_ROOTS;
    }

    Optional<RootEntry> find(int id) {
        return entries.stream().filter(entry -> entry.id() == id).findFirst();
    }

    /** Appends a root with the first default color that is not in use. It is the last entry of the new list. */
    RootList add(Root position) {
        List<Integer> used = colors();
        int rgb = IntStream.range(0, NewtonParameters.MAX_ROOTS).map(ByRootModel::defaultColor)
                .filter(color -> !used.contains(color)).findFirst().orElseThrow();
        List<RootEntry> longer = new ArrayList<>(entries);
        longer.add(new RootEntry(lastId + 1, position, rgb));
        return new RootList(longer, lastId + 1);
    }

    RootList remove(int id) {
        return new RootList(entries.stream().filter(entry -> entry.id() != id).toList(), lastId);
    }

    RootList change(int id, UnaryOperator<RootEntry> change) {
        return new RootList(entries.stream().map(entry -> entry.id() == id ? change.apply(entry) : entry).toList(), lastId);
    }

    /**
     * The roots of another fractal, in their order and with their colors. A root that is already at the same position stays the
     * same one. All others are new, because the ids of the other list say nothing here.
     */
    RootList replacedBy(RootList other) {
        List<RootEntry> own = new ArrayList<>(entries);
        List<RootEntry> copied = new ArrayList<>();
        int last = lastId;
        for (RootEntry entry : other.entries) {
            Optional<RootEntry> same = own.stream().filter(each -> each.position().equals(entry.position())).findFirst();
            same.ifPresent(own::remove);
            copied.add(new RootEntry(same.isPresent() ? same.get().id() : ++last, entry.position(), entry.rgb()));
        }
        return new RootList(copied, last);
    }

    /** Whether the roots are equal, whatever their ids are. */
    boolean looksLike(RootList other) {
        return entries.size() == other.entries.size() && IntStream.range(0, entries.size())
                .allMatch(i -> entries.get(i).withId(1).equals(other.entries.get(i).withId(1)));
    }

    List<Root> positions() {
        return entries.stream().map(RootEntry::position).toList();
    }

    List<Integer> colors() {
        return entries.stream().map(RootEntry::rgb).toList();
    }

    /** How many roots are at this place. */
    int multiplicity(Root position) {
        return (int) entries.stream().filter(entry -> entry.isAt(position)).count();
    }

    /** The highest multiplicity of all roots; 0 if there are none. */
    int highestMultiplicity() {
        return entries.stream().mapToInt(entry -> multiplicity(entry.position())).max().orElse(0);
    }
}

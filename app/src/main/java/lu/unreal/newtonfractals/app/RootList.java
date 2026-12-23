package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.fractal.newton.ByRootModel;
import lu.unreal.newtonfractals.fractal.newton.NewtonParameters;
import lu.unreal.newtonfractals.fractal.newton.Root;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** The roots with their colors. Immutable: every change gives a new list. */
record RootList(List<RootEntry> entries) {

    /** The id of no root. */
    static final int NONE = 0;

    RootList {
        entries = List.copyOf(entries);
    }

    /** Gives every root one of the default colors. */
    static RootList of(List<Root> positions) {
        return of(positions, IntStream.range(0, positions.size()).mapToObj(ByRootModel::defaultColor).toList());
    }

    static RootList of(List<Root> positions, List<Integer> colors) {
        return new RootList(IntStream.range(0, positions.size())
                .mapToObj(i -> new RootEntry(i + 1, positions.get(i), colors.get(i))).toList());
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
        int id = 1 + entries.stream().mapToInt(RootEntry::id).max().orElse(NONE);
        List<Integer> used = colors();
        int rgb = IntStream.range(0, NewtonParameters.MAX_ROOTS).map(ByRootModel::defaultColor)
                .filter(color -> !used.contains(color)).findFirst().orElseThrow();
        List<RootEntry> longer = new ArrayList<>(entries);
        longer.add(new RootEntry(id, position, rgb));
        return new RootList(longer);
    }

    RootList remove(int id) {
        return new RootList(entries.stream().filter(entry -> entry.id() != id).toList());
    }

    RootList change(int id, UnaryOperator<RootEntry> change) {
        return new RootList(entries.stream().map(entry -> entry.id() == id ? change.apply(entry) : entry).toList());
    }

    List<Root> positions() {
        return entries.stream().map(RootEntry::position).toList();
    }

    List<Integer> colors() {
        return entries.stream().map(RootEntry::rgb).toList();
    }

    /** Identities in the order of the roots. */
    List<Integer> ids() {
        return entries.stream().map(RootEntry::id).toList();
    }

    Map<Integer, Integer> colorsById() {
        return entries.stream().collect(Collectors.toMap(RootEntry::id, RootEntry::rgb));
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

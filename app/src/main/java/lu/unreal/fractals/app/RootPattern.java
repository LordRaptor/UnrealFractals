package lu.unreal.fractals.app;

import lu.unreal.fractals.fractal.newton.NewtonParameters;
import lu.unreal.fractals.fractal.newton.Root;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * A regular pattern of roots around a center. Immutable.
 *
 * @param values one for every field, also for those that only other patterns have. So they are still there after trying these
 */
record RootPattern(Kind kind, Map<Field, Double> values) {

    /** What can be typed. Angles are in degrees, counterclockwise from the direction of the real axis. */
    enum Field {
        CENTER_RE("Center", 0, "Real part"),
        CENTER_IM("Center", 0, "Imaginary part"),
        RADIUS("Radius", 1, "Greater than 0"),
        LENGTH("Length", 2, "From the first to the last root, greater than 0"),
        DISTANCE("Distance", 0.5, "Between neighbors, greater than 0"),
        RINGS("Rings", 2, "1 to " + NewtonParameters.MAX_ROOTS + ", but never more than there are roots"),
        COLUMNS("Columns", 3, "Roots in a row, 1 to " + NewtonParameters.MAX_ROOTS),
        TURNS("Turns", 2, "Greater than 0, up to " + MAX_TURNS + ", also with decimals"),
        FIRST_ANGLE("First angle", 0, "In degrees, counterclockwise from the right"),
        ANGLE("Angle", 0, "In degrees, counterclockwise");

        private final String label;
        private final double start;
        private final String hint;

        Field(String label, double start, String hint) {
            this.label = label;
            this.start = start;
            this.hint = hint;
        }

        String hint() {
            return hint;
        }

        boolean isAngle() {
            return this == FIRST_ANGLE || this == ANGLE;
        }

        /** Whether this makes sense at all. The places can still be outside the range that can be used. */
        boolean allows(double value) {
            return Double.isFinite(value) && switch (this) {
                case CENTER_RE, CENTER_IM, FIRST_ANGLE, ANGLE -> true;
                case RADIUS, LENGTH, DISTANCE -> value > 0;
                case RINGS, COLUMNS -> value == Math.rint(value) && value >= 1 && value <= NewtonParameters.MAX_ROOTS;
                case TURNS -> value > 0 && value <= MAX_TURNS;
            };
        }
    }

    enum Kind {
        CIRCLE("Circle", Field.RADIUS, Field.FIRST_ANGLE),
        RINGS("Rings", Field.RADIUS, Field.RINGS, Field.FIRST_ANGLE),
        LINE("Line", Field.LENGTH, Field.ANGLE),
        GRID("Grid", Field.DISTANCE, Field.COLUMNS, Field.ANGLE),
        SPIRAL("Spiral", Field.RADIUS, Field.TURNS, Field.FIRST_ANGLE);

        private final String displayName;
        private final List<Field> fields;

        Kind(String displayName, Field... fields) {
            this.displayName = displayName;
            this.fields = List.of(fields);
        }

        String displayName() {
            return displayName;
        }

        /** What it has besides the center. The first one is its size. */
        List<Field> fields() {
            return fields;
        }

        String label(Field field) {
            return field == Field.RADIUS && this != CIRCLE ? "Outer radius" : field.label;
        }
    }

    private static final int MAX_TURNS = 1000;
    /** So large that no pattern with more than one place fits into the range of roots. Even larger numbers could overflow. */
    private static final double MAX_SIZE = 1e10;
    /** If a place is a number with at most this many digits of the size, apart from an error of the calculation, that is meant. */
    private static final int DIGITS = 12;
    /**
     * The largest error of a calculated offset, relative to its size. Nothing is rounded by more than that, because the polynomial
     * would show it.
     */
    private static final double ERROR = 2e-15;

    /** Relative to the center, before rounding. */
    private record Offset(double x, double y) {

        /** Exact at right angles, however many turns there are. */
        static Offset polar(double radius, double degrees) {
            double withinTurn = degrees % 360;
            int quarters = (int) Math.round(withinTurn / 90);
            double rest = Math.toRadians(withinTurn - quarters * 90);
            double cos = radius * Math.cos(rest);
            double sin = radius * Math.sin(rest);
            return switch (Math.floorMod(quarters, 4)) {
                case 0 -> new Offset(cos, sin);
                case 1 -> new Offset(-sin, cos);
                case 2 -> new Offset(-cos, -sin);
                default -> new Offset(sin, -cos);
            };
        }

        Offset rotated(double degrees) {
            Offset direction = polar(1, degrees);
            return new Offset(x * direction.x - y * direction.y, x * direction.y + y * direction.x);
        }

        /** @param decimals of the numbers that are probably meant */
        Offset withoutError(double size, int decimals) {
            double error = ERROR * Math.max(size, Math.hypot(x, y));
            return new Offset(withoutError(x, error, decimals), withoutError(y, error, decimals));
        }

        private static double withoutError(double value, double error, int decimals) {
            double rounded = BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_EVEN).doubleValue();
            return Math.abs(rounded - value) <= error ? rounded : value;
        }
    }

    RootPattern {
        values = Map.copyOf(values);
        for (Field field : Field.values()) {
            if (!field.allows(values.get(field))) {
                throw new IllegalArgumentException(field + " cannot be " + values.get(field));
            }
        }
    }

    /** With the values that every pattern has at first. */
    static RootPattern of(Kind kind) {
        return new RootPattern(kind, Arrays.stream(Field.values()).collect(Collectors.toMap(field -> field, field -> field.start)));
    }

    RootPattern withKind(Kind newKind) {
        return new RootPattern(newKind, values);
    }

    /** @param value one that the field {@linkplain Field#allows allows} */
    RootPattern with(Field field, double value) {
        Map<Field, Double> changed = new EnumMap<>(values);
        changed.put(field, value);
        return new RootPattern(kind, changed);
    }

    double value(Field field) {
        return values.get(field);
    }

    /** Where this many roots are, in their order. Some places can be outside the range of roots. */
    List<Root> places(int count) {
        double size = Math.min(value(kind.fields().getFirst()), MAX_SIZE);
        List<Offset> offsets = switch (kind) {
            case CIRCLE -> ring(size, count);
            case RINGS -> rings(size, count);
            case LINE -> line(size, count);
            case GRID -> grid(size, count);
            case SPIRAL -> spiral(size, count);
        };
        int decimals = DIGITS - (int) Math.floor(Math.log10(size));
        return offsets.stream().map(offset -> offset.withoutError(size, decimals))
                .map(offset -> new Root(plus(value(Field.CENTER_RE), offset.x()), plus(value(Field.CENTER_IM), offset.y()))).toList();
    }

    /** Adds as on paper, so that 0.1 and 0.2 are 0.3. */
    private static double plus(double center, double offset) {
        return BigDecimal.valueOf(center).add(BigDecimal.valueOf(offset)).doubleValue();
    }

    private List<Offset> ring(double radius, int count) {
        double first = value(Field.FIRST_ANGLE) % 360; // the sum with a large number would be less exact
        return IntStream.range(0, count).mapToObj(i -> Offset.polar(radius, first + 360.0 * i / count)).toList();
    }

    /**
     * From the inside to the outside. Every ring gets one root, and each of the others goes where the neighbors are furthest apart,
     * which leads to numbers in proportion to the radius.
     */
    private List<Offset> rings(double outerRadius, int count) {
        int rings = Math.min((int) value(Field.RINGS), count);
        int[] sizes = new int[rings];
        Arrays.fill(sizes, 1);
        for (int i = rings; i < count; i++) {
            int widest = rings - 1;
            for (int ring = rings - 2; ring >= 0; ring--) {
                if ((ring + 1) * sizes[widest] > (widest + 1) * sizes[ring]) { // compares radius / size
                    widest = ring;
                }
            }
            sizes[widest]++;
        }
        return IntStream.range(0, rings).boxed()
                .flatMap(ring -> ring(outerRadius * (ring + 1) / rings, sizes[ring]).stream()).toList();
    }

    private List<Offset> line(double length, int count) {
        double angle = value(Field.ANGLE);
        return IntStream.range(0, count)
                .mapToObj(i -> Offset.polar(count == 1 ? 0 : length * ((double) i / (count - 1) - 0.5), angle)).toList();
    }

    /** Like writing: from left to right, and from the top to the bottom. */
    private List<Offset> grid(double distance, int count) {
        int columns = (int) value(Field.COLUMNS);
        int rows = (count + columns - 1) / columns;
        double angle = value(Field.ANGLE);
        return IntStream.range(0, count).mapToObj(i -> {
            int row = i / columns;
            int inThisRow = Math.min(columns, count - row * columns);
            return new Offset((i % columns - (inThisRow - 1) / 2.0) * distance, ((rows - 1) / 2.0 - row) * distance).rotated(angle);
        }).toList();
    }

    /** The radius grows evenly with the angle. */
    private List<Offset> spiral(double outerRadius, int count) {
        double first = value(Field.FIRST_ANGLE) % 360;
        double turns = value(Field.TURNS);
        double end = 2 * Math.PI * turns;
        return IntStream.range(0, count).mapToObj(i -> {
            // Exact at both ends.
            double part = i == 0 ? 0 : i == count - 1 ? 1 : angleAt(spiralLength(end) * i / (count - 1), end) / end;
            return Offset.polar(outerRadius * part, first + 360 * turns * part);
        }).toList();
    }

    /** From the center to this angle in radians, for a radius that is the same as the angle. */
    private static double spiralLength(double angle) {
        double root = Math.sqrt(1 + angle * angle);
        // The second part is the inverse hyperbolic sine, written so that it is exact for small angles.
        return (angle * root + Math.log1p(angle + angle * angle / (1 + root))) / 2;
    }

    /** Where the spiral has this length: halves the interval until there are no more numbers in between. */
    private static double angleAt(double length, double end) {
        double low = 0;
        double high = end;
        while (true) {
            double middle = low + (high - low) / 2;
            if (middle <= low || middle >= high) {
                return high;
            }
            if (spiralLength(middle) < length) {
                low = middle;
            } else {
                high = middle;
            }
        }
    }
}

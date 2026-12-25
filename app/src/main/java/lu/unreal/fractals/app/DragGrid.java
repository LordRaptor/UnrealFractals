package lu.unreal.fractals.app;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;

/**
 * The lines over the picture while something is dragged, and their crossings: squares for real and imaginary parts, circles and
 * rays for distances and angles. Equal grids have the same lines.
 */
record DragGrid(CanvasGeometry geometry, Notation notation) {

    /** Smallest distance between two lines on the canvas. The largest is 2.5 times as much. */
    private static final double MIN_DISTANCE = 40;
    /** Smallest distance between two rays at the place in sight that is closest to 0, and the largest number of degrees. */
    private static final double MIN_DISTANCE_OF_RAYS = 20;
    private static final BigDecimal COARSE_RAYS = BigDecimal.valueOf(15);
    /** The next smaller number of degrees. From there on it is 1, 2 or 5 times a power of ten. */
    private static final double FINER_RAYS = 5;
    /** Where rays that are 30 degrees apart begin on the canvas, if 0 is in sight. Closer to it they would cover the picture. */
    private static final double START_OF_MOST_RAYS = 20;
    /** Where all others begin. Not after the first circle, so that every crossing can be seen. */
    private static final double START_OF_ALL_RAYS = 40;
    /** How far a circle, which is drawn as many short lines, can be from a real one on the canvas. */
    private static final double ROUNDNESS = 0.1;

    /**
     * @param points x and y of all its points on the canvas, one after the other. Can end a little outside
     * @param isAxis whether 0 is on this line, in the direction of the real or the imaginary axis
     */
    record Line(double[] points, boolean isAxis) {
    }

    /** A part of a ray, as distances from 0, or of a circle, as angles in radians. */
    private record Part(double from, double to) {
    }

    /** The distance between two lines in the complex plane: 1, 2 or 5 times a power of ten. */
    double step() {
        return decimalStep().doubleValue();
    }

    private BigDecimal decimalStep() {
        return roundNumber(MIN_DISTANCE * unitsPerPoint());
    }

    /** The first number from this one on that is 1, 2 or 5 times a power of ten. */
    private static BigDecimal roundNumber(double smallest) {
        int exponent = (int) Math.floor(Math.log10(smallest));
        for (int digit : new int[]{1, 2, 5}) {
            BigDecimal step = BigDecimal.valueOf(digit).scaleByPowerOfTen(exponent);
            if (step.doubleValue() >= smallest) {
                return step;
            }
        }
        return BigDecimal.ONE.scaleByPowerOfTen(exponent + 1);
    }

    /**
     * The degrees between two rays: 15 near 0, and farther away 5, 2, 1, 0.5 and so on. In the middle of the canvas they are as far
     * apart as circles, so that the cells are about as wide as high. But at the side towards 0 they must not be too close.
     */
    double angleStep() {
        return decimalAngleStep().doubleValue();
    }

    private BigDecimal decimalAngleStep() {
        double middle = Math.hypot(geometry.viewport().centerRe(), geometry.viewport().centerIm());
        double smallest = Math.toDegrees(unitsPerPoint() * Math.max(MIN_DISTANCE_OF_RAYS / distanceFromZero(), MIN_DISTANCE / middle));
        return smallest <= FINER_RAYS ? roundNumber(smallest) : COARSE_RAYS;
    }

    /** From 0 to the nearest place in sight. 0 if that is in sight itself. */
    private double distanceFromZero() {
        return Math.hypot(Math.clamp(0, left(), right()), Math.clamp(0, bottom(), top()));
    }

    /** Exactly the number that is meant, and not 0.30000000000000004. */
    private static double times(long index, BigDecimal step) {
        return step.multiply(BigDecimal.valueOf(index)).doubleValue();
    }

    private double unitsPerPoint() {
        return geometry.unitsPerPixel() * geometry.scale();
    }

    private double left() {
        return geometry.re(0);
    }

    private double right() {
        return geometry.re(geometry.width());
    }

    private double bottom() {
        return geometry.im(geometry.height());
    }

    private double top() {
        return geometry.im(0);
    }

    /** Only those that are in sight. These are never many, whatever the view. */
    List<Line> lines() {
        List<Line> lines = new ArrayList<>();
        if (notation == Notation.POLAR) {
            addRays(lines);
            addCircles(lines);
        } else {
            addSquares(lines);
        }
        return lines;
    }

    private void addSquares(List<Line> lines) {
        BigDecimal step = decimalStep();
        for (long i = first(left()); i <= last(right()); i++) {
            double x = geometry.x(times(i, step));
            lines.add(new Line(new double[]{x, 0, x, geometry.height()}, i == 0));
        }
        for (long i = first(bottom()); i <= last(top()); i++) {
            double y = geometry.y(times(i, step));
            lines.add(new Line(new double[]{0, y, geometry.width(), y}, i == 0));
        }
    }

    /** The index of the first line from this coordinate or distance on. */
    private long first(double from) {
        return (long) Math.ceil(from / step());
    }

    private long last(double to) {
        return (long) Math.floor(to / step());
    }

    /** The angles of all rays that can be in sight. These are few, because they are never close to each other. */
    private double[] rays() {
        BigDecimal step = decimalAngleStep();
        Part directions = directions();
        long first = (long) Math.ceil(Math.toDegrees(directions.from) / step.doubleValue());
        long last = (long) Math.floor(Math.toDegrees(directions.to) / step.doubleValue());
        if (distanceFromZero() == 0) {
            first = last - 360 / step.longValueExact() + 1; // -180 is the same as 180
        }
        return LongStream.rangeClosed(first, last).mapToDouble(index -> times(index, step)).toArray();
    }

    private void addRays(List<Line> lines) {
        for (double degrees : rays()) {
            Offset direction = Offset.polar(1, degrees);
            Part inSight = inSight(direction);
            if (inSight == null) {
                continue;
            }
            double start = degrees % 90 == 0 ? 0 : degrees % 30 == 0 ? START_OF_MOST_RAYS : START_OF_ALL_RAYS;
            double from = Math.max(inSight.from, start * unitsPerPoint());
            if (from < inSight.to) {
                lines.add(new Line(new double[]{geometry.x(from * direction.x()), geometry.y(from * direction.y()),
                        geometry.x(inSight.to * direction.x()), geometry.y(inSight.to * direction.y())}, degrees % 90 == 0));
            }
        }
    }

    /** The part of a ray from 0 that is on the canvas, or null. */
    private Part inSight(Offset direction) {
        Part horizontal = between(left(), right(), direction.x());
        Part vertical = between(bottom(), top(), direction.y());
        double from = Math.max(0, Math.max(horizontal.from, vertical.from));
        double to = Math.min(horizontal.to, vertical.to);
        return from <= to ? new Part(from, to) : null;
    }

    /** Where a coordinate that grows with this speed is between two values. */
    private static Part between(double min, double max, double speed) {
        if (speed == 0) {
            boolean isAlways = min <= 0 && max >= 0;
            return new Part(isAlways ? 0 : Double.POSITIVE_INFINITY, isAlways ? Double.POSITIVE_INFINITY : 0);
        }
        return speed > 0 ? new Part(min / speed, max / speed) : new Part(max / speed, min / speed);
    }

    /** The angles between which the canvas is, seen from 0. Can go beyond half a turn. */
    private Part directions() {
        if (distanceFromZero() == 0) {
            return new Part(-Math.PI, Math.PI);
        }
        double middle = Math.atan2(geometry.viewport().centerIm(), geometry.viewport().centerRe());
        double start = middle;
        double end = middle;
        for (double re : new double[]{left(), right()}) {
            for (double im : new double[]{bottom(), top()}) {
                double corner = middle + Math.IEEEremainder(Math.atan2(im, re) - middle, 2 * Math.PI);
                start = Math.min(start, corner);
                end = Math.max(end, corner);
            }
        }
        return new Part(start, end);
    }

    /**
     * Each only between the directions in which the canvas is, and as many short lines. A real circle could be far too large for JavaFX.
     */
    private void addCircles(List<Line> lines) {
        double nearest = distanceFromZero();
        double farthest = Math.hypot(Math.max(Math.abs(left()), Math.abs(right())), Math.max(Math.abs(bottom()), Math.abs(top())));
        Part directions = directions();
        double start = directions.from;
        double end = directions.to;
        BigDecimal step = decimalStep();
        for (long i = Math.max(1, first(nearest)); i <= last(farthest); i++) {
            double radius = times(i, step);
            int pieces = (int) Math.ceil((end - start) / Math.sqrt(8 * ROUNDNESS / (radius / unitsPerPoint())));
            double[] points = new double[2 * Math.max(2, pieces) + 2];
            for (int point = 0; point < points.length / 2; point++) {
                double angle = start + (end - start) * point / (points.length / 2 - 1);
                points[2 * point] = geometry.x(radius * Math.cos(angle));
                points[2 * point + 1] = geometry.y(radius * Math.sin(angle));
            }
            lines.add(new Line(points, false));
        }
    }

    /**
     * The crossing in sight that is nearest to a place, or nothing if there is none, because the canvas is as small as a cell. Its
     * numbers in this notation are exact. 0 is also a crossing.
     */
    Optional<Offset> nearest(double re, double im) {
        return notation == Notation.POLAR ? nearestOnRays(re, im) : nearestCorner(re, im);
    }

    private Optional<Offset> nearestCorner(double re, double im) {
        if (first(left()) > last(right()) || first(bottom()) > last(top())) {
            return Optional.empty();
        }
        BigDecimal step = decimalStep();
        return Optional.of(new Offset(times(Math.clamp(Math.round(re / step()), first(left()), last(right())), step),
                times(Math.clamp(Math.round(im / step()), first(bottom()), last(top())), step)));
    }

    private Optional<Offset> nearestOnRays(double re, double im) {
        BigDecimal step = decimalStep();
        PolarPoint best = null;
        double smallest = Double.POSITIVE_INFINITY;
        for (double degrees : rays()) {
            Offset direction = Offset.polar(1, degrees);
            Part inSight = inSight(direction);
            if (inSight == null || first(inSight.from) > last(inSight.to)) {
                continue;
            }
            long index = Math.clamp(Math.round((re * direction.x() + im * direction.y()) / step()), first(inSight.from),
                    last(inSight.to));
            double radius = times(index, step);
            double distance = Math.hypot(radius * direction.x() - re, radius * direction.y() - im);
            if (distance < smallest) {
                smallest = distance;
                best = new PolarPoint(radius, degrees);
            }
        }
        return Optional.ofNullable(best).map(PolarPoint::toOffset);
    }
}

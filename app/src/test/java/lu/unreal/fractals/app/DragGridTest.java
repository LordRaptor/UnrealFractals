package lu.unreal.fractals.app;

import lu.unreal.fractals.engine.Viewport;
import org.junit.jupiter.api.Test;

import java.awt.geom.Line2D;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.DoubleStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DragGridTest {

    private static final double WIDTH = 900;
    private static final double HEIGHT = 800;

    private static DragGrid grid(Notation notation, double re, double im, double height) {
        return new DragGrid(new CanvasGeometry(new Viewport(re, im, height), AspectRatio.MATCH_WINDOW, WIDTH, HEIGHT, 1), notation);
    }

    /** At all zooms that the preview can show, also with 0 inside, near the edge and far away. */
    private static List<DragGrid> atRandom(Notation notation) {
        Random random = new Random(5);
        List<DragGrid> grids = new ArrayList<>();
        while (grids.size() < 3000) {
            double height = Math.pow(10, random.nextDouble(-14, 9));
            double distance = random.nextInt(3) == 0 ? height * random.nextDouble(2) : height * Math.pow(10, random.nextDouble(12));
            double angle = random.nextDouble(2 * Math.PI);
            CanvasGeometry geometry = new CanvasGeometry(new Viewport(distance * Math.cos(angle), distance * Math.sin(angle), height),
                    AspectRatio.MATCH_WINDOW, random.nextDouble(200, 4000), random.nextDouble(200, 2200), random.nextBoolean() ? 1 : 1.5);
            if (distance < 1e9 && geometry.isPrecise(1)) {
                grids.add(new DragGrid(geometry, notation));
            }
        }
        return grids;
    }

    private static double pointsPerUnit(DragGrid grid) {
        return 1 / (grid.geometry().unitsPerPixel() * grid.geometry().scale());
    }

    private static boolean isInside(DragGrid grid, Offset place, double margin) {
        double x = grid.geometry().x(place.x());
        double y = grid.geometry().y(place.y());
        return x >= margin && y >= margin && x <= grid.geometry().width() - margin && y <= grid.geometry().height() - margin;
    }

    @Test
    void linesAreARoundNumberApartAndReadable() {
        assertEquals(0.2, grid(Notation.CARTESIAN, 0, 0, 4).step());
        assertEquals(0.5, grid(Notation.POLAR, 0, 0, 5).step());
        assertEquals(1, grid(Notation.POLAR, 0, 0, 20).step());
        for (DragGrid grid : atRandom(Notation.POLAR)) {
            double points = grid.step() * pointsPerUnit(grid);
            assertTrue(points > 39.99 && points < 100.01, grid + ": " + points);
            assertTrue(List.of("1", "2", "5").contains(
                    BigDecimal.valueOf(grid.step()).stripTrailingZeros().unscaledValue().toString()), grid.step() + "");
        }
    }

    @Test
    void squaresCoverTheWholeCanvas() {
        DragGrid grid = grid(Notation.CARTESIAN, 0, 0, 4); // 0.2 are 40 points
        List<DragGrid.Line> lines = grid.lines();
        assertEquals(23 + 21, lines.size());
        assertEquals(2, lines.stream().filter(DragGrid.Line::isAxis).count());
        assertTrue(lines.stream().anyMatch(line -> line.isAxis()
                && line.points()[0] == 450 && line.points()[2] == 450 && line.points()[1] == 0 && line.points()[3] == HEIGHT));
        assertTrue(lines.stream().anyMatch(line -> line.isAxis()
                && line.points()[1] == 400 && line.points()[3] == 400 && line.points()[0] == 0 && line.points()[2] == WIDTH));
    }

    @Test
    void polarHasRaysEvery15DegreesAndCirclesAroundZero() {
        DragGrid grid = grid(Notation.POLAR, 0, 0, 4);
        List<DragGrid.Line> rays = grid.lines().stream().filter(line -> line.points().length == 4).toList();
        List<DragGrid.Line> circles = grid.lines().stream().filter(line -> line.points().length > 4).toList();
        assertEquals(24, rays.size());
        assertEquals(4, rays.stream().filter(DragGrid.Line::isAxis).count());
        assertEquals((int) (Math.hypot(450, 400) / 40), circles.size());
        for (int i = 0; i < circles.size(); i++) {
            double[] points = circles.get(i).points();
            assertEquals(points[0], points[points.length - 2], 1e-6, "closed");
            assertEquals(points[1], points[points.length - 1], 1e-6, "closed");
        }
    }

    /** Otherwise the middle would be covered. */
    @Test
    void raysAreNeverClose() {
        List<double[]> rays = grid(Notation.POLAR, 0, 0, 4).lines().stream().map(DragGrid.Line::points)
                .filter(points -> points.length == 4).toList();
        for (double radius = 1; radius < 390; radius++) {
            List<Double> angles = new ArrayList<>();
            for (double[] ray : rays) {
                double from = Math.hypot(ray[0] - 450, ray[1] - 400);
                double to = Math.hypot(ray[2] - 450, ray[3] - 400);
                if (from <= radius && to >= radius) {
                    angles.add(Math.atan2(ray[3] - 400, ray[2] - 450));
                }
            }
            angles.sort(null);
            for (int i = 1; i < angles.size(); i++) {
                assertTrue((angles.get(i) - angles.get(i - 1)) * radius > Math.min(9, radius), "at " + radius);
            }
            assertEquals(radius > 40 ? 24 : angles.size(), angles.size(), "complete from the first circle on");
        }
    }

    /** In points of the canvas, from 0 to the nearest place in sight and to the middle. */
    private static double distanceOfZero(DragGrid grid, boolean toMiddle) {
        CanvasGeometry geometry = grid.geometry();
        double x = geometry.x(0);
        double y = geometry.y(0);
        return toMiddle ? Math.hypot(x - geometry.width() / 2, y - geometry.height() / 2)
                : Math.hypot(x - Math.clamp(x, 0, geometry.width()), y - Math.clamp(y, 0, geometry.height()));
    }

    @Test
    void raysAreFinerFarFromZero() {
        assertEquals(15, grid(Notation.POLAR, 0, 0, 4).angleStep());
        assertEquals(15, grid(Notation.POLAR, 2.5, 0, 4).angleStep(), "0 is just outside");
        assertEquals(5, grid(Notation.POLAR, 4, 0, 4).angleStep());
        assertEquals(0.02, grid(Notation.POLAR, 1.7, 0.2, 0.01).angleStep());
        int fine = 0;
        for (DragGrid grid : atRandom(Notation.POLAR)) {
            double step = grid.angleStep();
            double nearest = distanceOfZero(grid, false) * Math.toRadians(step);
            double middle = distanceOfZero(grid, true) * Math.toRadians(step);
            if (step == 15) {
                assertTrue(nearest < 60.1 || middle < 120.1, grid + ": " + nearest + ", " + middle);
                continue;
            }
            fine++;
            assertTrue(step <= 5 && List.of("1", "2", "5").contains(
                    BigDecimal.valueOf(step).stripTrailingZeros().unscaledValue().toString()), step + "");
            assertTrue(nearest > 19.99 && middle > 39.99, grid + ": " + nearest + ", " + middle);
            assertTrue(nearest < 50.1 || middle < 100.1, "not finer than needed: " + grid + ": " + nearest + ", " + middle);
        }
        assertTrue(fine > 1500, fine + "");
    }

    @Test
    void raysAre15DegreesApartWheneverZeroIsInSight() {
        for (DragGrid grid : atRandom(Notation.POLAR)) {
            if (distanceOfZero(grid, false) < 200) {
                assertEquals(15, grid.angleStep(), grid.toString());
            }
        }
    }

    /** Whatever place is looked at, the ray and the circle next to it are drawn there. */
    @Test
    void noLineIsMissing() {
        Random random = new Random(11);
        for (DragGrid grid : atRandom(Notation.POLAR)) {
            CanvasGeometry geometry = grid.geometry();
            List<DragGrid.Line> lines = grid.lines();
            for (int i = 0; i < 5; i++) {
                double re = geometry.re(random.nextDouble(geometry.width()));
                double im = geometry.im(random.nextDouble(geometry.height()));
                double radius = Math.hypot(re, im);
                double degrees = Math.toDegrees(Math.atan2(im, re));
                Offset onRay = Offset.polar(radius, Math.rint(degrees / grid.angleStep()) * grid.angleStep());
                if (isInside(grid, onRay, 1) && radius * pointsPerUnit(grid) > 41) {
                    assertTrue(isOnLine(grid, lines, onRay), grid + ": ray at " + onRay);
                }
                Offset onCircle = Offset.polar(Math.rint(radius / grid.step()) * grid.step(), degrees);
                if (isInside(grid, onCircle, 1) && Math.hypot(onCircle.x(), onCircle.y()) > 0) {
                    assertTrue(isOnLine(grid, lines, onCircle), grid + ": circle at " + onCircle);
                }
            }
        }
    }

    private static boolean isOnLine(DragGrid grid, List<DragGrid.Line> lines, Offset place) {
        double x = grid.geometry().x(place.x());
        double y = grid.geometry().y(place.y());
        return lines.stream().map(DragGrid.Line::points).anyMatch(points -> {
            for (int i = 0; i + 3 < points.length; i += 2) {
                if (Line2D.ptSegDist(points[i], points[i + 1], points[i + 2], points[i + 3], x, y) < 0.8) {
                    return true;
                }
            }
            return false;
        });
    }

    @Test
    void theAxesAreStrongerAtEveryZoom() {
        DragGrid grid = grid(Notation.POLAR, 0, -300, 1);
        assertTrue(grid.angleStep() < 0.1);
        List<DragGrid.Line> axes = grid.lines().stream().filter(DragGrid.Line::isAxis).toList();
        assertEquals(1, axes.size());
        assertEquals(450, axes.getFirst().points()[0], 1e-6);
        assertTrue(grid(Notation.POLAR, 212, -212.3, 0.1).lines().stream().noneMatch(DragGrid.Line::isAxis));
    }

    @Test
    void onlyAFewLinesAreDrawnAndNoneFarOutside() {
        for (Notation notation : Notation.values()) {
            for (DragGrid grid : atRandom(notation)) {
                CanvasGeometry geometry = grid.geometry();
                double diagonal = Math.hypot(geometry.width(), geometry.height());
                List<DragGrid.Line> lines = grid.lines();
                assertTrue(lines.size() <= 3 * diagonal / 39 + 26, grid + ": " + lines.size());
                int numbers = lines.stream().mapToInt(line -> line.points().length).sum();
                assertTrue(numbers < 120_000, grid + ": " + numbers);
                assertTrue(lines.stream().flatMapToDouble(line -> DoubleStream.of(line.points()))
                        .allMatch(value -> Math.abs(value) < 4 * diagonal), grid.toString());
            }
        }
    }

    /** Also halfway between two points of a circle, where the drawn line is a little too close to 0. */
    @Test
    void circlesAreRoundAtEverySize() {
        for (DragGrid grid : atRandom(Notation.POLAR)) {
            CanvasGeometry geometry = grid.geometry();
            for (DragGrid.Line line : grid.lines()) {
                double[] points = line.points();
                if (points.length == 4) {
                    continue;
                }
                double radius = Math.hypot(geometry.re(points[0]), geometry.im(points[1]));
                for (int i = 0; i + 3 < points.length; i += 2 * Math.max(1, points.length / 20)) {
                    double middle = Math.hypot(geometry.re((points[i] + points[i + 2]) / 2),
                            geometry.im((points[i + 1] + points[i + 3]) / 2));
                    assertEquals(0, (middle - radius) * pointsPerUnit(grid), 0.7, grid.toString());
                }
                assertEquals(0, Math.IEEEremainder(radius, grid.step()) * pointsPerUnit(grid), 0.7, grid.toString());
            }
        }
    }

    @Test
    void crossingsAreExact() {
        DragGrid squares = grid(Notation.CARTESIAN, 0, 0, 2); // 0.1
        assertEquals(new Offset(0.3, -0.7), squares.nearest(0.312, -0.66).orElseThrow());
        assertEquals(new Offset(0, 0), squares.nearest(-0.01, -0.01).orElseThrow());
        DragGrid polar = grid(Notation.POLAR, 0, 0, 5); // 0.5
        assertEquals(new PolarPoint(0.5, 45).toOffset(), polar.nearest(0.36, 0.34).orElseThrow());
        assertEquals(new PolarPoint(1.5, -90).toOffset(), polar.nearest(0.1, -1.4).orElseThrow());
        assertEquals(new Offset(0, 0), polar.nearest(-0.01, 0.1).orElseThrow());
        assertEquals(new PolarPoint(1.7145, 6.74).toOffset(),
                grid(Notation.POLAR, 1.7, 0.2, 0.01).nearest(1.7027, 0.2011).orElseThrow());
        assertEquals("1.7145 ∠ 6.74°", new PolarPoint(1.7145, 6.74).toString());
    }

    @Test
    void theNumbersOfACrossingAreThoseOfTheGrid() {
        Random random = new Random(9);
        for (DragGrid grid : atRandom(Notation.POLAR)) {
            CanvasGeometry geometry = grid.geometry();
            grid.nearest(geometry.re(random.nextDouble(geometry.width())), geometry.im(random.nextDouble(geometry.height())))
                    .ifPresent(place -> {
                        PolarPoint numbers = PolarPoint.of(place.x(), place.y());
                        for (double[] part : new double[][]{{numbers.degrees(), grid.angleStep()}, {numbers.distance(), grid.step()}}) {
                            assertEquals(0, BigDecimal.valueOf(part[0]).remainder(BigDecimal.valueOf(part[1])).signum(),
                                    grid + ": " + numbers);
                        }
                        assertEquals(place, numbers.toOffset());
                    });
        }
    }

    @Test
    void theNearestCrossingInSightIsFound() {
        Random random = new Random(7);
        for (Notation notation : Notation.values()) {
            for (DragGrid grid : atRandom(notation).subList(0, 1000)) {
                CanvasGeometry geometry = grid.geometry();
                double x = random.nextDouble(-0.2, 1.2) * geometry.width();
                double y = random.nextDouble(-0.2, 1.2) * geometry.height();
                List<Offset> all = crossings(grid);
                double smallest = all.stream().filter(place -> isInside(grid, place, 1))
                        .mapToDouble(place -> distance(geometry, place, x, y)).min().orElse(Double.POSITIVE_INFINITY);
                Offset nearest = grid.nearest(geometry.re(x), geometry.im(y)).orElseThrow(() -> new AssertionError(grid));
                assertTrue(isInside(grid, nearest, -1), grid.toString());
                assertTrue(distance(geometry, nearest, x, y) <= smallest + 0.5, grid.toString());
                assertTrue(all.stream().anyMatch(place -> distance(geometry, place, geometry.x(nearest.x()), geometry.y(nearest.y()))
                        < 0.7), grid + " " + nearest);
            }
        }
    }

    private static double distance(CanvasGeometry geometry, Offset place, double x, double y) {
        return Math.hypot(geometry.x(place.x()) - x, geometry.y(place.y()) - y);
    }

    /** All near the canvas, found in the simplest way. */
    private static List<Offset> crossings(DragGrid grid) {
        CanvasGeometry geometry = grid.geometry();
        double step = grid.step();
        double left = geometry.re(0);
        double right = geometry.re(geometry.width());
        double bottom = geometry.im(geometry.height());
        double top = geometry.im(0);
        List<Offset> all = new ArrayList<>();
        if (grid.notation() == Notation.CARTESIAN) {
            for (long i = (long) (left / step) - 1; i <= right / step + 1; i++) {
                for (long j = (long) (bottom / step) - 1; j <= top / step + 1; j++) {
                    all.add(new Offset(i * step, j * step));
                }
            }
        } else {
            double farthest = DoubleStream.of(Math.hypot(left, top), Math.hypot(right, top), Math.hypot(left, bottom),
                    Math.hypot(right, bottom)).max().orElseThrow();
            double diagonal = Math.hypot(right - left, top - bottom);
            double middle = Math.toDegrees(Math.atan2(geometry.viewport().centerIm(), geometry.viewport().centerRe()));
            double toMiddle = Math.hypot(geometry.viewport().centerRe(), geometry.viewport().centerIm());
            double aside = toMiddle > diagonal / 2 ? Math.toDegrees(Math.asin(diagonal / 2 / toMiddle)) : 180;
            double from = middle - aside;
            double to = middle + aside;
            for (long i = Math.max(0, (long) ((farthest - diagonal) / step) - 1); i <= farthest / step + 1; i++) {
                for (long k = (long) (from / grid.angleStep()) - 1; k <= to / grid.angleStep() + 1; k++) {
                    all.add(Offset.polar(i * step, k * grid.angleStep()));
                }
            }
        }
        return all.stream().filter(place -> isInside(grid, place, -2)).toList();
    }

    /** There is always a crossing in a canvas of the usual size, but one that is smaller than a cell can lie between the lines. */
    @Test
    void onlyATinyCanvasCanHaveNoCrossing() {
        for (Notation notation : Notation.values()) {
            for (DragGrid grid : atRandom(notation)) {
                assertTrue(grid.nearest(0, 0).isPresent(), grid.toString());
            }
            CanvasGeometry tiny = new CanvasGeometry(new Viewport(1.703, 0.213, 0.001), AspectRatio.MATCH_WINDOW, 5, 5, 1);
            assertTrue(new DragGrid(tiny, notation).nearest(1.703, 0.213).isEmpty());
        }
    }

    @Test
    void theLabelIsBesideThePointAndInside() {
        assertArrayEquals(new double[]{118, 90}, beside(100, 100));
        assertArrayEquals(new double[]{880 - 18 - 80, 90}, beside(880, 100), "no space on the right");
        assertArrayEquals(new double[]{118, 0}, beside(100, 2));
        assertArrayEquals(new double[]{118, HEIGHT - 20}, beside(100, HEIGHT));
        assertArrayEquals(new double[]{0, 90}, beside(-500, 100));
        assertArrayEquals(new double[]{WIDTH - 80, HEIGHT - 20}, beside(5000, 5000));
        Random random = new Random(1);
        for (int i = 0; i < 10_000; i++) {
            double width = random.nextDouble(90, 300);
            double x = random.nextDouble(width);
            double y = random.nextDouble(200);
            var place = DragGridView.beside(x, y, 80, 20, width, 200);
            assertTrue(place.getX() >= 0 && place.getY() >= 0 && place.getX() + 80 <= width && place.getY() + 20 <= 200);
            boolean isCovered = x > place.getX() - 10 && x < place.getX() + 90 && y > place.getY() - 10 && y < place.getY() + 30;
            assertTrue(!isCovered, x + " " + y + " of " + width + ": " + place);
        }
    }

    private static double[] beside(double x, double y) {
        var place = DragGridView.beside(x, y, 80, 20, WIDTH, HEIGHT);
        return new double[]{place.getX(), place.getY()};
    }
}

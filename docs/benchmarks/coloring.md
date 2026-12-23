# Coloring measurements

Measured on 2026-12-23: Intel Core i7-7700 (4 cores, 8 threads, 3.6 GHz), JDK 25, Windows 10. One thread, one export tile of
512x512 samples from the default view of degree 8, default settings. Reproduce with
`gradlew :core:jmh -PjmhInclude=ColoringBenchmark`, which takes about 40 seconds. The runs are short, on a desktop in
normal use, and differences below about 20% mean little.

| Color model | One tile | Per sample | Preparing the tables |
|---|---|---|---|
| By root, shaded by iterations (default) | 0.41 ms | 1.6 ns | 0.40 ms |
| By root, shaded by iterations and distance | 0.78 ms | 3.0 ns | 0.74 ms |
| Classic Periodic | 3.8 ms | 15 ns | 0.07 ms |
| Classic Smooth | 3.8 ms | 15 ns | 1.0 ms |
| Grayscale | 0.53 ms | 2.0 ns | 0.06 ms |

- The tables are prepared once per change of a color setting and once per export.
- The classic models cost more because the hue comes from the angle of the final z of each sample. The 134 million samples
  of a 60x40 cm print at 300 DPI with 2x2 samples take one thread about 2 seconds.
- Finding the larger part of z with a comparison instead of `Math.max` and `Math.min` made the classic models about 15%
  faster.

## In the window

Dragging a color setting at 1200x800 pixels with By root and 8 roots, from `gradlew :app:previewSpeed`:

| Samples per pixel | New pictures per second | Latency, median / 95% below |
|---|---|---|
| 1 | 129 | 7 / 12 ms |
| 4x4 | 44 | 38 / 54 ms |

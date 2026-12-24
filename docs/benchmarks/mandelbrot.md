# Mandelbrot measurements

Measured on 2026-12-24: Intel Core i7-7700 (4 cores, 8 threads, 3.6 GHz), JDK 25, Windows 10. A picture of 1200x800 samples on 8
threads, without coloring. Reproduce with `gradlew :core:jmh "-PjmhInclude=MandelbrotBenchmark|EscapeColoringBenchmark"`, which takes
about two minutes. The runs are short, on a desktop in normal use, and differences below about 25% mean little.

| Place | Limit 1000, with shortcuts | without | Limit 5000, with shortcuts | without |
|---|---|---|---|---|
| Start view | 9 ms | 67 ms | 13 ms | 362 ms |
| A small copy, zoom 54 | 50 ms | 73 ms | 94 ms | 336 ms |
| Mostly inside the period-3 bulb | 195 ms | 438 ms | 300 ms | 2347 ms |
| Edge of a tiny copy, zoom 2.7 million | 453 ms | 413 ms | 1701 ms | 1777 ms |

- The formulas for the two largest parts make the start view fast; finding cycles helps everywhere else inside. Only near the edge of a tiny copy
  neither finds anything, and there looking for cycles costs nothing that can be measured.
- The result is the same with and without them, because only exactly repeated values count as a cycle. A test compares both.

## Iteration limits

The preview starts with 1000 and the final render with 5000. With 1000, the slowest place above takes under half a second at full
resolution, and what is shown while moving is coarser and much faster. Less would close the gaps in the spirals at a zoom of a few hundred. For the final
render, 5000 costs little where cycles are found, and up to four times as much where they are not.

## Coloring

One export tile of 512x512 samples from the start view, one thread, with the model Palette:

| Growth | One tile | Per sample |
|---|---|---|
| Linear | 1.6 ms | 6 ns |
| Square root | 1.9 ms | 7 ns |
| Logarithmic | 6.7 ms | 26 ns |

Preparing the table of colors takes 0.4 ms, once per change of a setting. The logarithmic value was unsteady (± 13 ms); it calculates a logarithm for
every sample.

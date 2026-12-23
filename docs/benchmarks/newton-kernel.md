# Newton kernel measurements

Measured on 2026-12-23: Intel Core i7-7700 (4 cores, 8 threads, 3.6 GHz), Oracle JDK 25.0.2, Windows 10. Roots of 1,
default view (center 0, height 4), A = 1, epsilon 1e-6. Reproduce with `gradlew :core:jmh`, or only one class with
`-PjmhInclude=PreviewBenchmark`.

The runs are short, on a desktop in normal use. Differences below about 10% mean little.

## Ways to evaluate p / p'

One thread, 128x128 samples, at most 100 iterations, in milliseconds. Lower is better.

| Degree | Sum of reciprocals (used) | Product of factors | Horner on coefficients |
|---|---|---|---|
| 3 | 2.8 | 2.7 | 2.7 |
| 5 | 4.4 | 5.2 | 5.1 |
| 8 | 8.3 | 10.9 | 10.6 |
| 16 | 20.2 | 32.3 | 32.1 |
| 32 | 52.8 | 99.3 | not measured |

Degree 32 comes from an earlier run, with a nearly identical version of the sum.

- **`1 / sum(1 / (z - r))` is used** because it is the fastest from degree 5 up and level with the others at 3. Its terms
  do not depend on each other, so the processor can overlap them; the other two are chains of dependent steps. It also
  stays in range where p and p' would overflow or underflow.
- All three pass the accuracy tests against a 50-digit reference.
- Writing the product out by hand for exactly 3 roots gave 2.7 ms, so special low-degree kernels are not worth it.
- At degree 8, the loop for real A takes 8.4 ms and the one for complex A 9.2 ms, against 8.3 ms for A = 1.

## Whole images

All 8 threads, 64x64 tiles, calculation only, in milliseconds.

| | Degree 3 | Degree 8 |
|---|---|---|
| Preview, 1200x800, limit 100 | 25.886 ± 3.010 | 89.273 ± 12.645 |
| Preview, 600x400, limit 100 | 6.712 ± 2.165 | 26.044 ± 7.283 |
| Preview, 300x200, limit 100 | 1.956 ± 0.245 | 6.553 ± 2.259 |
| Preview, 150x100, limit 100 | 0.868 ± 0.065 | 2.671 ± 0.353 |
| Final quality, 2400x1600 samples, limit 500 | 100.909 ± 7.126 | 388.833 ± 20.423 |


| Target from the design, at degree 8 | Result |
|---|---|
| Full resolution within 500 ms | Met with a wide margin |
| At least 30 updates per second while dragging (33 ms) | Met by the calculation: with little room at half resolution, comfortably at a quarter |

Coloring, copying to the screen and the wait after dragging come on top. Views where many samples never converge cost up
to the full iteration limit for each of them, so they are slower.

# Nova measurements

Measured on 2026-12-24: Intel Core i7-7700 (4 cores, 8 threads, 3.6 GHz), JDK 25, Windows 10. One thread, 300x200 samples, start
views, A = 1, roots of 1. Reproduce with `gradlew :core:jmh "-PjmhInclude=NovaBenchmark"`, which takes about a minute and a half. The
runs are short, on a computer that was used for other things too, and some single values were very unsteady.

| | 3 roots, limit 500 | 3 roots, limit 2000 | 8 roots, limit 500 | 8 roots, limit 2000 |
|---|---|---|---|---|
| Newton kernel | 10 ms | 10 ms | 32 ms | 30 ms |
| Nova kernel, c = 0 | 12 ms | 12 ms | 35 ms | 34 ms |
| Nova, picture for c = -0.46 + 0.03i | 98 ms | 119 ms | 217 ms | 252 ms |
| the same, without looking for cycles | 182 ms | 437 ms | not usable | 248 ms |
| Nova, map | 61 ms | 66 ms | 197 ms | 200 ms |

- With c = 0 the Nova kernel has the same orbits as Newton's and needs about 15% more time, because it also adds c and looks for
  cycles. So Newton fractals keep their own kernel, which was not changed.
- With c ≠ 0 the fractal itself is slower: near a point where it settles, a Newton step doubles the number of correct digits, but
  with c each step only shrinks the distance by a constant factor.
- Finding cycles makes the black areas cheap, so that a high iteration limit costs little. With 8 roots, it saves nothing at this c,
  and costs nothing that can be measured. The results are the same with and without it, to the last bit; a test
  compares both.
- Following the critical point of a root to a new A takes less than 0.01 ms with 8 roots, once per change.

## Iteration limits

The preview starts with 500 and the final render with 2000. That is more than for Newton, because Nova settles more slowly, and
less than for the Mandelbrot set, because each step costs more.

See [preview](preview.md) for how fluid dragging is.

## Map of a root

It has the same loop. Measured on 2026-12-25 in the same way, with `"-PjmhInclude=NewtonMapBenchmark"`:

| | Limit 300 | Limit 1000 |
|---|---|---|
| 3 roots | 10 ms | 11 ms |
| 8 roots | 20 ms | 20 ms |
| Black area at 2.95i, 3 roots | about 160 ms | about 330 ms |

The black area was unsteady, by up to half of the value or more. For the map, each calculation got roots of its own, because one of them moves with the pixel. That made the Nova kernels no slower: old and new in
turns, twice each, took 59 to 60 ms for the map with 3 roots, 198 to 205 ms with 8, and 90 to 91 and 191 to 193 ms for the picture.

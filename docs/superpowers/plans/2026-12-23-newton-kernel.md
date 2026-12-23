# Newton Kernel Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A fast, tested Newton kernel that fills one tile at a time, with recorded measurements that show whether the preview targets are realistic.

**Architecture:** A small `engine` package defines the contract between fractals and the future render engine. `NewtonKernel` implements it with three separate loops, for A = 1, real A and complex A. A 50-digit reference in the test sources checks the results, and alternative evaluation methods live beside it for benchmarking.

**Tech Stack:** Java 25, JUnit 6.1.3, JMH 1.37. No new dependencies.

**Outcome:** done. Task 4 chose the sum form over the product form described in Task 3, so `NewtonKernel` uses the sum and
`ProductFormKernel` is the candidate. See `docs/benchmarks/newton-kernel.md`.

**Spec:** `docs/superpowers/specs/2026-12-23-fractal-explorer-design.md`, sections 4, 5 and 8. This is task 2 of `docs/roadmap.md`.

## Global Constraints

- Everything is in `core`, base package `lu.unreal.newtonfractals`. No JavaFX.
- Inner loops: no allocation, no `pow`/`exp`/`log`/trigonometry, no square root for comparisons, no interface calls.
- Kernels are immutable and shared between threads. Scratch memory belongs to the call.
- Converged: |p/p'| <= epsilon, before multiplying by A. Default epsilon 1e-6. Iteration limit 1 to 65,535. At most 64 roots.
- Iterations are the steps actually applied, so a start point on a root has 0.
- Never use git worktrees. Work on branch `newton-kernel`. End commit messages with `Co-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>`.

## Review Focus

- 64 roots seen from far away: p' overflows, but the pixel must still converge (Task 3, `farOrbitOfHighDegreeConverges`).
- Many roots on one spot: p' *underflows* nearby, which must not count as converged (Task 3, `repeatedRootIsNotReachedEarly`).
- No roots at all, after deleting the last one: undefined everywhere, no exception (Task 3, `noRootsIsUndefined`).
- A = 0 or a badly chosen A: ends at the limit as not converged, never hangs (Task 3, `zeroAEndsAtLimit`).
- An image split into tiles: identical to the image calculated in one piece (Task 3, `tilesMatchWholeImage`).

## Decisions this plan makes

- `compute` returns `boolean` instead of the `void` in the design sketch: `false` means it stopped early, so nobody mistakes a cancelled tile for a finished one.
- Undefined pixels store the last finite z. `maxAbs` is limited to `Float.MAX_VALUE`.
- The default viewport used for measuring has center 0 and height 4.
- `NewtonsMethod`, `NewtonPixel` and `RealPolynomial` are deleted, as design section 9 allows. `ComplexPolynomial` stays for the polynomial display; its formatting bugs are roadmap task 5.
- Fractal identifier, kernel version and JSON are left to roadmap tasks 3, 5 and 7, which first need them.

## Files after this plan

    core/src/main/java/lu/unreal/newtonfractals/
      engine/ChannelType.java, Channel.java   what is stored per sample
      engine/SampleGrid.java, TileRegion.java sample positions
      engine/TileData.java                    primitive arrays for one tile
      engine/Cancellation.java, TileKernel.java
      fractal/newton/Root.java, NewtonParameters.java
      fractal/newton/NewtonKernel.java
    core/src/test/java/lu/unreal/newtonfractals/
      engine/SampleGridTest.java, TileDataTest.java
      fractal/newton/NewtonParametersTest.java, NewtonKernelTest.java
      fractal/newton/ReferenceNewton.java     50-digit implementation
      fractal/newton/SumFormKernel.java, HornerKernel.java, UnrolledCubicKernel.java
    core/src/jmh/java/lu/unreal/newtonfractals/fractal/newton/
      EvaluationBenchmark.java, PreviewBenchmark.java
    docs/benchmarks/newton-kernel.md

---

### Task 1: Tile contract

**Files:**
- Create: the seven `engine` files and their two tests
- Modify: `core/src/main/java/module-info.java` (export `engine`)

**Interfaces:**
- Produces, in `lu.unreal.newtonfractals.engine`:

  ```java
  public enum ChannelType { BYTE, SHORT, INT, FLOAT, DOUBLE }          // int bytes()
  public record Channel(String name, ChannelType type) {}
  public record SampleGrid(double centerRe, double centerIm, double unitsPerSample, int width, int height) {
      public double re(int column);   // centerRe + (column + 0.5 - width / 2.0) * unitsPerSample
      public double im(int row);      // centerIm - (row + 0.5 - height / 2.0) * unitsPerSample
  }
  public record TileRegion(SampleGrid grid, int x, int y, int width, int height) {}
  public final class TileData {       // sample (column, row) of the tile is at row * width + column
      public TileData(List<Channel> channels, int width, int height);
      public int width();  public int height();  public List<Channel> channels();
      public byte[] bytes(Channel c);  public short[] shorts(Channel c);  public int[] ints(Channel c);
      public float[] floats(Channel c);  public double[] doubles(Channel c);
  }
  @FunctionalInterface public interface Cancellation { boolean isCancelled(); Cancellation NEVER = () -> false; }
  public interface TileKernel {
      List<Channel> channels();
      /** Returns false if cancelled before the tile was complete; the data is then unusable. */
      boolean compute(TileRegion region, TileData out, Cancellation cancel);
  }
  ```

- [ ] **Step 1: Write the failing tests.**
  - `SampleGridTest`, for `new SampleGrid(1, 2, 0.5, 4, 2)`: `re(0) == 0.25`, `re(3) == 1.75`, `im(0) == 2.25`, `im(1) == 1.75` (imaginary values increase upwards).
  - `SampleGridTest`: width, height or units per sample of 0 or less, or a non-finite value, throws `IllegalArgumentException`. A `TileRegion` reaching outside its grid does too.
  - `TileDataTest`: arrays have length `width * height`; repeated calls return the same array; asking for a channel with the wrong type, or one that is not in the list, throws `IllegalArgumentException`.
- [ ] **Step 2: Run** `./gradlew :core:test`. Expected: compilation FAILS on the missing `engine` classes.
- [ ] **Step 3: Implement** the types as declared above.
- [ ] **Step 4: Run** `./gradlew :core:test`. Expected: PASS.
- [ ] **Step 5: Commit** as `Add tile contract between fractals and the render engine`.

---

### Task 2: Parameters and high-precision reference

**Files:**
- Create: `Root.java`, `NewtonParameters.java`, `NewtonParametersTest.java`, `ReferenceNewton.java`
- Modify: `module-info.java` (export `fractal.newton`)

**Interfaces:**
- Produces, in `lu.unreal.newtonfractals.fractal.newton`:

  ```java
  public record Root(double re, double im) {}
  public record NewtonParameters(List<Root> roots, double aRe, double aIm, int iterationLimit, double epsilon) {
      public static final int MAX_ROOTS = 64;
      public static final int MAX_ITERATION_LIMIT = 65_535;
      public static final double DEFAULT_EPSILON = 1e-6;
  }
  // test sources
  final class ReferenceNewton {
      record Outcome(int root, int iterations, double re, double im) {}   // root: index, -1 or -2
      static Outcome iterate(NewtonParameters p, double re, double im);
      /** Same outcome when the start moves by 1e-9 in each of the four directions. */
      static boolean isStable(NewtonParameters p, double re, double im);
  }
  ```

- [ ] **Step 1: Write `NewtonParametersTest`:** 0 and 64 roots are accepted and 65 rejected; limits 1 and 65,535 are accepted, 0 and 65,536 rejected; epsilon must be from 1e-15 to 1; non-finite roots, A or epsilon are rejected, all with `IllegalArgumentException`; changing the list passed in does not change the parameters.
- [ ] **Step 2: Add reference tests** to the same class, with values that can be checked by hand:
  - Roots ±1 from 0: `root == -2`, 0 iterations.
  - Roots ±1 from 1: root index 0, 0 iterations.
  - Root 0 three times, A = 3, from 1: root index 0 after exactly 1 iteration, since p/p' = z/3.
  - Root 0 only, A = 0.5, epsilon 0.1, from 1: 4 iterations, ending at 0.0625.
- [ ] **Step 3: Run** `./gradlew :core:test`. Expected: compilation FAILS.
- [ ] **Step 4: Implement both.** The reference uses `BigDecimal` with 50 digits and the form S = sum of 1 / (z - r_k), step = A / S. A start exactly on a root is converged; S = 0 is undefined. It shares no code with the kernel.
- [ ] **Step 5: Run** `./gradlew :core:test`. Expected: PASS.
- [ ] **Step 6: Commit** as `Add Newton parameters and a high-precision reference`.

---

### Task 3: The kernel

**Files:**
- Create: `NewtonKernel.java`, `NewtonKernelTest.java`
- Delete: `newton/NewtonsMethod.java`, `newton/NewtonPixel.java`, `math/RealPolynomial.java`
- Modify: `module-info.java` (remove the `newton` export)

**Interfaces:**
- Consumes: Tasks 1 and 2.
- Produces:

  ```java
  public final class NewtonKernel implements TileKernel {
      public static final Channel ROOT;        // "root", BYTE
      public static final Channel ITERATIONS;  // "iterations", SHORT, unsigned
      public static final Channel Z_RE, Z_IM;  // "zRe", "zIm", FLOAT
      public static final Channel MAX_ABS;     // "maxAbs", FLOAT
      public static final byte NOT_CONVERGED = -1, UNDEFINED = -2;
      public NewtonKernel(NewtonParameters parameters);          // chooses the loop
      enum Loop { UNIT_A, REAL_A, COMPLEX_A }                    // package-private, for tests
      NewtonKernel(NewtonParameters parameters, Loop loop);
      Loop loop();
  }
  ```

- [ ] **Step 1: Write the failing tests** in `NewtonKernelTest`. "Matches the reference" means equal root and iteration count at every stable point of a 20x20 grid with height 4, final z within 1e-5 * max(1, abs(z)) since it is stored as `float`, and at least 80% of the points stable.
  - `choosesLoopFromA`: 1 gives `UNIT_A`, 0.5 gives `REAL_A`, 1+0.5i gives `COMPLEX_A`.
  - `matchesReference`, parameterized: cube roots of 1; 8 roots of 1; roots 1+2i, -0.5, 0.3-1i; clustered roots 0.5, 0.5001, -1; distant roots 1000, -1, 1i; a double root 1, 1, -1. Each with A = 1, 0.7 and 0.9+0.2i, limit 100.
  - `loopsAgreeForUnitA`: all three loops give identical arrays for A = 1.
  - `startOnRoot`: root index and 0 iterations. `duplicateRootsShareLowestIndex`: roots -1, 1, 1 give index 1, never 2.
  - `criticalPointIsUndefined`: roots 1, -1, i, -i from 0.
  - `farOrbitOfHighDegreeConverges`: the 64 roots of z^64 - 1 from 250 + 10i, limit 500, matches the reference.
  - `repeatedRootIsNotReachedEarly`: 64 roots at 0 from 0.001, A = 1, limit 100: not converged after 100 iterations or converged exactly when the reference does.
  - `hugeStartStaysDefined`: cube roots of 1 from 1e200, limit 10: not converged, with `maxAbs == Float.MAX_VALUE`.
  - `noRootsIsUndefined`; `zeroAEndsAtLimit`: from 0.5, not converged, iterations equal to the limit.
  - `iterationsAreUnsigned`: A = 0 with limit 65,535 reads back as 65,535 through `Short.toUnsignedInt`.
  - `tilesMatchWholeImage`: 64x64 samples in one piece equal four 32x32 tiles, bit for bit.
  - `stopsWhenCancelled`: cancelling at the third check returns `false` and leaves the last row untouched.
- [ ] **Step 2: Run** `./gradlew :core:test`. Expected: compilation FAILS on `NewtonKernel`.
- [ ] **Step 3: Implement `NewtonKernel`.** `compute` checks for cancellation before each row, then calls one of three row methods. The three are written out separately, because sharing the evaluation would need an object to return two values. The pixel loop:

  ```
  maxAbs2 = 0; n = 0
  loop:
    p = z - r[0]; dp = 1                          // skips one multiplication by 1
    for k = 1 ..< degree: u = z - r[k]; dp = dp*u + p; p = p*u
    p2 = |p|^2; dp2 = |dp|^2
    if dp2 > 1e-280 and dp2 < 1e280 and p2 < 1e280:
        if p2 <= epsilon^2 * dp2: converged
        q = p * conj(dp) * (1 / dp2)              // the only division
    else:
        q = fallback(z, scratch)                  // also reached for NaN; may report converged or undefined
    if n == limit: not converged
    next = z - q            (UNIT_A)
           z - aRe * q      (REAL_A)
           z - A * q        (COMPLEX_A)
    if next is not finite: undefined, keep z
    z = next; n++; maxAbs2 = max(maxAbs2, |z|^2)
  ```

  The fallback computes S = sum of 1 / (z - r_k), then q = 1 / S. Each reciprocal is scaled by its larger component (Smith's method) so that it cannot overflow. z equal to a root is converged, S = 0 is undefined, and |q| <= epsilon is converged. After converging, look up the nearest root by squared distance, keeping the first of equals. With no roots, every pixel is undefined.

- [ ] **Step 4: Run** `./gradlew :core:test`. Expected: PASS. If a stable point disagrees with the reference, find the cause; do not loosen the comparison.
- [ ] **Step 5: Delete the prototypes** and run `./gradlew build`. Expected: PASS, and `git grep -n "NewtonPixel\|NewtonsMethod\|RealPolynomial" -- core app` prints nothing.
- [ ] **Step 6: Commit** as `Add Newton kernel and remove the prototypes`.

---

### Task 4: Compare evaluation methods

**Files:**
- Create: `SumFormKernel.java`, `HornerKernel.java`, `UnrolledCubicKernel.java` (test sources), `EvaluationBenchmark.java`
- Delete: `core/src/jmh/java/lu/unreal/newtonfractals/math/PolynomialBenchmark.java`
- Modify: `NewtonKernelTest.java`

**Interfaces:**
- Consumes: `TileKernel`, `NewtonParameters`, the channels of `NewtonKernel`.
- Produces: three `TileKernel` implementations for A = 1, each with a public constructor taking `NewtonParameters`.

- [ ] **Step 1: Run `matchesReference` for A = 1 against the candidates too,** as extra parameters. Expected: compilation FAILS.
- [ ] **Step 2: Implement the candidates.** They differ from the `UNIT_A` loop only in how p/p' is calculated:
  - `SumFormKernel`: 1 / sum(1 / (z - r_k)) in the normal path.
  - `HornerKernel`: combined Horner for p and p' on expanded complex coefficients, stored as flat arrays.
  - `UnrolledCubicKernel`: the product form written out for exactly 3 roots; other counts are rejected.
- [ ] **Step 3: Run** `./gradlew :core:test`. A candidate that fails the clustered or distant roots is a result, not a bug to hide: record it, exclude that case for that candidate with a comment, and do not choose it.
- [ ] **Step 4: Write `EvaluationBenchmark`:** average time in microseconds for one 128x128 tile of the default viewport, single-threaded, limit 100, roots of 1, `degree` 3, 5, 8 and 16, `method` product, sum and Horner. The unrolled cubic, and the product kernel with `REAL_A` and `COMPLEX_A`, are separate benchmark methods. Candidates come from the test sources, which the JMH plugin puts on its classpath; if it does not, move them to `src/jmh` and have the tests use a shared source directory.
- [ ] **Step 5: Run it** with `./gradlew :core:jmh`. If the error exceeds 10% of a score that decides the comparison, rerun that benchmark with 5 iterations and 2 forks.
- [ ] **Step 6: Choose the fastest method that passes every accuracy test.** If it is not the product form by at least 10%, switch `NewtonKernel` to it and rerun the tests. Use the unrolled cubic in `NewtonKernel` only if it is at least 20% faster.
- [ ] **Step 7: Commit** as `Benchmark Newton evaluation methods`.

---

### Task 5: Check the preview targets

**Files:**
- Create: `PreviewBenchmark.java`, `docs/benchmarks/newton-kernel.md`
- Modify: `docs/roadmap.md`

**Interfaces:**
- Consumes: the final `NewtonKernel`.
- Produces: the numbers that decide whether roadmap task 4 can go ahead as designed.

- [ ] **Step 1: Write `PreviewBenchmark`:** average time in milliseconds for a full 1200x800 image in 64x64 tiles, on a fixed thread pool with one thread per logical processor, limit 100, A = 1, `degree` 3 and 8, `factor` 1, 2, 4 and 8 (resolution divided by the factor). A second method measures factor 1 at limit 500 with 2x2 supersampling, the default final quality.
- [ ] **Step 2: Run it** with the machine otherwise idle.
- [ ] **Step 3: Write `docs/benchmarks/newton-kernel.md`:** processor, core count, Java version, date, both result tables, the chosen method and why, and a comparison with the targets: at degree 8, factor 1 within 500 ms, and some factor within 33 ms.
- [ ] **Step 4: If a target is missed,** stop and discuss it with the user before roadmap task 4. The first thing to try would be calculating two or more pixels side by side in one loop.
- [ ] **Step 5: Set roadmap task 2 to `Done`, run `./gradlew build`, commit** as `Record Newton kernel performance`, and open a pull request. Expected: both CI jobs pass.

# Project Setup Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A current, reproducible Gradle build with a GUI-free `core`, a JavaFX `app` that opens a window, a working benchmark setup, and CI on GitHub.

**Architecture:** Two Gradle subprojects, `core` and `app`, where `app` depends on `core`. Settings common to both live in the root `build.gradle`. Existing sources move to `core` with unchanged packages.

**Tech Stack:** Java 25, Gradle 9.9.4 (Groovy DSL), JavaFX 25.0.5, JUnit 6.1.3, JMH 1.37.

**Spec:** `docs/superpowers/specs/2026-12-23-fractal-explorer-design.md`, sections 3 and 9. This is task 1 of `docs/roadmap.md`.

**Order:** Tasks 1 to 5, in sequence.

## Global Constraints

- Java 25 through a Gradle toolchain; Gradle 9.9.4.
- JavaFX 25.0.5 with plugin `org.openjfx.javafxplugin` 0.1.0; JUnit 6.1.3 plus `junit-platform-launcher`; JMH 1.37 with plugin `me.champeau.jmh` 0.7.4.
- Guava and commons-math3 are removed. Gson is not added until a task needs it.
- `core` must not depend on JavaFX. Base package: `lu.unreal.newtonfractals`.
- Never use git worktrees. Work on branch `project-setup` in the current directory. Push only as described in Task 5.
- End every commit message with `Co-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>`.
- This task fixes no math or formatting bugs. Those belong to roadmap tasks 2 and 5.

## Review Focus

- Fresh clone: must build without any untracked file (Task 4, step 6).
- Checkout path containing spaces, as here: build, tests and `run` must work (Task 4, steps 5 and 6).
- Clone on Linux or macOS: `gradlew` must have LF line endings and be executable (Task 1, step 6).
- `createFromRoots()` with no roots: still an `IllegalArgumentException` with the same message once Guava is gone (Task 2, step 1).
- JavaFX and Java versions that do not fit together: must fail a test, not only when someone opens the app (Task 4, step 1).

## Files after this plan

    .gitattributes, .gitignore, README.md
    .github/workflows/build.yml
    settings.gradle                 includes core and app
    build.gradle                    group, version, repositories, toolchain, encoding, JUnit
    gradle/wrapper/...              now tracked
    core/build.gradle               java-library, JMH
    core/src/main/java/...          existing math and newton packages
    core/src/test/java/...          existing and new tests
    core/src/jmh/java/...           baseline benchmark
    app/build.gradle                application, JavaFX
    app/src/main/java/lu/unreal/newtonfractals/app/ExplorerApp.java
    app/src/test/java/lu/unreal/newtonfractals/app/ExplorerAppTest.java

---

### Task 1: Current toolchain and tracked wrapper

**Files:**
- Modify: `build.gradle`, `.gitignore`, `gradle/wrapper/*`, `gradlew`, `gradlew.bat`
- Create: `.gitattributes`

**Interfaces:**
- Produces: `./gradlew` running Gradle 9.9.4 on Java 25.

- [ ] **Step 1: Point the wrapper at 9.9.4.** Gradle 7.1 cannot run on Java 25, so edit `distributionUrl` in `gradle/wrapper/gradle-wrapper.properties` by hand to `https\://services.gradle.org/distributions/gradle-9.9.4-bin.zip`.

- [ ] **Step 2: Update `build.gradle`**, still a single project:
  - `group = 'lu.unreal'`, `version = '1.0-SNAPSHOT'`
  - `java.toolchain.languageVersion = JavaLanguageVersion.of(25)`
  - `options.encoding = 'UTF-8'` for every `JavaCompile` task
  - `testImplementation platform('org.junit:junit-bom:6.1.3')`, `testImplementation 'org.junit.jupiter:junit-jupiter'`, `testRuntimeOnly 'org.junit.platform:junit-platform-launcher'`
  - Leave Guava and commons-math3 for Task 2.

- [ ] **Step 3: Regenerate the wrapper.** Get the checksum with `curl -sL https://services.gradle.org/distributions/gradle-9.9.4-bin.zip.sha256`, then run this command twice, since the first run still uses the old wrapper JAR:

  `./gradlew wrapper --gradle-version 9.9.4 --distribution-type bin --gradle-distribution-sha256-sum <checksum>`

- [ ] **Step 4: Verify.** `./gradlew --version` shows Gradle 9.9.4 and JVM 25. `./gradlew clean build --warning-mode all` succeeds with 3 tests passed and no deprecation warnings from our scripts.

- [ ] **Step 5: Track the wrapper.** In `.gitignore`, remove `/gradle/` and change `/build/` to `build/`. Create `.gitattributes`:

  ```
  * text=auto
  gradlew text eol=lf
  *.bat text eol=crlf
  *.jar binary
  ```

- [ ] **Step 6: Commit** as `Upgrade to Gradle 9.9.4 and Java 25`, including the wrapper files. Before committing, run `git add --chmod=+x gradlew`. Then check that `git ls-files -s --eol gradlew` shows mode `100755` and `i/lf w/lf`, and that `git ls-files gradle` lists both the JAR and the properties file.

---

### Task 2: `core` subproject without Guava and commons-math3

**Files:**
- Create: `core/build.gradle`
- Modify: `settings.gradle`, `build.gradle`
- Move: `src/` to `core/src/` with `git mv`
- Modify in `core/src/main/java/lu/unreal/newtonfractals/`: `math/Complex.java`, `math/ComplexMath.java`, `math/ComplexPolynomial.java`, `newton/NewtonsMethod.java`
- Test: `core/src/test/java/lu/unreal/newtonfractals/math/ComplexPolynomialTest.java`

**Interfaces:**
- Produces: project `:core` with unchanged public classes and signatures. The root `subprojects` block supplies repositories, toolchain, encoding and JUnit to every subproject.

- [ ] **Step 1: Add tests that pin current behaviour** to `ComplexPolynomialTest`, before moving anything:

  ```java
  @Test
  public void createFromRootsRejectsEmptyInput() {
      var e = assertThrows(IllegalArgumentException.class, () -> ComplexPolynomial.createFromRoots());
      assertEquals("At least 1 root required", e.getMessage());
  }

  @Test
  public void evaluatesAtComplexPoint() {
      // (z - 1)(z - i) at z = 2 + i  ->  (1 + i) * 2 = 2 + 2i
      var p = ComplexPolynomial.createFromRoots(new Complex(1, 0), new Complex(0, 1));
      var out = new Complex(0, 0);
      p.evaluate(new Complex(2, 1), out);
      assertEquals(2.0, out.getReal(), 1e-12);
      assertEquals(2.0, out.getImaginary(), 1e-12);
  }
  ```

- [ ] **Step 2: Run** `./gradlew test`. Expected: 5 tests pass, against the old dependencies.

- [ ] **Step 3: Split the build.** `settings.gradle` gets `include 'core'`. Move `src` to `core/src`. The root `build.gradle` keeps the common settings in a `subprojects` block that applies the `java` plugin. `core/build.gradle` applies `java-library` and declares no dependencies.

- [ ] **Step 4: Run** `./gradlew build`. Expected: compilation FAILS on the missing `com.google.common` and `org.apache.commons` packages.

- [ ] **Step 5: Replace the library calls.** `FastMath.x` becomes `Math.x`. The `Preconditions` check becomes an `if` that throws `IllegalArgumentException` with the same message. Delete the unused imports.

- [ ] **Step 6: Verify.** `./gradlew clean build` passes with 5 tests. `git grep -nE "com\.google|org\.apache" -- core` prints nothing.

- [ ] **Step 7: Commit** as `Move sources to core and drop Guava and commons-math3`. `git status` must show the sources as renames.

---

### Task 3: Benchmark setup with a baseline

**Files:**
- Modify: `core/build.gradle`
- Create: `core/src/jmh/java/lu/unreal/newtonfractals/math/PolynomialBenchmark.java`

**Interfaces:**
- Consumes: `ComplexPolynomial.createFromRoots(Complex...)`, `evaluate(Complex, Complex)`.
- Produces: `./gradlew :core:jmh`, and a baseline number for roadmap task 2.

- [ ] **Step 1: Apply `me.champeau.jmh` 0.7.4** with `jmhVersion = '1.37'`, 1 fork, 3 warm-up and 3 measurement iterations of 1 second each.

- [ ] **Step 2: Write `PolynomialBenchmark`:** average time in nanoseconds, `@Param({"3", "8"}) int degree`, roots evenly spaced on the unit circle. One benchmark method `evaluate` evaluates at z = 0.7 + 0.4i, read from a non-final `@State` field, and returns the output object.

- [ ] **Step 3: Run** `./gradlew :core:jmh`. Expected: a result line for each degree. If the plugin fails on Gradle 9.9.4, replace it with a `jmh` source set, the `jmh-core` and `jmh-generator-annprocess` 1.37 dependencies, and a `JavaExec` task named `jmh`.

- [ ] **Step 4: Verify** that `./gradlew clean build` passes and does not run the benchmarks.

- [ ] **Step 5: Commit** as `Add JMH with a polynomial evaluation baseline`, with the two measured values in the commit body.

---

### Task 4: JavaFX window and README

**Files:**
- Create: `app/build.gradle`, `README.md`, and the two `ExplorerApp` files listed above
- Modify: `settings.gradle`

**Interfaces:**
- Consumes: project `:core`.
- Produces: `public class ExplorerApp extends javafx.application.Application` with `static Scene createScene()`, and `./gradlew :app:run`.

- [ ] **Step 1: Create the subproject and a failing test.** Add `app` to `settings.gradle`. `app/build.gradle` applies `application` and `org.openjfx.javafxplugin` 0.1.0, with JavaFX version `25.0.5`, module `javafx.controls`, `implementation project(':core')`, main class `lu.unreal.newtonfractals.app.ExplorerApp`, and `applicationDefaultJvmArgs = ['--enable-native-access=javafx.graphics']`. The test starts the real JavaFX toolkit:

  ```java
  @Test
  void createsSceneOnJavaFxThread() throws Exception {
      var scene = new CompletableFuture<Scene>();
      Platform.startup(() -> {
          try {
              scene.complete(ExplorerApp.createScene());
          } catch (Throwable t) {
              scene.completeExceptionally(t);
          }
      });
      Scene created = scene.get(10, TimeUnit.SECONDS);
      assertEquals(1200, created.getWidth());
      assertEquals(800, created.getHeight());
  }
  ```

- [ ] **Step 2: Run** `./gradlew :app:test`. Expected: compilation FAILS because `ExplorerApp` does not exist. If instead the JavaFX plugin fails on Gradle 9.9.4, declare `javafx-base`, `javafx-graphics` and `javafx-controls` 25.0.5 with the `win` classifier, and put them on the module path of `run` and `test` with `--add-modules javafx.controls`.

- [ ] **Step 3: Implement `ExplorerApp`.** `createScene()` returns a 1200x800 scene holding an empty `BorderPane`. `start` shows it in a window titled `Fractal Explorer`. `main` calls `launch(args)`.

- [ ] **Step 4: Run** `./gradlew build`. Expected: PASS, 6 tests in total. `./gradlew :core:dependencies --configuration runtimeClasspath` lists no dependencies.

- [ ] **Step 5: Open the window** with `./gradlew :app:run`. Expected: an empty window titled `Fractal Explorer`, no errors or native-access warnings in the console, and the command ends when the window is closed. Ask the user to confirm what they see.

- [ ] **Step 6: Write `README.md`, update the roadmap, commit.** The README says what the project is, that JDK 25 is required, how to build, run and benchmark (`./gradlew build`, `:app:run`, `:core:jmh`), what `core` and `app` contain, and links the design and roadmap. Commit as `Add JavaFX app skeleton and README`. Then clone the repository into a new directory whose name contains a space, inside the session's scratchpad, and run `./gradlew build` there. Expected: PASS.

---

### Task 5: Continuous integration on GitHub

**Files:**
- Create: `.github/workflows/build.yml`
- Modify: `README.md`, `docs/roadmap.md`

**Interfaces:**
- Consumes: `./gradlew build` and `./gradlew :core:build`.
- Produces: a `Build` workflow with the jobs `windows` and `core-linux`.

- [ ] **Step 1: Create the workflow.** Linux builds only `core`, because the `app` test needs a display. That job also proves that `gradlew` is executable after a checkout.

  ```yaml
  name: Build
  on:
    push:
      branches: [master]
    pull_request:
  permissions:
    contents: read
  concurrency:
    group: ${{ github.workflow }}-${{ github.ref }}
    cancel-in-progress: true
  jobs:
    windows:
      runs-on: windows-latest
      timeout-minutes: 20
      steps:
        - uses: actions/checkout@v7
        - uses: actions/setup-java@v6
          with:
            distribution: temurin
            java-version: '25'
        - uses: gradle/actions/setup-gradle@v6
        - run: ./gradlew build
        - uses: actions/upload-artifact@v7
          if: failure()
          with:
            name: test-reports
            path: '**/build/reports/tests/'
    core-linux:
      runs-on: ubuntu-latest
      timeout-minutes: 20
      steps:
        - uses: actions/checkout@v7
        - uses: actions/setup-java@v6
          with:
            distribution: temurin
            java-version: '25'
        - uses: gradle/actions/setup-gradle@v6
        - run: ./gradlew :core:build
  ```

- [ ] **Step 2: Add the build badge** for `LordRaptor/newton-fractals` to the top of the README, and commit as `Add GitHub Actions build`.

- [ ] **Step 3: Ask the user** before pushing `project-setup` and opening a pull request against `master`. The workflow only runs once it is on GitHub.

- [ ] **Step 4: After approval, push and open the pull request,** then follow it with `gh pr checks --watch`. Expected: both jobs pass. If the JavaFX toolkit cannot start on the Windows runner, do not skip the test silently: report it to the user with the log.

- [ ] **Step 5: Set roadmap task 1 to `Done`,** commit as `Mark project setup as done`, and push. Leave merging to the user.

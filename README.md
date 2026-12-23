# Newton Fractals

[![Build](https://github.com/LordRaptor/newton-fractals/actions/workflows/build.yml/badge.svg)](https://github.com/LordRaptor/newton-fractals/actions/workflows/build.yml)

An interactive fractal explorer, starting with Newton fractals: place and drag the roots of a polynomial, watch the
fractal change, then export it in high resolution. The render system underneath is meant to work for other fractals too.

Work in progress. So far there is a build, some math prototypes and an empty window. See the
[roadmap](docs/roadmap.md) for what comes next and the
[design](docs/superpowers/specs/2026-12-23-fractal-explorer-design.md) for how it is meant to work.

## Building

Requires JDK 25. Gradle is downloaded by the wrapper. The commands work as written in PowerShell; in cmd, use `gradlew.bat`.

| Command | Does |
|---|---|
| `./gradlew build` | Compiles everything and runs the tests |
| `./gradlew :app:run` | Opens the explorer |
| `./gradlew :core:jmh` | Runs the benchmarks (not part of `build`) |
| `./gradlew :app:installDist` | Puts a runnable copy in `app/build/install/app`; needs JDK 25 on the machine, and works only on the operating system it was built on |

On Windows, `scripts/smoke-test-app.ps1` checks that the installed copy starts.
## Projects

- `core`: math, and later the render engine, fractals and export. Has no GUI and must not depend on JavaFX.
- `app`: the JavaFX application.

# Newton Fractals

[![Build](https://github.com/LordRaptor/newton-fractals/actions/workflows/build.yml/badge.svg)](https://github.com/LordRaptor/newton-fractals/actions/workflows/build.yml)

An interactive fractal explorer, starting with Newton fractals: place and drag the roots of a polynomial, watch the
fractal change, then export it in high resolution. The render system underneath is meant to work for other fractals too.

Work in progress. You can already design Newton fractals: add and drag roots, change the factor A, and save what you find
as a scene, in several ways of coloring. Exporting works in `core`; the dialog for it comes next. See the [roadmap](docs/roadmap.md) for what is planned and the
[design](docs/superpowers/specs/2026-12-23-fractal-explorer-design.md) for how it is meant to work.

## Controls

| Action | Input |
|---|---|
| Add a root | Double-click an empty place, or **Add root** in the sidebar |
| Move a root | Drag its handle |
| Select a root | Click its handle or its row in the sidebar |
| Delete the selected root | Delete |
| Zoom at the pointer | Mouse wheel |
| Zoom to a rectangle | Shift + drag; Escape cancels |
| Pan | Drag an empty place |
| Reset the view | Home |
| Undo, redo | Ctrl+Z, Ctrl+Y or Ctrl+Shift+Z |
| New, open, save, save as | Ctrl+N, Ctrl+O, Ctrl+S, Ctrl+Shift+S |

The sidebar has the exact numbers and the colors of the roots, the expanded polynomial, the factor A with a small pad to
drag it on, the quality of the preview and of the final render, and the coloring. Undo covers the roots with their colors,
A, the view and the coloring. A scene is a JSON file with everything needed to get the same picture again.

The view can also be typed as numbers in the sidebar. While you move, the preview is calculated at a reduced resolution;
it becomes sharp once you pause.

Four color models can be chosen, each with its own settings: **By root** gives every root a color, **Classic Periodic** and
**Classic Smooth** are those of an older project, and **Grayscale** only shows how far away the iteration went. Changing colors does
not calculate anything again.

To add a color model, write a class that implements `ColorModel` and add it to the list in `NewtonFractal`. The controls in
the sidebar and the format of the scene files follow from the settings that it describes.

## Building

Requires JDK 25. Gradle is downloaded by the wrapper. The commands work as written in PowerShell; in cmd, use `gradlew.bat`.

| Command | Does |
|---|---|
| `./gradlew build` | Compiles everything and runs the tests |
| `./gradlew :app:run` | Opens the explorer |
| `./gradlew :core:jmh` | Runs the benchmarks (not part of `build`) |
| `./gradlew :app:previewSpeed` | Measures the preview in the real window, about a minute; see [the results](docs/benchmarks/preview.md) |
| `./gradlew :core:exportSpeed` | Measures calculating and exporting a large print, about a minute and 0.6 GB; see [the results](docs/benchmarks/export.md) |
| `./gradlew :app:windowPictures` | Saves pictures of the window in `app/build/window-pictures` |
| `./gradlew :app:installDist` | Puts a runnable copy in `app/build/install/app`; needs JDK 25 on the machine, and works only on the operating system it was built on |

On Windows, `scripts/smoke-test-app.ps1` checks that the installed copy starts.

## Projects

- `core`: math, the render engine, fractals, scene files, stored renders and image export. Has no GUI and must not depend on JavaFX.
- `app`: the JavaFX application.

# Unreal Fractals

[![Build](https://github.com/LordRaptor/UnrealFractals/actions/workflows/build.yml/badge.svg)](https://github.com/LordRaptor/UnrealFractals/actions/workflows/build.yml)

An interactive fractal explorer for Newton fractals, the Mandelbrot set and Julia sets: place and drag the roots of a polynomial and
watch the fractal change, or drag a point over the Mandelbrot set and watch its Julia set, then export it in high resolution, for example as a large print.

![The window of the app, with a Newton fractal of eight roots](docs/explorer.png)

## Starting it

Download the newest `unreal-fractals-...-windows.zip` from the [releases](https://github.com/LordRaptor/UnrealFractals/releases),
unpack it and start `Unreal Fractals.exe`. It needs no Java.

To build it yourself instead:

With JDK 25 installed, run `./gradlew :app:run` in this folder (`gradlew.bat :app:run` in cmd). Gradle is downloaded by the
wrapper.

`./gradlew :app:appImage` makes a Windows app that needs no Java: start `Unreal Fractals.exe` in
`app/build/app-image/Unreal Fractals`. The whole folder can be moved, but the .exe needs the files next to it. It is not
signed, so Windows or an antivirus program may warn about it or block it; `./gradlew :app:run` works without it.

## First steps

1. Drag one of the round handles in the picture. Each is a root, and the area around it is what ends up there.
2. Double-click anywhere to add a root. Click the colored square of a root in the sidebar to change its color.
3. Zoom with the mouse wheel and drag the background to move around.
4. Press Ctrl+S to keep the scene, or Ctrl+E to export an image.
5. Choose **Mandelbrot / Julia** under **Fractal** at the top of the sidebar, and drag the point c along the edge of the black area.
   The small picture shows its Julia set; double-click anywhere to open the one of that point.

## Controls

| Action | Input |
|---|---|
| Add a root | Double-click an empty place, or **Add root** in the sidebar |
| Add several roots at random places | **Add random roots** in the sidebar |
| Move a root | Drag its handle |
| Select a root | Click its handle or its row in the sidebar |
| Delete the selected root | Delete |
| Change c of the Julia set | Drag its handle on the Mandelbrot set, or drag on the small one in the sidebar |
| Open the Julia set of a point | Double-click the point on the Mandelbrot set |
| Change between the Mandelbrot and the Julia set | Click the small picture, or the buttons under **Fractal** |
| Zoom the small Mandelbrot set | Mouse wheel over it |
| Zoom at the pointer | Mouse wheel |
| Zoom to a rectangle | Shift + drag; Escape cancels |
| Pan | Drag an empty place |
| Reset the view | Home |
| Undo, redo | Ctrl+Z, Ctrl+Y or Ctrl+Shift+Z |
| New, open, save, save as | Ctrl+N, Ctrl+O, Ctrl+S, Ctrl+Shift+S |
| Export an image | Ctrl+E |
| Open a stored render | Ctrl+Shift+O |
| Show this list | F1 |

The sidebar has the exact numbers and the colors of the roots, the expanded polynomial, the factor A with a small pad to
drag it on, the quality of the preview and of the final render, and the coloring. Undo covers the roots with their colors,
A, epsilon, the view and the coloring. A scene is a JSON file with everything needed to get the same picture again.

The view can also be typed as numbers in the sidebar. While you move, the preview is calculated at a reduced resolution;
it becomes sharp once you pause.

For Newton fractals, four color models can be chosen, each with its own settings: **By root** gives every root a color, **Classic Periodic** and
**Classic Smooth** are those of an older project, and **Grayscale** only shows how far away the iteration went. Changing colors does
not calculate anything again.

Clicking a colored square opens a palette, a hue circle and the codes of the color (hex, RGB and HSB), which can also be typed.
The picture follows at once, and undo brings the old color back. Pointing at a color shows its codes too.

With the classic models, set **Colors from** to **Roots** to use your own colors for the roots instead of fixed hues.

By root is darker where a root is reached slowly. Other values of A make everything slower, which is left out, so that the picture
keeps its brightness while you change A. Turn off **Even out A** to see the plain number of iterations. If the picture suddenly
turns black, A is so close to 0 or to the edge of the disc that the roots are not reached in time: raise the iteration limit.

## Choosing a fractal

**Fractal** at the top of the sidebar changes between **Newton** and **Mandelbrot / Julia**. While the app is open, each keeps its view, colors, quality and
file as you left them, and undo also brings back the other fractal. A scene file contains only the one that is shown, and each fractal needs a file of its own. When you close the app,
it asks about unsaved changes of both. If you only looked around in a new scene, it does not ask, unless you moved c, or zoomed
into the Mandelbrot or the Julia set at least 10 times or changed the iteration limit there.
The same goes for **New scene**, for opening a file and for opening a render. **New scene** and opening a file cannot be undone, but they only replace one fractal.

The **Mandelbrot set** is a map: every point c of it stands for a **Julia set**. Both repeat z² + c; the map starts at 0 everywhere and asks which c
let it escape, and a Julia set keeps c and asks which starting points do. The handle, a ring with four lines, marks c. The section **Julia set of c** has its numbers, some
well-known values, and a small picture of the other side, which follows while you drag c. On the Julia side, that picture is the map: drag on it to change c, and zoom it to
place c precisely. The good places are on the edge of the black area. Folding the section stops the small picture.

Each side keeps its own view and quality; the colors are the same for both. A scene file contains both sides, and undo covers c and the side.

Black are the points that do not
escape within the iteration limit. If details look filled up after zooming in, raise **Iteration limit** under **Preview quality**, and under
**Final render** for the image. Zooming ends at about 10^13, where the numbers are not exact enough any more.

Two color models are made for it:

- **Palette** blends 2 to 8 colors that repeat with the number of iterations. Click the strip to choose a ready-made palette, one of which only changes
  in brightness and one of which stays distinguishable with a red-green color deficiency. Click a color to change it, **+** and **−** to add or remove one at the end, or
  right-click a color to do that anywhere. Pointing at the strip shows the codes of all colors.
- **Grayscale** goes from black to white and back.

Both have the same settings for the rest: **Repeat after** is the number of iterations after which the colors begin again. **Growth** makes every repetition longer than the
one before, except with *Linear*; that keeps deep zooms from turning into noise. **Shift** moves the colors along, and **Inside** is the color of the points that do not escape.

## Exporting

**Export image** asks for the size, the quality, and a folder. Choose a common resolution, such as that of your screen or 4K, or
type a size in pixels, centimeters or inches. The picture is never stretched: a wider image shows more at the sides. The frame in
the preview shows exactly what the image will contain. The render then runs in the background while you go on exploring. It can
be paused, cancelled and continued at any time, also after closing the app: finished parts stay in the folder.

Every render has a folder of its own, with the image in `images`. The other files are what was calculated. With them,
**File > Open render** can write the same picture in other colors within seconds, continue where a render stopped, or load its
scene again. They can take several gigabytes for a large print, so delete them when you no longer need them, and do not store
renders in a synchronized folder such as OneDrive.

## Building

Requires JDK 25. The commands work as written in PowerShell; in cmd, use `gradlew.bat`.

| Command | Does |
|---|---|
| `./gradlew build` | Compiles everything and runs the tests |
| `./gradlew :app:run` | Opens the explorer |
| `./gradlew :core:jmh` | Runs the benchmarks (not part of `build`) |
| `./gradlew :app:previewSpeed` | Measures the preview in the real window, about a minute and a half; see [the results](docs/benchmarks/preview.md) |
| `./gradlew :core:exportSpeed` | Measures calculating and exporting a large print, about a minute and 0.6 GB; see [the results](docs/benchmarks/export.md) |
| `./gradlew :app:appImage` | Makes `Unreal Fractals.exe` with its own Java runtime, about 90 MB |
| `./gradlew :app:appIcon` | Draws the icon again from the scenes in `app/src/icon` |
| `./gradlew :app:windowPictures` | Saves pictures of the window in `app/build/window-pictures` |
| `./gradlew :app:installDist` | Puts a runnable copy in `app/build/install/app`; needs JDK 25 on the machine, and works only on the operating system it was built on |

On Windows, `scripts/smoke-test-app.ps1` checks that the installed copy starts, and with `-Image` the app with its own runtime. It
does not touch your settings.

To add a color model, write a class that implements `ColorModel` and add it to the list in `NewtonFractal` or `MandelbrotFractal`. The controls in
the sidebar and the format of the scene files follow from the settings that it describes.

To add a fractal, write a `Fractal` in `core`, with its kernel, parameters and color models, and a `FractalModule` in `app`, with
what the user edits and the controls for it. `NewtonModule` is the example with everything, and `MandelbrotModule` that of a pair of
a map and its pictures: what implements `MarkedPoint` can use the handle, the small picture and the buttons for the sides as they are. Add the module
to the list in `FractalModules`, and it can be chosen in the sidebar. The controls of all fractals stay connected while another one is shown, so they
must read their content with `ExplorerModel.stateOf`.

The [design](docs/superpowers/specs/2026-12-23-fractal-explorer-design.md) explains how it all works, and the
[roadmap](docs/roadmap.md) what was done and what may come later. The render system is meant to work for other fractals too.

## Releases

Every change on `master` that passes all checks can become a release: [semantic-release](https://semantic-release.gitbook.io) reads
the commit messages since the last one, chooses the version, writes the notes and attaches the Windows app.

| Message starts with | New version |
|---|---|
| `fix:` or `perf:` | 1.0.0 → 1.0.1 |
| `feat:` | 1.0.0 → 1.1.0 |
| any of them, with a line `BREAKING CHANGE: ...` at the end | 1.0.0 → 2.0.0 |
| `docs:`, `test:`, `refactor:`, `build:`, `ci:`, `chore:` | none |

## Projects

- `core`: math, the render engine, fractals, scene files, stored renders and image export. Has no GUI and must not depend on JavaFX.
- `app`: the JavaFX application.

## License

[Apache License 2.0](LICENSE). The Windows app also contains [software from others](THIRD-PARTY.md).

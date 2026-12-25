# Unreal Fractals

[![Build](https://github.com/LordRaptor/UnrealFractals/actions/workflows/build.yml/badge.svg)](https://github.com/LordRaptor/UnrealFractals/actions/workflows/build.yml)

An interactive fractal explorer for Newton and Nova fractals, the Mandelbrot set and Julia sets: place and drag the roots of a polynomial and
watch the fractal change, or drag a point over a map such as the Mandelbrot set and watch the picture that belongs to it, then export it in high resolution, for example as a large print.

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
3. Zoom with the mouse wheel, or drag a rectangle over an empty place to zoom to it. Drag with the middle mouse button to move around.
4. Press Ctrl+S to keep the scene, or Ctrl+E to export an image.
5. Choose **Mandelbrot / Julia** under **Fractal** at the top of the sidebar, and drag the point c along the edge of the black area.
   The small picture shows its Julia set; double-click anywhere to open the one of that point. **Nova** works the same way, with your roots.

## Controls

| Action | Input |
|---|---|
| Add a root | Double-click an empty place, or **Add root** in the sidebar |
| Add several roots at random places | **Add random roots** in the sidebar |
| Type positions of roots as distance and angle | **distance ∠ angle°** above the list of roots |
| Arrange roots in a circle or another pattern | **Arrange roots** in the sidebar; Escape cancels |
| Copy roots between Newton and Nova | **Copy roots and A from ...** in the sidebar |
| Move a root | Drag its handle |
| Snap a root to the grid | Hold Shift while dragging it |
| Select a root | Click its handle or its row in the sidebar |
| Choose the root that a map is about | On the map: click its handle or its number in the sidebar, or use **Map of** |
| Delete the selected root | Delete |
| Change c of a Julia set or a Nova fractal | Drag its handle on the map, or drag on the small map in the sidebar |
| Open the picture of a point | Double-click the point on the map |
| Change between the map and the picture | Click the small picture, or the buttons under **Fractal** |
| Zoom the small map | Mouse wheel over it |
| Zoom at the pointer | Mouse wheel |
| Zoom to a rectangle | Drag over an empty place, or with Shift also over a handle; Escape cancels |
| Pan | Drag with the middle mouse button |
| Reset the view | Home |
| Undo, redo | Ctrl+Z, Ctrl+Y or Ctrl+Shift+Z |
| New, open, save, save as | Ctrl+N, Ctrl+O, Ctrl+S, Ctrl+Shift+S |
| Export an image | Ctrl+E |
| Open a stored render | Ctrl+Shift+O |
| Show this list | F1 |

The sidebar has the exact numbers and the colors of the roots, the expanded polynomial, the factor A with a small pad to
drag it on, the quality of the preview and of the final render, and the coloring. Undo covers the roots with their colors,
A, epsilon, the view and the coloring. A scene is a JSON file with everything needed to get the same picture again.

Above the list of roots, choose how their positions are shown and typed: as real and imaginary part, or as the distance from 0 and the angle in degrees,
counterclockwise from the right. For example, `1 ∠ 90°` is i. Changing this never moves a root, and the app remembers it. You can type any angle; it is shown between −180 and 180.
Rest the pointer on a field to see the whole position in both ways.

While you drag a root in the large picture, a faint grid appears, and the position is shown beside the root. The grid has squares, or circles and rays every
15° with **distance ∠ angle°**. The lines become finer as you zoom in, and so do the rays once 0 is far enough outside the picture. Hold **Shift** to put the root exactly on the nearest crossing in sight. The grid is never part of an exported image.

**Arrange roots** puts roots in a circle, in rings, on a line, in a grid or along a spiral. Choose whether all existing roots move there, in the order of the
list, or new ones are added, so that patterns can be combined. The picture shows the result at once, but it is only a trial: **Apply** keeps it as one step
for undo, and **Cancel**, Escape or undo takes it back. Zooming, panning and the coloring do not end the trial. Anything else that changes or uses the scene, such as dragging a root,
changing the color of one, saving or exporting, applies it first, and so does folding the section. Afterwards every root is independent again.

The status bar says what the picture shows under the pointer: at which root the point ends, with its number and the code of its color,
or after how many iterations it escapes. Rest the pointer on a handle to see which root it is.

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

**Fractal** at the top of the sidebar changes between **Newton**, **Nova** and **Mandelbrot / Julia**. While the app is open, each keeps its view, colors, quality and
file as you left them, and undo also brings back the other fractal.

Newton and Nova each have their own roots. To continue with those of the other one, click **Copy roots and A from Newton** (or **from Nova**)
in the section **Roots**. That replaces the roots with their colors and A by what the other fractal has now, saved or not. Everything
else stays, also the other fractal, and undo brings the old roots back. The button is disabled if both have the same already.

A scene file contains only the fractal that is shown, and each needs a file of its own. The open list shows the name of each file, with
a star for unsaved changes, or **not saved yet** if there are changes without a file. The line **Also unsaved** below it names the other
fractals with unsaved changes; click a name to show that fractal.

When you close the app, it asks once about all unsaved changes: tick what you want to save. The changes of the others are lost, but only
if the app really closes. If you only looked around in a new scene, it does not ask, unless you moved c, or zoomed
into a map or its picture at least 10 times or changed the iteration limit there. A Newton fractal itself does not count, only its map.
The same goes for **New scene**, for opening a file and for opening a render. **New scene** and opening a file cannot be undone, but they only replace one fractal.

The **Mandelbrot set** is a map: every point c of it stands for a **Julia set**. Both repeat z² + c; the map starts at 0 everywhere and asks which c
let it escape, and a Julia set keeps c and asks which starting points do. The handle, a ring with four lines, marks c. The section **Julia set of c** has its numbers, some
well-known values, and a small picture of the other side, which follows while you drag c. On the Julia side, that picture is the map: drag on it to change c, and zoom it to
place c precisely. The good places are on the edge of the black area. Folding the section stops the small picture.

Each side keeps its own view and quality; the colors are the same for both. A scene file contains both sides, and undo covers c and the side.

### Map of a root

A Newton fractal has a map, too: choose **Map of a root** under **Fractal**. Every point of it is a position of the selected root, while the others stay where they are. The color says at which root
the average of all of them ends up, and black that it never settles. Put two roots at −1 and 1, select a third one and zoom in at 2.95i: there is a small Mandelbrot set.

- Drag the selected root, and the small picture shows the Newton fractal of its position. Double-click a point to put the root there and open that fractal.
- Click the handle or the number of another root to see its map, or choose it under **Map of**. Dragging a root that is not selected, or typing its position, changes the map.
- The map needs at least 3 roots. Until then, a double-click adds one. With exactly 3 and A = 1, a Newton fractal has black areas exactly where the map is black, if the iteration limit is high enough. With more roots or another A, the map misses many of them.
- While the Newton fractal is shown, the section **Map of root ...** has a small map, on which you can drag to move the root. It is that of the selected root, and stays with it once you drag or zoom there. It is folded at first.

Black are the points of the Mandelbrot and the Julia sets that do not
escape within the iteration limit. If details look filled up after zooming in, raise **Iteration limit** under **Preview quality**, and under
**Final render** for the image. Zooming ends at about 10^13, where the numbers are not exact enough any more.

Two color models are made for them:

- **Palette** blends 2 to 8 colors that repeat with the number of iterations. Click the strip to choose a ready-made palette, one of which only changes
  in brightness and one of which stays distinguishable with a red-green color deficiency. Click a color to change it, **+** and **−** to add or remove one at the end, or
  right-click a color to do that anywhere. Pointing at the strip shows the codes of all colors.
- **Grayscale** goes from black to white and back.

Both have the same settings for the rest: **Repeat after** is the number of iterations after which the colors begin again. **Growth** makes every repetition longer than the
one before, except with *Linear*; that keeps deep zooms from turning into noise. **Shift** moves the colors along, and **Inside** is the color of the points that do not escape.

### Nova

A **Nova fractal** is a Newton fractal in which a constant c is added in every step. With c = 0 it is the Newton fractal; with others, chains, spirals and black areas appear.
As with the Mandelbrot set, there are two sides:

- **Map of c** shows what becomes of every c. The black areas are where the steps never settle, and zoomed in, many of them look like small Mandelbrot sets. Drag the handle of c there:
  next to a black area and inside of it, its picture is the most interesting.
- **Picture of one c** has the handles of the roots and that of c, which is the one with four lines. If they are close together, you grab the nearest. If they are at the same place, it is c, unless
  the root is selected in the list. The roots, A and random roots work as for Newton.

**Interesting values** has some for the roots of a new scene. Roots cannot be placed on the map, because it shows values of c and not of z; **Add root** and **Add random roots** put them into the picture of c.

Each area has the color of the root that is nearest to where it settles. With c ≠ 0 that is not the root itself, so an area can change its color at once while you drag c.

**Map starts at** is for the curious: the map follows one point for every c. The critical point of a root shows black areas best, and which root you choose changes the map.
With A = 1 it is the root itself, and with another A the sidebar says where it is. Choose *Other value* to type any point.

The color models are those of Newton fractals. **By root** has no **Even out A** here, because the speed no longer depends on A alone.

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
| `./gradlew :app:previewSpeed` | Measures the preview in the real window, about three minutes, or less for only one fractal with `-Ponly=nova` or `-Ponly=newton-map`; see [the results](docs/benchmarks/preview.md) |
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
a map and its pictures: what implements `MarkedPoint` can use the handle, the section with the small picture and the buttons for the sides as they are. `NovaModule` is both: a content that
implements `RootsContent`, with a model that extends `RootsModel`, gets the list of roots, their handles and A. Add the module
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

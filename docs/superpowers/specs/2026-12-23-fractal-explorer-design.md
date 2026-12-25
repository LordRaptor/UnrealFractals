# Unreal Fractals: project design

Status: approved 2026-12-23. Items marked **(call)** are Claude's proposals, not decisions the user made.

## 1. Intent

The previous generator (`E:\My Files\workspace\Java\Fractals`) could not be explored. The workaround was to generate
random previews and pick the good ones. This project replaces that with direct exploration: place and drag the roots of
a polynomial, watch the Newton fractal change, then export the result in high resolution.

Newton is the first fractal on a **generic render system**. Others, such as Mandelbrot, are added later without
changing that system.

### Goals, in priority order
1. Fluid exploration: dragging a root or changing A updates the picture as you move.
2. A render system that knows nothing about any particular fractal.
3. Efficient calculation, especially the complex math.
4. High-resolution export that is resumable and recolorable.

### Non-goals for the first version
- Building Mandelbrot or any other second fractal. Section 4 checks the design against it on paper.
- GPU rendering, arbitrary-precision zoom, animation, random generation.
- Reading files from the old project.

### Anti-goals
- Java object serialization for stored data.
- Per-pixel objects, or per-pixel virtual calls, in calculation or coloring.
- An export that looks complete when it is not.
- A window that freezes while calculating.

## 2. Approaches considered

| Approach | Trade-off |
|---|---|
| **JavaFX + CPU (chosen by the user)** | One implementation per fractal, and the preview matches the export. Adds a GUI dependency. |
| Swing + CPU | No GUI dependency, but more manual sidebar work and a dated look. |
| GPU preview + CPU export | Smoothest dragging, but two implementations per fractal that can differ, and usually single precision. |

## 3. Structure and tooling

Two Gradle subprojects **(call)**, so the build itself enforces the boundary:

- `core`: engine, storage, PNG export, fractals. No JavaFX.
- `app`: JavaFX application. Depends on `core`.

Base package stays `lu.unreal.fractals` **(call)**, with `engine`, `storage`, `export` and `fractal.newton` below it.

| Item | Now | Target |
|---|---|---|
| Java | not specified | 25 LTS, through a Gradle toolchain (already installed) |
| Gradle | 7.1 | 9.9.4 |
| JavaFX | none | 25.0.5 (matches Java 25), plugin `org.openjfx.javafxplugin` 0.1.0 |
| JUnit | 5.7.0 | 6.1.3, plus `junit-platform-launcher` |
| JMH | none | 1.37, plugin `me.champeau.jmh` 0.7.4 |
| Gson | none | 2.15.0, for settings files only |
| Guava, commons-math3 | used in a few places | removed |

If a plugin turns out not to work with this Gradle version, the builder may replace it or configure the task by hand.
The Gradle wrapper files are tracked, so that a fresh clone builds.

**Continuous integration:** GitHub Actions runs on every push to `master` and every pull request. It does a full build on
Windows, the platform the app is used on, and builds `core` on Linux as a portability check. Benchmarks do not run
there, since shared machines give unreliable timings.

## 4. Render system

### Data flow

    settings --> kernel --> tile channels --> coloring --> pixels --> preview
                               |                             |
                               +--> tile files (export) -----+--> PNG

Changing a color setting re-runs only the coloring step, in both preview and export.

### What a fractal supplies
- An identifier and a kernel version. The version is raised when a change alters calculated results.
- Immutable calculation parameters, and how they are read from and written to JSON.
- Its **channels**: a list of names with primitive types (`byte`, `short`, `int`, `float`, `double`).
- A **kernel** built once per render from the parameters. One call fills one tile's primitive arrays.
- Any number of **color models**, which turn a tile's channels into RGB values, also one tile per call. See below.
- In `app` only: its sidebar section and mouse overlay.

Sketch, with exact names left to the builder:

    interface TileKernel {
        boolean compute(TileRegion region, TileData out, Cancellation cancel);
    }

The first two points are the interface `Fractal`: id, kernel version, parameters to and from JSON, and creating a kernel
for an iteration limit. The iteration limit is not a parameter, because preview and final render differ in it. Scene files
and later `render.json` are put together from the same parts, see `DescriptionJson`.

Virtual calls happen per tile. The pixel loop is entirely inside the fractal's code. Kernels are immutable and shared
between threads; any scratch memory belongs to the call.

**Mandelbrot check:** parameters are the iteration limit and escape radius; channels are iterations (`int`) and final z
(two `double`s); the coloring derives smooth iterations; no root overlay. Nothing in the engine has to change.

### Color models
- A fractal registers a list of color models. Adding one means writing one class and registering it, with no change to
  the engine, storage, export or existing models.
- Each model has a stable identifier, a display name, the channels it reads, and its own settings with defaults. It
  describes those settings (type, range, default), so the sidebar can build their controls without model-specific code.
- The sidebar has a model selector. Switching models recolors at once, without recalculating, and each model remembers
  its settings while you switch.
- A setting is a number (range, step, optionally a linear or logarithmic slider), one of several options, a switch, a color,
  or the colors of the parts of the fractal, such as its roots. The last kind has no control among the settings, because it is
  edited in the list of the parts.
- Scenes and `coloring.json` store the chosen model's identifier and settings, and those of the other models. Settings that
  are missing have their default. An unknown chosen model or an invalid value is an error with a message.
- Colors may depend on the sample values, the settings and the parameters of the fractal, but not on the picture as a whole
  or the iteration limit, so that tiles fit together and the preview matches the final image. The parameters are those that
  the values were calculated with: a stored render uses its own, and a late preview picture those from before the change.
- One stored render can be exported with several models, each to its own PNG, from the same tiles.

### Viewport
The viewport is the region of the complex plane being looked at. **It is the single source for both the preview and the
final image:** zooming and panning change it, and the final render calculates exactly that region.

- Stored as a center (two doubles) and a height in complex units. The width follows from the aspect ratio. Pixels are
  square, and units per pixel come from the height and the pixel height of whatever is being rendered.
- The aspect ratio is either **match window** (default) or that of the chosen output size **(call)**. With a fixed
  output size, the preview fits the whole viewport in the window and dims everything outside it, so the frame you see is
  the frame you get. The dimmed part is calculated too, so the surroundings stay visible.
- Resizing the window keeps the center and height.
- The viewport is part of the scene and of undo.
- Samples are taken at pixel centers. **Imaginary values increase upwards** (the old project had them flipped).
- Coordinates are computed from the full-image pixel index, never accumulated, so tiles join exactly.
- Zooming stops, with a message, when neighbouring pixels are no longer safely distinct in `double` precision. If a larger
  window or more samples put the current viewport beyond that, it stays as it is, with the message.
- Heights are limited to 1e-100 to 1e9 and centers to 1e9, so that no calculation leaves the range of a `double`.

### Scheduling
- One worker per logical processor for the preview. Work is ordered from the center outwards **(call)**.
- Each change starts a new preview generation and cancels the refinement of the previous one. Late results are discarded.
  A reduced-resolution pass that is already running is finished and shown before the newest change is calculated;
  otherwise continuous input would never show anything. If it is unexpectedly slow, it is given up for newer input: after
  250 ms, or at the lowest resolution after 1 second, doubling each time until something has been shown.
- Kernels check for cancellation at least once per row.
- No calculation runs on the JavaFX thread.
- An export uses its own low-priority workers, one fewer than the processor count, so exploring remains possible **(call)**.
- A tile that fails marks the whole render as failed and is reported.
- A request whose limit of steps per sample is at most half of the previous one replaces a running pass at once, and what
  was learned about slow passes is forgotten.

### Preview and final quality
The same viewport and fractal parameters are rendered with two separate sets of quality settings, both in the sidebar:

| Setting | Preview default | Final default |
|---|---|---|
| Iteration limit | 100 | 500 |
| Supersampling (1x1 to 4x4 samples per pixel) | 1 | 2 |
| Size | the window | the chosen output size |

- The preview defaults are proposals **(call)**, to be adjusted after measuring.
- Epsilon is shared, because it changes the iteration count of every pixel, not only of slow ones.
- With fewer iterations, slow pixels show as unconverged in the preview although the final render resolves them. A
  **preview at final quality** switch uses the final limit and supersampling in the preview, to check before exporting.
- **Colors must not depend on the iteration limit in use**, or the preview and the final image would differ
  everywhere. Where the old Smooth formula divides by the limit, the color model has its own constant instead, 500 by
  default.
- Supersampling works the same in both: calculate more samples, color each one, then average them. Recoloring also works
  on the stored samples.

### Preview refinement
1. During a drag, calculate at reduced resolution. The factor (1, 2, 4 or 8) adapts to measured speed, aiming at 33 ms
   per update including coloring. At factor 1, step 2 has nothing left to do.
2. When input pauses for about 150 ms, calculate at full resolution.
3. Then add the preview supersampling, if it is set above 1. It is reduced, with a note in the status bar, if one picture
   would need more than a quarter of the largest possible heap.


While panning and zooming, the previous image is moved or scaled as a placeholder. Preview channels stay in memory, so
recoloring needs no recalculation. Only those of the newest picture are kept. Because the passes at lower resolution
replace them before the next supersampling, there is never more than one supersampled picture in memory.

Painting always takes the newest channels and the newest colors, one painting at a time and never on the JavaFX thread.
Changes that arrive meanwhile are covered together by the next one. The root index of a picture refers to the roots it was
calculated with, whose current colors are found by the identity of the root. A color model that uses the parameters, such
as A, also gets those of the picture.

Targets **(call)**, for degree 8 or lower, A = 1, 1200x800, the default viewport and default preview quality on the
user's machine: at least 30 updates per second while dragging, and full resolution within 500 ms of pausing. The
calculation alone meets both; see [the results](../../benchmarks/newton-kernel.md).

## 5. Newton fractal

### Definition
For roots r_k, with repeated roots allowed:

    p(z) = product of (z - r_k)
    z_next = z - A * p(z) / p'(z)

A is complex. **A = 1 must cost nothing**: it has its own loop in which A does not appear. There are three loops, for
A = 1, real A and complex A, chosen once when the kernel is built.

### Evaluation
Work directly from the roots, on local `double` variables, with flat arrays for the root coordinates:

    s = sum over all roots of 1 / (z - r_k)
    p / p' = 1 / s

This needs no expanded coefficients, which are only for display. It was chosen by measurement over building p and p' as a
product and over Horner; see [the results](../../benchmarks/newton-kernel.md). Special loops for low degrees did not pay
off. The Java Vector API is out of scope while it is an incubator module.

Inner-loop rules: no allocation, no `pow`/`exp`/`log`/trigonometry, no square root for comparisons (compare squared
magnitudes), no interface calls.

### Stopping
- **Converged:** |p/p'| <= epsilon, *before* multiplying by A, so that a small A does not stop the loop early. A root
  is guaranteed to lie within degree * |p/p'| of z. Default epsilon is 1e-6, as in the old project.
- **Not converged:** the iteration limit is reached. Defaults are in section 4; the maximum is 65,535.
- **Undefined:** p' = 0 while p != 0, or z itself stops being finite. This must never be reported as converged.
- **Extreme values are not "undefined":** where the squares in the sum overflow or underflow although z is ordinary, the
  kernel switches to a slower form that is scaled to stay in range.

The nearest root is looked up once, after converging. The iteration count is the number of steps actually applied.

A simple root attracts nearby points only if |1 - A| < 1; a root of multiplicity m only if |1 - A/m| < 1. Outside that
range much of the image may never converge. That is a valid picture, not an error; the sidebar shows a hint.

### Channels: 15 bytes per pixel

| Channel | Type | Meaning |
|---|---|---|
| root | `byte` | Root index; -1 not converged, -2 undefined |
| iterations | `short`, unsigned | Steps applied |
| zRe, zIm | `float` | Final z |
| maxAbs | `float` | Largest abs(z) along the orbit, excluding the start point |

At most 64 roots **(call)**. Identical positions count as separate entries but share the lowest index, so a multiple
root has one color.

### Color models
The first version ships at least these three; more can follow at any time.
- **By root (default):** each root has its own color, editable in the sidebar, shaded by iterations and/or maxAbs. The
  shade is `x / (1 + x)` with `x = (value / middle) ^ contrast`. It depends on ratios, so fast and slow fractals both have
  visible shades with the same settings. Settings: what to shade by, strength, contrast, middle iterations, middle distance,
  and whether to even out A.
- **Evening out A (on by default):** near a root of multiplicity m, a step multiplies the distance to the root by
  q = |1 - A/m|, unless m = 1 and A = 1, where it squares it. So all samples need about ln(epsilon) / ln(q) iterations at the
  end, 15 for A = 0.5 and over 100 for A = 1.9, which would darken the whole picture. By root therefore subtracts how many
  more iterations the end takes than for a simple root with A = 1: from a quarter of the typical distance between roots to
  where the kernel stops, with each step squaring or multiplying by q, whichever is slower. The distance between roots makes
  it work for scenes of any size. For A far below 1, what is left is also scaled by sqrt(2|A|/m), because the way to
  the root takes more steps too. The result changes continuously with A, and nothing changes for simple roots with A = 1.
- **Classic Periodic** and **Classic Smooth:** hue from the angle of the final z, with the old formulas for saturation
  and brightness, including their adjustable constants. The hue is only one way to get colors, so "Colors from" can be set to
  the roots instead: then the hue is that of the root's color, and its saturation and value (as in HSV) are multiplied by those
  of the formula. Where the formula gives 1 and 1, the color of the root itself appears. With the angle, both also have a
  hue shift. Angles just below a full circle, and
  those of a z within 1e-4 of 0, count as 0; otherwise a root at 0 or on the positive real axis would flicker.
  This has two limits: different roots closer to 0 than 1e-4 have the same hue, and with a large epsilon the final z can be
  further than that from a root at 0, which then still flickers.
- **Grayscale:** the brightness of Classic Periodic without color, optionally inverted.
- Unconverged and undefined pixels each have a configurable color, black by default.

No roots: an empty dark canvas with a hint. One root: works normally.

## 6. Application

    +--------------------------------------------+----------------------+
    |                                            | v Roots (2 of 64)    |
    |                                            |  # 1.000 + 0.000i  x |
    |                                            |  # -0.500 + 0.866i x |
    |              fractal preview               |  [+ Add root]        |
    |                                            | v Factor A           |
    |        (o)            (o)                  |  re, im, drag pad    |
    |                                            | v Coloring           |
    |               (o)                          |  model, its settings |
    |                                            | > Viewport           |
    |                                            | > Preview quality    |
    |                                            | > Polynomial         |
    |                                            +----------------------+
    |                                            | > Final render: size |
    |                                            | [Export image...]    |
    |                                            | Rendering            |
    |                                            | [=====>       ]      |
    |                                            | 66 of 532 tiles      |
    |                                            | [Pause] [Cancel]     |
    +--------------------------------------------+----------------------+
    | cursor -0.21 + 0.43i   zoom 12x   full resolution, 84 ms          |
    +-------------------------------------------------------------------+

The sections of the sidebar fold, because together they are much longer than the window. The final render and the job panel
stay visible below them. The app remembers which sections are folded.

Mouse and keyboard mapping **(call)**:

| Action | Input |
|---|---|
| Add a root at the pointer | Double-click empty space |
| Move a root | Drag its handle |
| Delete a root | Select it and press Delete, or use the sidebar |
| Zoom at the pointer | Mouse wheel |
| Zoom to a rectangle | Drag over empty space, or with Shift also over a handle; grows to the viewport's aspect ratio |
| Pan | Drag with the middle mouse button |
| Undo / redo | Ctrl+Z / Ctrl+Y or Ctrl+Shift+Z; one drag, one burst of the wheel or the input in one field is one step |
| New / open / save / save as | Ctrl+N / Ctrl+O / Ctrl+S / Ctrl+Shift+S, also in a menu bar |
| Reset viewport | Home |
| Export image / open render | Ctrl+E / Ctrl+Shift+O |
| List of these inputs | F1 |

- Roots and A can be edited as numbers in the sidebar. A can also be dragged on a small pad, with live updates.
- The viewport can be typed as numbers, so an exact region can be set, copied or returned to. Zooming and panning update
  the fields.
- Root handles can be hidden, and are never part of an export.
- Undo covers roots with their colors, A, the viewport and the coloring **(call)**. While a field has input that was not confirmed, undo
  belongs to the field.
- Dragged and added roots are rounded to about a tenth of a screen pixel, to keep the numbers readable. Roots and A are
  limited to 1e9.
- A **scene** (fractal, parameters, viewport, preview and final quality, coloring) can be saved to and opened from a JSON file, so good finds are kept
  **(call)**.
- The window title shows the file name and a star for unsaved changes, which the app asks about before discarding them.
  Every fractal has a file of its own, see the [design for more fractals](2026-12-24-more-fractals-design.md).
  Moving the view is also a change. Exiting or starting anew does not ask if a scene that was never saved differs from the
  starting scene only in its viewport, quality or output size.
- Starting scene: the roots of z^3 - 1, with A = 1.

## 7. Export and stored renders

An export renders the current viewport (section 4) with the final quality settings. The user picks the output size and a
location. The size can be entered in pixels or as centimetres plus DPI, as in the old print presets. If its aspect ratio
differs from the current viewport, the center and height are kept, the width adjusts, and the preview shows the new frame
before anything is rendered. The export is a snapshot: exploring further does not change it.

A render is a directory:

    my-render/
      render.json     format version, fractal id, kernel version, calculation settings and their hash
      coloring.json   color settings; may change at any time
      tiles/          one file per finished tile
      images/         finished PNGs, one per exported color model or variation
      render.lock     empty; locked while a job works in the directory

### Tile files
- Tiles are 512x512 samples, smaller at the edges.
- Fixed little-endian layout: magic, format version, settings hash, tile position and size, channel count; then for each
  channel its type, compressed length, CRC-32, and data compressed with Deflate.
- Before compression, the bytes of larger types are transposed (all lowest bytes first) and replaced by their differences,
  which saves 40%; see [the results](../../benchmarks/export.md).
- Named `column-row.tile`, counted in tiles.
- Written to a temporary file in the same directory, then renamed atomically. An interrupted write never leaves a file
  that looks finished. Tiles are not forced to the disk, because the checksums show damage after a power failure; the other
  files are. Renaming is retried for 2 seconds, because virus scanners hold on to new files.

### Resuming
- Existing tiles are accepted only if their header, hash and checksums are valid. Others are recalculated.
- The hash covers everything that affects calculated values: fractal id, kernel version, parameters, iteration limit, viewport, dimensions,
  supersampling and tile size. A mismatch is reported and never silently reused or overwritten.
- The hash is SHA-256 over the values, not over the text of the file. DPI is not part of it.
- Opening a render only looks at headers and file lengths. The checksums are verified when a tile is used: when continuing,
  and when exporting. A damaged tile then no longer counts as finished, and continuing calculates it again.
- A new render is only started where none of its names are taken; other files in the directory are left alone.
- Continuing first checks the stored tiles as a step of its own, whose time does not count for the estimate of the rest.
- One job at a time works in a directory, across processes.
- The lock and the images are inside the directory, so a render in a write-protected one can be opened and its scene loaded,
  but not continued or exported. The app says so and suggests to copy it.
- Color settings are not in the hash.
- Pause, cancel, closing the app or a crash lose only unfinished tiles. Reopening the directory offers to continue.

### In the app
- **The export dialog edits the scene's own size, final quality and colors.** They are the values in the sidebar, so closing the
  dialog keeps them, and undo treats them as anywhere else. While it is open, the preview shows the frame of the image. It
  does not block the window, so the view can still be changed.
- Start is offered only when the disk has answered for the current input. The dialog never leaves the screen; its content scrolls
  if necessary, but not its buttons.
- The size can be chosen from common resolutions, in the dialog and in the sidebar. The first is that of the screen in real
  pixels. The box always shows what the size is now, or "Custom". The height of the view is kept, with one scale for both
  directions, so another shape shows more or less at the sides.
- Every render gets a folder of its own below a chosen one, which is `Unreal Fractals` in the pictures of the user at first. Its
  name is suggested from the name of the scene and the date. If the render to be made already exists there, or was the last one
  made or opened, its folder is suggested instead, and the button says "Continue rendering" or "Write image".
- The app is stricter than `core`: it only starts a render in a new or empty folder. Names that Windows reserves are refused.
- The DPI of an image can differ from those the render was started with, because they do not affect the calculation.
- The job panel in the sidebar shows the only job there can be. Calculating can be paused; the image is written right
  afterwards. It never replaces another one, but gets a number. Damaged tiles that are found then can be repaired from there.
- "Open render" lists the renders of a folder with their state. One can be continued, exported in other colors, or loaded as
  a scene.
- Closing the app during a job asks, stops it and waits until the current tiles are given up. A paused job does not ask.
- Folders, window size, folded sections and export settings are kept in `Unreal Fractals/settings.json` in the folder for
  application data of the user (`%APPDATA%`, or `unreal-fractals` in `$XDG_CONFIG_HOME` or `~/.config`). Whatever cannot be read there has its default.
- Until version 1.2 the app was called "Fractal Explorer". Its folders for settings and renders stay in use where they exist,
  and scenes and renders still have that name inside, so that every version can tell what they are.

### Choosing colors
A popup of our own replaces the `ColorPicker` of JavaFX, whose window for custom colors has no hue circle. It has a palette,
a hue ring around a square of shades, and fields for the hex, RGB and HSB values, because not everybody can tell colors
apart by eye. Changes take effect at once; a drag is one step for undo.

### Windows app
`gradlew :app:appImage` makes a folder with `Unreal Fractals.exe` and its own Java runtime, using `jpackage`. There is no
installer, and the file is not signed. The icon is drawn by the kernel and coloring of the app from two scenes in
`app/src/icon`: one for large sizes, and one with fewer details for 16 to 32 pixels.

### Image output
- The PNG is written **only when every tile is present**, to a temporary file and then renamed.
- Coloring and writing work in horizontal bands, so memory use depends on image width, not area. A band consists of blocks
  of whole tiles that are also whole pixels: 3x3 tiles for 3x3 samples, otherwise one.
- The PNG is streamed by a small encoder in `core`, since the usual `ImageIO` route needs the whole image in memory.
  It records DPI when given.
- Samples are colored first, then averaged over each output pixel in linear light **(call)**.
- Recoloring an existing render writes a new PNG without recalculating. `core` replaces an existing one only when told to.

The export dialog estimates disk use. For scale, 60x40 cm at 300 DPI is 7087x4724 pixels. With 2x supersampling that is
about 134 million samples, or 2.0 GB before compression at 15 bytes each. The old format needed 38 bytes each.

## 8. Testing

- **Math:** compare kernels with a slow, simple reference implementation, including clustered, repeated and distant
  roots, points exactly on a root, and points where p' = 0. Include high-degree orbits that
  pass far from the origin. All three A loops must agree where their inputs overlap.
- **Engine:** results do not depend on tile order or thread count; cancellation is prompt; late results are discarded.
  Use a trivial test fractal, which also proves that the engine does not depend on Newton.
- **Storage:** round trip, truncated and corrupted tiles, changed settings, and resuming after an interruption.
- **Export:** a PNG read back through `ImageIO` matches the expected pixels; no PNG appears for an incomplete render.
- **Performance:** JMH benchmarks for kernels and coloring. They are run by hand and do not gate the build.
- **GUI:** keep view-model logic (coordinates, undo, scene files) testable without a window. Check the rest by hand.

## 9. Existing code

`Complex`, `ComplexMath`, the polynomial classes and `NewtonsMethod` are prototypes. The kernel replaces
`NewtonsMethod` and `NewtonPixel`. Keep only what display and tests need, and fix it there: polynomial formatting
currently drops a constant term of 1, prints `z0` for a root at 0, and writes `+-`. (Done in task 5, see `MathText`.) `RealPolynomial` can be removed.

## 10. Left to the builder

Class and method names, JavaFX layout and styling, JSON field names, the size of coarse preview passes, tile scheduling
details, and everything not stated above, as long as the goals and anti-goals hold.

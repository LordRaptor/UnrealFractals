# Roadmap

Large tasks, meant to be done in separate sessions. Whoever picks one up reads the
[design](superpowers/specs/2026-12-23-fractal-explorer-design.md), breaks the task down further, and gets that plan
reviewed before building. The design wins if the two disagree; if the design turns out to be wrong, update it first.

Each task ends with a passing build, tests for what it added, and its status updated here.

| # | Task | Depends on | Status |
|---|---|---|---|
| 1 | Project setup | - | Done |
| 2 | Newton kernel and benchmarks | 1 | Done |
| 3 | Render engine | 1 | Done |
| 4 | Explorer: preview and navigation | 2, 3 | Done |
| 5 | Explorer: roots, A and sidebar | 4 | Done |
| 6 | Coloring | 4 | Done |
| 7 | Stored, resumable renders | 2, 3 | Done |
| 8 | Image export | 6, 7 | Done |
| 9 | Export in the app | 5, 8 | Done |

Tasks 2 and 3 are independent of each other, as are 5, 6 and 7. **After task 5 the app is already usable for
exploring.** With task 9 the first version is complete.

## 1. Project setup
**Scope:** `core` and `app` subprojects, the versions in design section 3, committed Gradle wrapper, removal of unused
dependencies, existing code and tests moved to `core`, benchmark setup, an empty JavaFX window, README, GitHub Actions CI.
**Done when:** a fresh clone builds and tests with `gradlew build`, `gradlew :app:run` opens a window, and CI passes
on GitHub.

## 2. Newton kernel and benchmarks
**Scope:** design section 5 except coloring: three A loops, stopping rules, channels, a reference implementation for
tests, and JMH comparison of the evaluation methods.
**Agree first with task 3:** the kernel and tile interfaces. Whichever task starts first defines them.
**Done when:** accuracy tests pass, the evaluation method is chosen from recorded measurements, and those are compared
with the preview targets. If the targets look out of reach, stop and discuss before task 4.

## 3. Render engine
**Scope:** design section 4 without any GUI: viewport, tiles, channels, workers, cancellation, generations, coarse to
fine passes, failure reporting. Uses a trivial test fractal.
**Done when:** the engine tests in design section 8 pass and nothing in the engine refers to Newton.

## 4. Explorer: preview and navigation
**Scope:** live preview of a fixed Newton scene with one simple coloring; wheel zoom, rectangle zoom, pan, reset, numeric
viewport fields, fixed or window aspect ratio, window resizing, status bar, zoom limit, preview quality settings including
supersampling.
**Done when:** navigation stays responsive during calculation, and measured speed is recorded against the targets.

## 5. Explorer: roots, A and sidebar
**Scope:** add, drag, select and delete roots; numeric editing; the polynomial display; A controls and hint; epsilon; final quality settings and the preview-at-final-quality switch;
undo and redo; saving and opening scenes.
**Done when:** a fractal can be designed, saved and reopened with an identical result.

## 6. Coloring
**Scope:** the color model registry and selector, settings controls generated from each model's description, the By root,
Classic Periodic and Classic Smooth models, and recoloring from channels in memory.
**Shared with task 5:** root colors appear in the root list and in scene files. Whichever task finishes second connects
them. Done: the app gives the colors of the root list to every model that has a `PartColorsSetting`.
**For tasks 7 and 8:** `Coloring` holds the chosen model and the settings of all models. `DescriptionJson` writes and reads
it, for `coloring.json` as well as for scenes. `coloring.withModel(m).createColoring()` gives the `TileColoring` of any
model, so one render can be exported with several.
**Done when:** changing a color setting updates the preview without recalculating, and a new model can be added as
one registered class.

## 7. Stored, resumable renders
**Scope:** render directory, tile format, settings hash, validation, atomic writes, pause and resume. No GUI.
**Done when:** a render killed part-way resumes to the same data as an uninterrupted one, and the damaged-tile and
changed-settings tests pass.

## 8. Image export
**Scope:** streaming PNG encoder, band-wise coloring and downsampling, DPI, exporting a stored render
with one or more color models. No GUI.
**Done when:** a print-size render exports with memory use that does not grow with image height.

## 9. Export in the app
**Scope:** export dialog with size, cm/DPI, viewport frame and disk estimate; progress, pause and cancel; opening
existing renders to continue or recolor; packaging the app as a Windows application image.
**Done when:** the whole path works from exploring to a finished PNG, including closing the app mid-export and
continuing later.

## More fractals
See the [design](superpowers/specs/2026-12-24-more-fractals-design.md), which also says when each step is done.

10. Random roots. Done.
11. Preparation: a shared app, and a module for each fractal. Done.
12. Mandelbrot, the fractal chooser and the Palette color model. Done.
13. Julia sets, linked to a map. Done.
14. Nova, both sides. Done.
15. Map of a root. Done.

## Arranging roots
See the [design](superpowers/specs/2026-12-25-arranging-roots-design.md).

16. Arrange roots: circle, rings, line, grid and spiral, as a one-time action. Done.
17. Roots in polar coordinates. Done.
18. Grid while dragging a root, with snapping. Done.

## Unsaved scenes
19. Marks for the fractals with unsaved changes, and one question for all when the app closes. Done.
20. A button that copies roots and A between Newton and Nova, instead of taking them along. Done.

## Later, not planned
- Path of a point: its steps as connected dots
- Burning Ship and higher powers of z
- Low-degree or Vector API kernels, GPU preview, deeper zoom
- Smooth (fractional) Newton iterations as an extra channel

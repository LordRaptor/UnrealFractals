# Preview measurements

Measured on 2026-12-23: Intel Core i7-7700 (4 cores, 8 threads, 3.6 GHz), NVIDIA GeForce RTX 3080 Ti, 1920x1080 display
at 144 Hz, Windows 10, JavaFX 25.0.5. Roots of 1, A = 1, default view and preview quality. Reproduce with
`gradlew :app:previewSpeed`, which takes about a minute and a half; add `-PuiScale=1.5` to imitate a display that Windows scales to
150%.

The tool opens the real window and pans a little before every screen update, as a drag does. Every change calculates the
whole picture again, just as moving a root will. All times include coloring and the transfer to JavaFX. **Latency** is
from the change until JavaFX starts drawing the picture that shows it; the graphics card and the screen come on top.

The desktop was in normal use, and results vary by 10 to 20% between runs.

## Results

| | Degree 3 | Degree 8 |
|---|---|---|
| **1200x800 pixels** | | |
| New pictures per second while dragging | 86 | 101 |
| Resolution while dragging | 1/2 | 1/4 |
| Calculating and coloring, median / 95% below | 8.4 / 11 ms | 7.6 / 9.4 ms |
| Latency, median / 95% below | 16 / 25 ms | 15 / 21 ms |
| Full resolution after the last change, median / longest of 5 | 190 / 192 ms | 255 / 270 ms |
| **1800x1200 pixels (150% scaling)** | | |
| New pictures per second while dragging | 47 | 55 |
| Resolution while dragging | 1/2 | 1/4, at times 1/8 |
| Latency, median / 95% below | 32 / 47 ms | 27 / 42 ms |
| Full resolution after the last change, median / longest of 5 | 225 / 236 ms | 471 / 544 ms |

The time to full resolution includes the 150 ms pause before refining.

| Target from the design, for 1200x800 and degree 8 or lower | Result |
|---|---|
| At least 30 updates per second while dragging | Met, about 90 |
| Full resolution within 500 ms of pausing | Met, about 260 ms at degree 8 |

At 1800x1200 the targets do not apply, but only the slowest pauses at degree 8 miss them.

## Tuning

- **Margin before raising the resolution: 0.65 of the 33 ms target**, was 0.8. With 0.8, degree 8 switched between 1/4 and
  1/2 up to eight times in four seconds, which is visible as flickering sharpness and raised the 95% latency to 30 to 50 ms.
  With 0.65 it stayed at 1/4 in both runs.
- **Preview tiles: 32 pixels**, unchanged. 64 pixels gave slightly more pictures (92 per second) in a single run, within
  the variation between runs. 16 pixels gave no gain at degree 3 and more switching at degree 8.
- **First resolution: 1/4**, unchanged. It is the one that degree 8 settles on, and degree 3 moves on after one picture.

## Later measurements

Measured again on the same day, after root handles, sidebar and undo were added, with the picture and with one root being
dragged at 1200x800:

| | Degree 3, picture | Degree 3, root | Degree 8, picture | Degree 8, root |
|---|---|---|---|---|
| New pictures per second | 90 | 85 | 102 | 45 |
| Resolution while dragging | 1/2 | 1/2 | 1/4 | 1/2 |
| Latency, median / 95% below | 16 / 24 ms | 14 / 24 ms | 14 / 20 ms | 35 / 49 ms |
| Full resolution after the last change, median | 191 ms | 188 ms | 256 ms | 238 ms |

Dragging the picture is as fast as before. At degree 8 the root happened to be dragged at the better of two resolutions that
both meet the target, so its pictures are fewer but sharper. With 64 roots there are about 27 pictures per second at 1/8.

Measured once more on the same day, after color models and recoloring were added: 89 and 85 pictures per second at degree 3
with the picture and a root, 117 and 44 at degree 8, and full resolution after 188, 190, 257 and 230 ms. Nothing became
slower beyond the variation between runs. For dragging a color setting, see [coloring](coloring.md).

On 2026-12-24, after the export was added to the app, once more at 1200x800. The last two columns are while a final render of
20,000x14,000 pixels at 2x2 samples ran in the background:

| | Degree 3, picture | Degree 3, root | Degree 8, picture | Degree 8, root | Degree 3, picture, rendering | Degree 3, root, rendering |
|---|---|---|---|---|---|---|
| New pictures per second | 70 | 82 | 97 | 104 | 85 | 75 |
| Resolution while dragging | 1/2 | 1/2 | 1/4 | 1/4 | 1/2 | 1/2 |
| Latency, median / 95% below | 23 / 40 ms | 20 / 28 ms | 17 / 24 ms | 15 / 24 ms | 20 / 28 ms | 23 / 38 ms |
| Full resolution after the last change, median | 187 ms | 191 ms | 281 ms | 244 ms | not measured | not measured |

Exploring is about as fluid during a render as without one, far above the target of 30 pictures per second. A few pictures took
up to 0.2 seconds. The low priority of the render works so well that it hardly advances while something is dragged: it finished
18 and 20 tiles in 4 seconds. The priorities and the number of threads
stay as they are.

On 2026-12-24, after the Julia sets were added, at 1200x800 and on a busy computer. The point c went around the disc left of the heart shape, from spirals to large areas inside:

| | Mandelbrot, picture | Mandelbrot, c, small picture | Julia, c on the small map | Degree 3, root |
|---|---|---|---|---|
| New pictures per second | 61 | 75 | 64 | 82 |
| Resolution while dragging | 1 | mostly 1 | 1, at times 1/2 | 1/2 |
| Latency, median / 95% below | 29 / 39 ms | 8 / 22 ms | 27 / 45 ms | 17 / 26 ms |
| Full resolution after the last change, median | 30 ms | 13 ms | 29 ms | 185 ms |

Dragging c is as direct as dragging a root, and at full resolution most of the time. On the map only the small picture is calculated, by two threads
at low priority, and on the Julia side only the large one.

On 2026-12-24, after Nova was added, at 1200x800, with `-Ponly=nova`. The point c went around the largest black disc of the map:

| | Map, picture | Map, c, small picture | Picture, c on the small map | Picture, a root |
|---|---|---|---|---|
| New pictures per second | 77 | 77 | 83 | 59 |
| Resolution while dragging | 1/4 | 1/2 | 1/4 and 1/8 | 1/4, at times 1/8 |
| Latency, median / 95% below | 23 / 30 ms | 22 / 34 ms | 22 / 34 ms | 29 / 48 ms |
| Full resolution after the last change, median / longest of 5 | 330 / 374 ms | 224 / 225 ms | 458 / 545 ms | 408 / 534 ms |

All are far above 30 pictures per second. While a root is dragged, the large picture and the small map are both calculated.

On 2026-12-25, after the map of a root was added, at 1200x800, with `-Ponly=newton-map`. The root went around the black areas at about 2.05:

| | Degree 3, map | Degree 3, root, small picture | Degree 8, map | Degree 8, root, small picture |
|---|---|---|---|---|
| New pictures per second | 95 | 92 | 56 | 89 |
| Resolution while dragging | 1/2 | 1 | 1/2 | 1 |
| Latency, median / 95% below | 19 / 27 ms | 11 / 16 ms | 31 / 42 ms | 23 / 30 ms |
| Full resolution after the last change, median / longest of 5 | 188 / 195 ms | 12 / 15 ms | 223 / 229 ms | 24 / 33 ms |

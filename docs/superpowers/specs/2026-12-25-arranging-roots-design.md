# Arranging roots

Status: approved on 2026-12-25, all three steps are done. Extends the [first design](2026-12-23-fractal-explorer-design.md) and
[more fractals](2026-12-24-more-fractals-design.md). Decisions marked **(call)** were made by Claude and are open to change.

## 1. Intent

Placing roots evenly on a circle with fields for the real and imaginary part is tedious. It should take a few seconds, for a
circle and for other patterns, and single roots should be easy to place exactly.

**Goals:** three small features, each released on its own, for every fractal with roots (Newton and Nova).

**Not goals:** a lasting group of roots that stays a pattern. Arranging is a one-time action; afterwards every root is independent.
The file format does not change.

**Considered:** a lasting group (more rules for editing, saving and undo, for little use), and a dialog (hides the picture that
changes). Chosen: a panel in the sidebar with a live result.

## 2. Step 1: Arrange roots

The button **Arrange roots...** below the root list opens a panel in the same place:

```
Pattern   [Circle      v]
Roots     (•) all 8   ( ) new: [ 6 ]
Center    [ 0 ] + [ 0 ] i
Radius    [ 1 ]
First angle [ 0 ] °
          [Cancel]   [Apply]
```

| Pattern | Fields besides the center | Places |
|---|---|---|
| Circle | radius, first angle | same angle between neighbors, counterclockwise |
| Rings | outer radius, rings, first angle | radii in equal steps, roots per ring in proportion to its radius, at least one **(call)** |
| Line | length, angle | same distances, both ends included; a single root is in the center |
| Grid | distance, columns, angle | row by row, an incomplete last row is centered **(call)** |
| Spiral | outer radius, turns, first angle | from the center outwards, same distances along the spiral **(call)** |

- **All** moves the existing roots into the pattern, in the order of the list. They keep their colors. **New** adds roots and
  leaves the others alone, so patterns can be combined. Without any roots, only New is possible.
- The picture, the handles and the list show the result live. It is only a trial: **Apply** makes it one step for undo, **Cancel**
  and Escape drop it.
- Zooming, panning and coloring go on as usual during the trial, and Cancel does not take them back.
- Undo during a trial is the same as Cancel. **(call)**
- Anything else that changes or needs the scene (editing a root or A, another fractal or side, new, open, save, export, closing) first
  applies the trial, so what is seen is what is used. **(call)**
- A refused value, for example too many roots, is marked and explained as in all other fields. The last valid result stays.
- The fields show 0 and not 6.1e-17. Positions are only corrected by the tiny error of the calculation, not rounded further: otherwise the
  polynomial of 3 roots on a circle would not be z³ − 1.
- The panel starts with what was last used while the app is open **(call)**, but always with *all* if there are roots: *new* ones would be exactly
  on those that were added the last time.
- Folding the section of the roots applies the trial and closes the panel, because undo would cancel something that is out of sight.

Decided while building it, all **(call)**:

- With fewer roots than rings, there are only as many rings as roots. The outer radius stays.
- The color of a root belongs to the root, so changing it applies the trial. The color model and its settings do not.
- Zooming the small map and choosing the root that a map is about only change the view, so they do not end the trial.
- Redo is not possible during a trial, but again after Cancel.
- Escape first closes an open menu, ends a zoom rectangle, or ends input in a field outside the panel.
- Newton and Nova each remember their own last values.
- A size that does not fit any more when the panel opens, because there are more roots now, starts again with the first values.

## 3. Step 2: polar coordinates

A switch above the root list, `re + im i` or `distance ∠ angle°`, changes how positions are shown and typed. The center is 0. It
belongs to the settings of the user and not to the scene **(call)**. Changing only the display never changes a position. The angle
of a root at 0 is shown as 0, and typing one is remembered until the distance is typed **(call)**.

Decided while building it, all **(call)**:

- Angles are shown above −180° and up to 180°. Any angle can be typed, and is shown in this range after leaving the field. A negative
  distance is refused like any other invalid value, and so is −0, the beginning of −0.5.
- As few digits are shown as lead back to the position within the error of the calculation: 1 ∠ 45°, and not 0.9999999999999999. A real
  difference shows as more digits.
- Typing one of the two numbers keeps the other exactly. Typing the old number again gives exactly the old position, so there is nothing to
  undo.
- Typing the distance and the angle that another root shows gives exactly the position of that root, so that a multiple root can be made by
  typing. Otherwise the two could differ in the last digit, which nobody can see. Only the root's own old numbers come before that.
- An angle typed at 0 is not part of the scene, so it is no step for undo and is not saved. It is forgotten with a new or an opened scene.
- Tooltips of the fields say the whole position in both notations, because long numbers do not fit.
- The menus *Map of* and *Map starts at* follow the switch, because they are read together with the list. The status bar stays at re + im i, as
  the pointer next to it, and so do c, A, the start of the map and the center in the panel for arranging.

## 4. Step 3: grid while dragging

- On every drag of a root, a faint coordinate grid appears over the picture. It disappears when the root is let go.
- It fits the switch of step 2: circles and rays for polar, squares for re/im. The distance between lines is 1, 2 or 5 times a power of
  ten, so that they stay readable at every zoom. Rays are 15° apart near 0, and finer when zoomed in away
  from it (decided by the user on 2026-12-25; at first they were always 15° apart).
- Lines are visible on light and dark pictures without relying on a color.
- Holding **Shift** during the drag snaps the root to the nearest crossing. Pressing Shift before the drag still draws a zoom
  rectangle, also on top of a handle.
- A small label beside the root says its exact position, in the chosen notation.
- The grid is never part of an export.

Decided while building it, all **(call)**:

- The grid appears with the first real movement of a root in the large picture, also on the map of a root. A click, an unsteady press, dragging
  c, the small pictures, the zoom rectangle and panning have none. It disappears with the drag, whatever ends that.
- Lines are 40 to 100 points apart. They are light with a thin dark edge on both sides, all half transparent. The two axes are stronger.
- Close to 0, every second ray and then all but the axes are left out. All are there from the first circle on.
- Shift snaps to the nearest crossing **in sight**, so the root never jumps out of the picture. 0 is a crossing, too. There is
  always one in sight, unless the picture is hardly larger than a cell of the grid. Then Shift does nothing.
- Finer rays are 5°, 2°, 1°, 0.5° and so on apart. The finest are chosen that are at least 40 points apart in the middle of the picture, like the
  circles, and at least 20 points at the place closest to 0. The first makes the cells about square, and the second keeps rays from
  crowding at the side towards 0. So they stay 15° apart until 0 is about 230 points outside the picture.
- Shift has an effect at once when it is pressed or released, without moving the mouse. Letting go of Shift before the mouse button puts the
  root back at the pointer.
- If the view changes while Shift holds the root on a crossing, for example with the mouse wheel, the root moves to the nearest crossing of the
  new grid.
- When the window loses the focus, the drag goes on, because the button can still be down. But then neither Shift nor a change of the view
  moves the root until the mouse moves, which also shows whether the button was released meanwhile.
- In polar notation, a crossing with the same numbers as another root is exactly the position of that root, as when typing. The same is
  true for the place where the drag began.
- The label has as many digits as make a difference at this zoom. On a crossing it has all, which are few.
- A crossing outside the allowed range is refused, and the root stays where it was.

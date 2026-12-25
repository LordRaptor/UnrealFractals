# More fractals: Mandelbrot, Julia and Nova

Status: approved on 2026-12-24, corrected after a review against the code. Extends the [first design](2026-12-23-fractal-explorer-design.md). Decisions marked **(call)**
were made by Claude and are open to change.

## 1. Intent

The app explores Newton fractals. It should also explore others, starting with Mandelbrot, Julia sets and Nova. The idea for
the app came from [a video by 3Blue1Brown](https://www.youtube.com/watch?v=LqbZpur38nw), whose point is that these are one
family: the same kind of process, looked at in different ways. The app should let people *see and drag* that connection.

**Goals**
- Four separate features on top of one preparation step, each useful and released on its own.
- Moving between a map and the pictures it leads to is as direct as dragging a root is today.
- A new formula later means a kernel, its parameters, its color models and its controls, and no change to anything shared.

**Not goals:** deeper zoom than `double` allows (about 10^13), GPU, combining formulas freely at run time, a formula editor.

**This would be a failure:** Newton becomes slower or more complicated to use; existing scenes or renders no longer open.

## 2. The family

Every picture repeats one step and asks what happens to the point. Two properties sort them:

| | **Picture:** the pixel is the start value | **Map:** the pixel is a parameter |
|---|---|---|
| **Escape time:** does it run away, and how fast? | Julia set | Mandelbrot set |
| **Convergence:** where does it settle, and how fast? | Newton, Nova | Nova map, map of a root |

- The **column** decides how it is explored. Each point of a map *is* a picture, so the two sides are linked.
- The **row** decides which color models fit.

| Fractal | Step | Picture | Map |
|---|---|---|---|
| Mandelbrot / Julia | z² + c | c fixed | pixel = c, starts at 0 |
| Newton | z − A·p(z)/p'(z) | roots and A fixed | pixel = one chosen root, starts at the average of all roots |
| Nova | z − A·p(z)/p'(z) + c | roots, A and c fixed | pixel = c, starts at a critical point |

The **map of a root** is the "hidden Mandelbrot" of the video: fix two roots at −1 and 1, let the pixel be the third, and
black regions shaped like the Mandelbrot set appear where Newton's method never settles, for example around 2.95i.

## 3. What it looks like

All pictures are mockups with really calculated fractals. Details may change while building.

### Mandelbrot
![Mandelbrot with the marked point c and a small Julia set](mockups/mandelbrot.png)

The marker c can be dragged; the small picture follows. Double-clicking the picture puts c there and opens its Julia set.

### Julia
![A Julia set with a small Mandelbrot map](mockups/julia.png)

The other side of the same scene. Dragging on the small map changes c, and the large picture follows live. The map can be zoomed
with the wheel, because the interesting values lie on the edge of the set.

As built in step 3:
- A click without moving opens the small picture on both sides, so a click on the small map does not move c; dragging does.
- The wheel only zooms the small map if the mouse was moved over it since the sidebar last scrolled. Otherwise it scrolls the sidebar, whose scrolling would stop at the map if not.
- The small map shows the same part as the map when it was left, and zooming it changes that. So c can be placed as precisely as wanted. A small Julia set is always shown as a whole.
- The handle also has four lines, like a target, to recognize it without colors. Its text appears while the pointer is over it. The status bar shows c.
- A menu has six well-known values of c. The first is also what a new scene starts with.
- Colors are shared by both sides, view and quality are not. Quality is not covered by undo, as everywhere, but comes back with its side.
- In an untitled scene, moving c counts as work on both sides, as does a tenfold zoom or another iteration limit on either. Changing the side alone does not.

### Nova
![The map of c of a Nova fractal](mockups/nova.png)

Has the roots and A of Newton, and c. Changing from Newton to Nova and back keeps roots, their colors and A, but never replaces other work. With c = 0 the
picture is the Newton fractal.

As built in step 4:
- A new scene has the roots of z³ − 1, A = 1 and c = −0.46 + 0.03i, inside the largest black disc of the map. The start view of the map is center −0.35 and height 2, that of the picture center 1 and
  height 5. A menu has six interesting values of c for these roots.
- Roots, colors and A go along when the user changes directly between Newton and Nova; epsilon does not, because it is about the length of a step here. They only go along if the other fractal has nothing of its own:
  it has no file and no changes that are worth a question, or its roots, colors and A are still those that were last passed between the two. Otherwise each stays as it was left.
- What was last passed is forgotten whenever a scene is loaded: with **New scene**, a file or a render. It belongs to the steps of undo, so that after undo a fractal never seems to have only a copy of what is its own.
- If the other fractal has a file, its scene counts as changed by what went along. In a scene without a file, what only went along is not worth a question, because it is still where it came from. Undoing the change of the fractal also undoes what went along.
- The map keeps its start if that root is still the same one, also if it was moved, and otherwise starts at the first root. Ids of deleted roots are not used again.
- The rows of the list of roots are numbered. The menu **Map starts at** names a root by this number, its position and the code of its color.
- c also has a handle in the picture, next to those of the roots. The nearest handle is grabbed; at the same place it is c, unless the root is selected in the list.
- The start of the map is chosen under **Map starts at**, in the section of c. The hint says where the critical point is if A is not 1, or that there is none.
- **Factor A** and **Polynomial** are folded at first, because the section of c needs the space.

### Newton: map of a root
![Every point is a position of the third root](mockups/newton-map.png)

The highlighted root is the one that varies. Selecting another one changes that, and it is saved with the scene. Double-clicking puts it there and opens the Newton fractal. The inset only shows here
what zooming in finds; it is not part of the window.

As built in step 5:

- The app still starts with the Newton fractal. At first the map is about the first root, which files leave out. Opening the map from the Newton fractal shows that of the selected root, and so does the small map. Dragging or zooming the small map stores which root that is, in the same step.
- On the map there always is a selected root. If it is deleted, the map is about the first one; undo brings it back. Adding a root, dragging another one, or using its fields and buttons in the list does not
  change which root it is, so that a root can be typed while watching the map of another one. A click on a handle, on the number or a free part of a row, or the choice **Map of** does, as a step for undo.
- A file with only the map does not say where its root is. It is then at the average of the others; as long as there is one already, 1 is added to the imaginary part. This must never change.
- All roots have handles on the map, because its plane is also theirs. Dragging the selected one only changes the small picture; dragging another one changes the map.
- The section with the small Newton fractal comes after the roots. On the other side, **Map of root n** comes after **Factor A** and is folded at first, so that little changes for whoever only
  uses Newton fractals. The small Newton fractal is around the average of the roots, where the map begins: its middle belongs to the same root as the place of the root on the map. The brightness is only exactly the same if A = 1 and no two roots are at the same place.
- The status bar names the root by its number and position. With fewer than three roots, the picture and the sidebar say what is missing, and a double-click adds a root.
- For every fractal, the status bar says what the picture shows under the pointer, such as "ends at root 3  #55FF55", "never settles", "120 iterations" or "inside", because colors alone are not enough for everybody.
  It is read from the values of the picture on the screen (`LivePreview.sampleAt`, `FractalContent.describe`), so it costs no calculation. A message takes the place of the render state. The handle under the pointer shows the number of its root.

### Random roots
**Add random** next to **Add root** adds the given number of roots at random places in the visible picture. **(calls)** They
keep the same distance from other roots as **Add root** does while there is space, get the next unused default colors, and are one step for undo.
If fewer than that number fit into the limit of 64, the rest is left out and the status bar says so. Exists for Newton and Nova.

## 4. Behavior

- **Fractal** is the first section of the sidebar: which one, and below it which side. It appears with the second fractal.
- The sections below belong to the fractal. **Viewport**, **Preview quality**, **Final render** and the export stay the same for all.
- Every fractal, and each side of it, keeps its own viewport while the app is open **(call)**. *Reset view* goes to the start view of
  that side, for example center −0.6 and height 2.7 for Mandelbrot.
- While the app is open, every fractal remembers everything when another one is chosen: roots, c, coloring and view. A scene file contains only the current
  fractal, with both sides **(call)**. The question about unsaved changes also appears if only another fractal was changed.
  As built: each fractal has a file of its own, so Ctrl+S never replaces the scene of another one. Saving to the file of another fractal is refused. Closing the app asks for every changed fractal and shows
  it first; a new scene, or opening one or a render, follows the same rule but asks only about what would be lost, and only forgets the undo steps of the fractal that it replaces. Whether a mere change of the view in an untitled
  scene is worth a question is decided by the module: never for the Newton fractal, but for Mandelbrot and the map of a root from a tenfold zoom on or with another iteration limit, because there the place is the work. Which root the map is about counts as a part of the view. A fractal that is opened for the first time takes over the aspect ratio and the output size;
  after that, these are remembered per fractal too. The settings of the user keep the quality of the final render for each fractal.
- Undo also covers changing the fractal, the side, c and epsilon **(call)**. Epsilon is new there, since step 1.
- *New scene* keeps the current fractal and resets it.
- The small picture can be folded away. It is calculated after the large one and never delays it. In a map it shows the picture of the
  marked point, in a picture the map.
- Keys, zooming, panning and the zoom rectangle work as today. Handles are roots, c, or both. The Nova map shows only c, because its plane is
  that of c and not of the roots; **Add root** and **Add random** place them in the view of the picture side there.

## 5. Calculation

**One kernel per formula, which can do both columns.** The start value and the parameter are set up per pixel, outside of the
inner loop, so there is no cost inside it.

- **z² + c:** escape radius 256, which makes smooth coloring exact enough. Stores the iterations and the final z. Points in the two large parts of the
  Mandelbrot set are recognized by a formula, and orbits that repeat are recognized while iterating; without both, black areas are the slowest part of
  the picture. A picture with these shortcuts must equal one without.
- **Newton picture:** the existing kernel, unchanged. Its three loops and stored renders stay as they are.
- **Nova and the map of a root:** a second kernel for the Newton step. With c ≠ 0 the points where it
  settles are no longer the roots, so it stops when a *step* is at most epsilon·|A|. For c = 0 that is the same test as Newton's. A = 0 never settles.
- **Which color for Nova:** the root *nearest* to where it settled **(call)**. For c = 0 that is the root itself. While c moves, a whole region can change its
  color at once, when its settling point crosses the middle between two roots. Following each root instead would avoid most of that, but the colors would then depend
  on the way c was dragged, and a saved scene could look different.
- **Start of the Nova map:** a critical point of the step, because a cycle, if there is one that attracts, always catches one of them. With A = 1 every simple root is
  one. For other A, it is the critical point that this root moves to as A goes straight from 1 to its value. Where that fails, as for repeated roots, it is the root
  itself, with a hint. The root is chosen under **Start at**, with *Other* for a free value.
  As built: a critical point is where S1² = A·S2, with S1 and S2 the sums of 1/(z − r) and of its square. It is followed with a predictor and corrector and steps that adapt. It fails for repeated roots, for a
  single root with A ≠ 1, for a root at which S1 of the other roots is 0 (such as the middle one of −1, 0 and 1), and where the way leads to infinity or ends where two such points meet, for example for real A ≤ 0.
- **A = 0:** the design says that it never settles, so it also does not for a point that starts on a root, unlike with the Newton kernel. Without a step, nothing gets anywhere.
- **Start of the map of a root:** the average of all roots. With three roots and A = 1 this finds every attracting cycle. Otherwise it may miss some, which a hint says; the
  picture is still correct for that start value. It needs at least three roots, because the average of two is a point where Newton's method is not defined.
  As built: with four roots it does not just miss some black areas but nearly all of them. For roots at −1, 1 and 2i and 1.5 million random positions of the fourth, 671 of the Newton fractals had one that a
  zero of p'' finds, and the average was in it for 5. With fewer than three roots the kernel gives no result, because rounding would decide what it is.

## 6. Coloring

- **Escape time** gets a new model **Palette**: 2 to 8 colors that repeat, chosen from ready-made palettes or edited with the color popup and
  its codes; a length after which they repeat; a color for the inside. Smooth, without bands. One ready-made palette only changes in brightness and one is made to be told apart with
  a color deficiency. **Grayscale** also exists for it.
- **Convergence** uses the existing root models. The kernels store the same values as Newton's, so the classic models and Grayscale work as they are.
- **By root** gets a second variant for Nova and the maps: without *Even out A*, because the speed no longer depends on A alone, and with softer defaults, because
  Nova settles more slowly as soon as c ≠ 0 and would otherwise be much darker.
  As built in step 5, this is only so for Nova. The map of a root shares its coloring with the Newton fractal, which had to stay as it is, so it uses the same models, with *Even out A*. That is
  right there: without c, the speed depends on A as for Newton. The moved root counts as a simple one.
- Points inside are stored with a fixed mark, because color models do not know the iteration limit.
- As built in step 2: the smooth number of iterations is divided by the length; *Growth* takes the result as it is, or its square root, or a logarithm, scaled so that the first
  repetition always ends after that length. The default is the square root with a length of 80: the start view shows one round of the palette, and a zoom of a million a few rounds instead of
  noise. The colors are blended in the Oklab space along a curve without corners, into a table of 4096. Grayscale is a model of its own that shares everything but the colors.
- Colors depend only on the values of a sample and the settings, as before, so preview and export match and recoloring stays possible.

## 7. Structure

### Approaches
1. **A kernel per formula, and a module per fractal in the app. Chosen.** Fast; a new formula costs a class for the kernel.
2. **A construction kit** of step, start value and stopping rule, combined at run time. Flexible, but calls into exchangeable parts from the innermost loop
   are expected to be clearly slower, and the live preview depends on that loop.
3. **A separate window or model per fractal.** Quick to start, but undo, quality, export and scenes would be written several times.

### Core
`Fractal` already covers calculation, files and color models. It gains the start viewport, and starting iteration limits. The name for the chooser is in the `FractalModule` of the app,
because the two sides of one entry are two `Fractal`s. What a new scene starts with is
decided in the app, because it includes colors. A list of 2 to 8 colors becomes a new kind of color setting. New ids:
`mandelbrot`, `julia`, `nova`, `nova-map`, `newton-map`. A pair shares its kernel. `newton` keeps its id, kernel version and file format.

### App
`SceneState`, `Design`, `ExplorerModel` and `Sidebar` used to contain roots, A and epsilon. Since step 1 they are split:

- **Shared:** viewport, frame, quality, output size, coloring, undo, gestures. They hold the content of the fractal without looking into it.
- **Per fractal**, behind one interface: the immutable content (such as roots with identity and color, A, epsilon, c), how it becomes a `FractalDefinition` and
  back, its sidebar sections, its handles and mouse actions in the picture, its status texts, and its other side.
- Newton and Nova share the parts for roots and A.

As built in step 1:

| Interface | Is | For Newton |
|---|---|---|
| `FractalModule` | One kind of fractal: its core `Fractal`s (one for each side), the content of a new scene, reading a content from a file, making the controls | `NewtonModule` |
| `FractalContent` | The immutable content: its `FractalDefinition`, its parts, a summary, why it may be empty | `NewtonContent` |
| `ColoredPart` | A part with an identity and a color. The shared classes use it for the colors of older pictures, for scenes and for the selection | `RootEntry` |
| `FractalControls` | What it adds to a window: sections, handles, mouse actions, hint, menu items, Delete, help | `NewtonControls` |

- `FractalModules.OF_THE_APP` lists the modules. The rules for changing a content are in a class of the fractal, such as `NewtonModel`, which changes the
  scene only with `ExplorerModel.changeContent` and explains a refusal with `ExplorerModel.refuse`.
- All classes stay in one package, because otherwise most shared ones would have to be public. `SharedClassesTest` checks that they do not use anything of Newton.
- Since step 2, a window makes the controls of each fractal when it is first shown and keeps them. They stay connected to the model, but read the content of their own module
  (`ExplorerModel.stateOf`), which is remembered while another is shown. So nothing has to be disconnected, and a section looks the same when it comes back. The mouse, the menu, Delete, the hint and the help
  ask the controls that are shown; `ExplorerView.showControls` is the only place that switches. Changes to a fractal that is not shown are ignored.
- The small picture uses the existing `PreviewRenderer` in a second, low-priority instance with few threads. As built: a quarter of the processors. It is made when it is first
  seen, stops while its section is folded or another fractal is shown, and ends with the window (`FractalControls.close`).

As built in step 3, a pair of a map and its pictures is one module and one content:

- The content knows which side is shown, the marked point, and the viewport of the other side (`FractalContent.otherSide`), so undo covers all of them. The quality of the
  other side is in `SceneState.otherSide`.
- `ExplorerModel.showOtherSide` turns any such content. `SideSwitch` has a button for each `FractalModule.sideNames`.
- `MarkedPoint` is what a pair implements to use `PointHandle`, `PointMouseHandler` and `OtherSidePicture`. These know no fractal, so Nova and the map of a root can use them.

As built in step 4, for whatever has roots and A:

- `RootsContent` is the content, and `RootsModel` has the rules for changing it. `RootsControls` makes the sections; `RootHandles` and `RootMouseHandler` are the handles. `NewtonModel` and `NovaModel` only add what is theirs.
  On a map, `RootsModel.areRootsShown` is false, and `geometry` is that of the picture.
- `PointSection` is the section of c with its small picture, for the Mandelbrot set and Nova.
- `FractalContent.shared` is what can go along to another fractal, and `takeOver` puts it there. `ExplorerModel.chooseFractal` decides whether that may happen, and asks `SceneDocument` whether the other one has work of its own.
  `turned` shows the other side without giving the roots new identities.
- In the core, `NewtonStepKernel` has the loop, and `NovaKernel` and `NovaMapKernel` set up the start value and c.

As built in step 5, for the map of a root:

- `NewtonContent` has both sides and the id of the root, `NewtonModel` is the `MarkedPoint`, and `NewtonSideSection` is the section with the small picture.
- `FractalContent.selectable` and `linkedTo` tie the selected part to the map. `RootsModel.isAboutSelectedRoot` tells the list and the mouse that selecting changes the picture.
- `NewtonMapKernel` is one more kernel with the loop of `NewtonStepKernel`, whose roots every calculated tile has for itself, because one of them moves with the pixel.
- The parameters of `newton-map` are those of the other roots and the index of the moved one. So moving it does not calculate the map again.

### Files
- Scenes and renders saved until now open unchanged and give the same picture.
- New scenes also store the marked point and the viewport of the other side, next to the parameters and not among them: moving the marker on a map must neither
  recalculate the map nor make a stored render of it look changed.
- As built: the optional field `otherSide` has the fractal, parameters, viewport and both qualities of the other side. It is left out if there is nothing special about them, so files of
  1.2.0 are written again as they were. That is why the usual c, −0.8 + 0.156i and for Nova −0.46 + 0.03i, and the start views and limits must never change. The format version stays the same.
- An older version of the app must refuse what it does not know instead of showing something wrong. It does so for unknown fractals but ignores unknown fields.
  Therefore every side has an id of its own.

## 8. Steps

Each is a pull request or a few, tested and reviewed, and ends with a release unless noted.

| | Step | Done when |
|---|---|---|
| 0 | **Random roots** | As in section 3 |
| 1 | **Preparation**: split the app as in section 7. No visible change, no release | Shared app classes no longer mention Newton; a small test fractal with other controls runs in the whole app; all old scenes and renders open; preview speed as before |
| 2 | **Mandelbrot**, the fractal chooser and the Palette model | Exploring, coloring, saving and exporting work as for Newton |
| 3 | **Julia** and the link: marker c, small picture, both directions | Dragging c on the small map is as fluid as dragging a root |
| 4 | **Nova**, both sides | c = 0 gives the same roots as the Newton kernel; the link works |
| 5 | **Map of a root** | The black region near 2.95i appears |

Step 5 is an addition from the video **(call)**. It is small after step 4 and can be dropped without affecting the others.

## 9. Testing

- Kernels against slow, simple reference implementations, for both sides, including known points: c = 0 and −1 inside, c = 1 outside, and the period-3 bulb.
- Each point of a map against the picture that belongs to it: the start value of the picture gives the same result.
- Old scene and render files as fixed test data, opened after every step.
- Window tests for the chooser, both directions of the link, and undo across a change of fractal.
- `previewSpeed` before and after step 1, and a benchmark for each new kernel.

## 10. Later

- **Path of a point:** hold a key and see the steps of the point under the mouse as connected dots, as in the video. Works for every fractal.
- Burning Ship and higher powers of z, deep zoom, coloring by distance.

## 11. Left to the builder

Names, layout details, palettes, the number of threads for the small picture, and how the critical point is followed for A ≠ 1.

# Seeing what is unsaved

Status: approved on 2026-12-25, done. Decisions marked **(call)** were made by Claude and are open to change.

## 1. Intent

Every fractal keeps its own scene with its own file while the app is open. After changing several of them, closing the app asks one
question after another, each about "Untitled", and nothing showed before that the others have changes. It should be visible at any
time what is unsaved, and closing should ask once.

**Not goals:** several scenes of the same fractal at once, saving automatically, a change of the file format.

**Considered:** only a better text in each question (still no way to see it before), and tabs for open scenes (more than is needed for
one scene per fractal). Chosen: marks in the Fractal section, and one question for all.

"Unsaved" means exactly what the app asks about when it closes: only looking around in a scene without a file does not count. The star
in the window title keeps its meaning. **(call)**

## 2. In the Fractal section

```
Fractal
[ Newton                         v ]     The open list:
  Also unsaved: Nova                       Newton               * not saved yet
                                           Nova                 * flower.json
                                           Mandelbrot / Julia   my-spiral.json
```

- The open list says for every fractal: the name of its file, a star for unsaved changes, and "not saved yet" if it has changes and no
  file. A fractal without both has nothing beside its name.
- The line below names the other fractals with unsaved changes, and is only there if there are any. A click on a name shows that
  fractal, as choosing it in the list does.
- Both are always up to date, also after undo, save, open and new.

## 3. When the app closes

```
Save your changes before closing?

[x] Newton     not saved yet
[x] Nova       flower.json

[Save selected]   [Don't save]   [Cancel]
```

- With several unsaved fractals there is this one question. All are ticked in the beginning, the one being shown is first.
- **Save selected** saves the ticked ones and drops the changes of the others. Without any ticked, the button is disabled **(call)**.
  Fractals without a file ask for a name one after another, with the name of the fractal in the title of the dialog, and are shown
  while it asks.
- If one of these is cancelled or saving fails, the app stays open. What was saved until then stays saved, and nothing is dropped.
- **Don't save** closes without saving any. **Cancel**, Escape and closing the dialog keep the app open.
- With only one unsaved fractal, the short question stays, with its name: "Do you want to save the changes to your Newton scene?", or
  with the file: "... to flower.json (Newton)?" **(call)**. The same text is used by new, open and opening a render, which only
  concern one fractal.

## 4. Decided later

- **Every fractal has its own roots.** Until 2026-12-25, the roots with their colors and A went along when changing between Newton and
  Nova. The user found that confusing, and it needed rules of its own for what counts as unsaved. Now nothing goes along. The button
  **Copy roots and A from Newton** (or **from Nova**) copies them on demand, which is an ordinary change and one step for undo.
- **Asking is no step for undo.** The app shows the fractal that a question is about. Undo and redo stay as they were. If the app stays
  at that fractal, because a file dialog was cancelled, undo and redo still go on from the step before the question, also after
  choosing the fractal from before again. The first change there, or opening "Arrange roots", makes showing it a step, as if it had
  been chosen in the list.
- **After "Stop and exit"** the window cannot be used any more until the render has stopped and it closes, because changes made then
  would be lost without a question. The bottom of the window says so. If stopping fails, it can be used again.

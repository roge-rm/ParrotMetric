# Mouse and keyboard
> Using ParrotMetric at a desk.

Everything works by touch, but with a mouse and a keyboard most things are quicker.

## The mouse

- **Right drag** turns the view, and **Shift + right drag** moves it along (pans). These work with a mouse or a touchpad's secondary-click drag, without a middle button. If you have a middle button, dragging it pans and Shift and middle drag turns the view. Looking steeply down or up at the model, a turn started on the far half of the view goes the other way, so the side you grab follows the mouse.
- The wheel zooms towards the pointer. **Home** or the button under the cube fits everything in view; a double middle click does too.
- In a browser, a two-finger scroll on a touchpad drags the view along and a pinch zooms.
- The face, edge or corner under the pointer lights up before you click, in a paler colour than what's picked.
- A click picks one thing in place of what was picked, and Shift or Ctrl and a click adds to it or takes away.
- A double-click on an edge also picks the edges running on smoothly from it.
- Dragging on empty space picks what's in a box: to the right, what's wholly inside it; to the left, anything it touches.
- A right-click on something not yet picked picks it first. The menu gives **Repeat** for the last tool, the tools that suit what's picked, **Hide**, **Isolate**, **Fit the view** and **Clear selection**. With a face or edge picked it also has the step that made it: edit it, turn it off or on, or delete it. With nothing picked it has **Sketch on Top**, **Front** and **Right**, and **Show all** when bodies are hidden. On a history chip or row it gives that step's menu. With a face or edge picked, its step also has **Rename**.
- In the parts list, a click on a body's name picks the whole body in the view, and Shift or Ctrl adds it. A right-click on a body or component opens its menu.
- On a drawing, what's under the pointer lights up, a drag from empty paper picks what's in a box, Shift or Ctrl and a click adds to what's picked, and a right-click opens a menu with **Delete** and what suits the pick. The middle or right button drags the sheet along.

## Keys

Press **?** for the list of every key, **S** to find a tool by typing its name and **F1** for this manual. When a keyboard is attached, the buttons show their keys.

- Most tools have a letter: **E** extrude, **F** fillet, **H** hole, **P** pattern, **M** move, **I** measure and so on. Shift and the letter is often the tool next to it, like **Shift+E** revolve and **Shift+F** chamfer. **N** sketches on a plane or flat face that's picked. **F** with only a face picked rounds that face's edges. **Delete** takes away the step that made what's picked, and **Ctrl+Z** brings it back; the menu bar's **Edit**, **Delete** does the same, or deletes in the sketch while sketching. The menu bar's **Edit** also has **Select all**, **Copy**, **Paste** and **Duplicate**.
- **Ctrl+N**, **Ctrl+O**, **Ctrl+S**, **Ctrl+Shift+S** and **Ctrl+E** are new, open, save, save as and export. **Ctrl+Q** quits the desktop app, asking about unsaved changes as the close button does. **Ctrl+Z** undoes, and **Ctrl+Shift+Z** or **Ctrl+Y** redoes. **Ctrl+C**, **Ctrl+V** and **Ctrl+D** copy, paste and duplicate a history step (in the sketch, the picked shapes). With a step picked in the history list, **Enter** opens it, **F2** renames it and **Delete** removes it. Alt works in place of Ctrl, for keyboards without one.
- The desktop app has a menu bar with File, Edit, View and Help, and the same keys are shown beside its items. The window's title is the design's name, with a star after it when the design has a file of its own and changes not yet written to it. Closing the window then asks whether to save.
- Drop a design, an STL, OBJ, 3MF or STEP file on the window to open or import it. This works in a browser too, where **Alt+N** is new, as the browser keeps Ctrl+N for itself.
- **1** to **6** look from the front, back, top, bottom, left and right, and **0** goes back to the home view. **Home** or **F6** fits everything in view, in the model, the sketch, sculpting and the drawing. **V** is vertical in the sketch, so it isn't the fit key. **E** is extrude in the model and extend in the sketch.
- **F11** switches full screen on or off in the desktop app and browser. In the desktop app, leaving full screen restores the previous window layout.
- **Esc** or **Backspace** backs out of a tool or a sketch tool.
- In a tool's panel, typing a number, a minus sign, or the name of a parameter, goes into its first size. **Tab** moves to the next one. **Enter** puts in the size you typed and keeps the panel open; **Enter** again, or **Ctrl+Enter**, is **Done**. A size you type shows in the preview after a short pause. **Ctrl+Z** and **Ctrl+Y** undo and redo the sizes you've changed in the open panel, not the design. Picking another tool or step while a panel is open keeps what it has, or asks whether to drop it if it isn't ready.

## In a sketch

- **L** line, **R** rectangle, **C** circle, **A** arc, **G** polygon, **Shift+L** slot, **Shift+S** spline, **Shift+C** ellipse, **Shift+P** point and **Shift+T** text. Pressing a tool's letter again switches between its styles.
- **D** dimension, **T** trim, **E** extend, **B** break, **O** offset, **F** round corner, **Shift+F** cut corner, **M** move, **Shift+M** mirror and **X** construction. **Delete** takes away what's picked. **Ctrl+A** picks every shape, **Ctrl+C** and **Ctrl+V** copy and paste the picked shapes, and **Ctrl+D** duplicates them. A paste or duplicate sits a little to one side so you can see it; constraints between the copied shapes come along, and ones to shapes that weren't copied don't. Shapes copied in one sketch paste into another. **Home** or **F6** fits the sketch in view.
- Constraints, once the right things are picked: **H** horizontal, **V** vertical, **J** coincident, **Shift+J** concentric, **I** parallel, **U** perpendicular, **K** collinear, **Q** equal, **Y** tangent, **W** on line or on circle, **Shift+W** midpoint, **Z** symmetric and **Shift+K** fix. With only the first thing picked, press the key and then click the second.
- Pick first, then press a tool's key: **D** measures what's picked, **F** rounds the picked corners, **T**, **E** and **B** act on one picked curve where you clicked it, and **Shift+M** asks only for the line to mirror across.
- A tool's letter works from any other tool, also right after drawing a shape, while its sizes are still showing. Once you type into a size, letters go to it again.
- While drawing, type a size and it's used for the next point. **Tab** moves between sizes, such as the width and height of a rectangle, and **Enter** or a click places the shape that way.
- While a size, text or pattern sheet is open, typing goes into it, not to the tools.
- **Ctrl+Enter** finishes the sketch. **Enter** doesn't, unless it's placing a shape or setting a size.
- With a mouse on a large screen the tools are in a bar along the top, with their keys beside them, and the parts list and history stay in view. The history is for looking at while you sketch. A dimension is typed in a small field beside it: **Enter** sets it and **Esc** cancels.
- The point, curve or text under the pointer lights up, whichever tool is in hand.
- A click picks one thing in place of what was picked, and Shift or Ctrl and a click adds to it or takes away, as on the model. With a finger, each tap adds or takes away.
- With **Select**, dragging on empty space picks what's in a box, the same as on the model: to the right what's wholly inside, to the left anything it touches. Hold **Shift** or **Ctrl** to add to what's picked. Double-click a curve to pick its whole outline.
- A right-click opens a menu with the constraints that suit what's picked, **Construction** and **Delete**. Right-clicking something not yet picked picks it first. A middle drag moves the view along, as does a right drag unless the mouse style turns the view with the middle button.
- In a text field, **Ctrl+A**, **Ctrl+C** and **Ctrl+V** work on its text and leave what's picked in the view alone.

## Sculpting

- **D** draw, **C** clay, **Shift+C** crease, **S** smooth, **F** flatten, **I** inflate, **P** pinch, **G** grab, **Shift+G** pull, **L** layer and **M** mask.
- **Shift+X**, **Shift+Y** and **Shift+Z** turn the mirror across x, y and z on or off, and **Shift+M** clears the mask and **Shift+I** inverts it.
- **[** and **]** make the brush smaller and bigger, and **X** inverts it.
- Shift while stroking smooths, and Ctrl does the opposite of the brush.
- **Shift+D** makes it finer all over, and **Shift+W** shows its triangles.
- **Ctrl+Z** undoes a stroke, and **Ctrl+Enter** is **Done**.

## The drawing

- **D** dimension, **N** note, **Delete** or **Backspace** takes away what's picked, and **Home** or **F6** fits the sheet.
- **Ctrl+S** saves, **Ctrl+Z** undoes, **Ctrl+Shift+Z** or **Ctrl+Y** redoes, **?** lists the keys and **Esc** backs out, then returns to the model.

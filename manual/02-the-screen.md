# The screen
> Where things are, moving the view and picking things.

## Two layouts

ParrotMetric has a layout for phones and one for large screens. It picks one by the size of the window, or you can set it in Settings. A wide but short screen, like a small tablet on its side, gets the phone layout, with the tool groups spread wider. On a computer and in the browser only the width counts, and the controls are smaller, with a ✓ and a ✕ in a tool's panel for Done and Cancel.

- On a phone, the tools are in five groups along the bottom: **Sketch**, **Create**, **Modify**, **Construct** and **Inspect**. Tap a group to see its tools. Tool settings open in a panel at the bottom.
- On a tablet, a computer or in a browser, every tool is in a toolbar along the top, the parts list is down the left and tool settings open on the right. Tools that come in a few kinds, like the planes, have a small arrow for the rest. With a mouse, Top, Front, Right, Shell, Hole, Mirror, Pattern, Box and Cylinder have buttons of their own.

The bar at the top has the menu under the parrot, the design's name and how many bodies it has, the parts list, and undo and redo. Tap the name to rename the design; in the projects folder its file is renamed too.

## Moving the view

- One finger turns the view.
- Two fingers move it, and pinching zooms.
- Double tap fits everything in view, and so does the button under the cube.
- The cube in the corner shows which way you're looking. Tap one of its faces to look straight at that side.
- The camera button below them keeps the view as it is under a name, **Keep this view…**, and lists the views kept, to go back to. They're saved with the design.

The mouse controls appear at the bottom of the 3D view for the first minute after launch when a keyboard is attached. Turn off **Mouse hints for a minute after launch** in Settings to hide them completely.

With a mouse or touchpad, **right drag** turns the view and **Shift + right drag** moves it along (pans). No middle button is needed. The wheel zooms towards the pointer; **Home** or the button under the cube fits everything in view. If you have a middle button, dragging it pans, Shift and middle drag turns the view, and a double middle click fits everything.

In Settings, under **Mouse**, pick another layout: **Middle drag turns, Shift + middle pans**, **Middle drag turns, Ctrl + middle pans** or **Right drag pans, Ctrl + right turns**. Left click and left drag (a box) pick in all of them. **Wheel zooms towards the pointer** can be turned off to zoom about the centre. Both show only where there's a mouse.

## Picking things

Tap a face, an edge or a corner to pick it, and tap it again to drop it. Tap empty space to clear what's picked. With an edge picked, **Chain** in the picked chip adds the edges running on smoothly from it, such as all of a rounded outline. Holding on an edge picks it the same way. Inside a finished sketch, tap an area to pick it, which is what Extrude and other tools use.

With a mouse, a click picks just that thing and Shift or Ctrl and a click adds to what's picked. A double-click on an edge picks it and the edges running on smoothly from it, such as all of a rounded outline. Drag on empty space to pick everything in a box: dragging to the right picks what's fully inside it, and dragging to the left also picks what it touches. A right-click opens a menu with **Repeat** for the last tool, the tools that suit what's picked, **Hide**, **Isolate**, **Fit the view** and **Clear selection**.

## The parts list

The layers button in the top bar opens the parts list on a phone. On a large screen it's on the left. It has every body in the design, grouped by component, and the construction planes.

- Under each body is its size along x, y and z.
- The eye shows or hides a body.
- With a tool open that works on whole bodies, such as Mirror, tap a body's name to pick it for the tool. Otherwise tapping its name picks the whole body in the view.
- The dot sets its colour, which also goes into 3MF files, and how it looks: **Plain**, **Matte**, **Glossy** or **Metal**. The look is only for the view.
- The menu beside it has **Rename…**, **Isolate**, **See-through**, and puts the body into a component or takes it out (see Components and joints). A component's menu has **Isolate** and **See-through** too. A see-through body shows what's inside it, such as a board in its case; **Solid** turns it back.

**Isolate** shows only those bodies, or the bodies of the faces picked when chosen from the right-click menu, and leaves the rest out of view until you tap **Show all** on the note at the top of the view. It only changes what's shown: exports, drawings and the bill of materials still have every body that isn't hidden.

Under **Planes** are the construction planes, each with an eye to hide it once you've drawn on it.

## The history

On a phone the chips along the bottom are the steps that make the design, oldest on the left. The orange bar is where the history ends right now. When their names don't all fit, the chips show just their icons, over up to three rows on a large screen and in one row that scrolls on a phone; hover or long press to see a step's name. On a touch screen each chip has a ⋮ button for its menu.

On a large screen the history is a list in the left column, under the parts, oldest at the top. Each row has the step's icon and name; a step that's turned off has a line through its name, and one that can't be built is red.

- Tap a chip to open that step's settings again. In the list, click a row to pick it, and double-click it or press **Enter** to open it; a tap on a touch screen opens it.
- The ⋮ button on a chip or a row, a long press on a chip, or a right-click, gives **Edit**, **Rename…**, **Roll back to here**, **Turn off** and **Delete**. The list's menu also has **Duplicate**, **Copy** and **Paste**. A sketch's also has **Move to picked face**: pick a plane or a flat face first, and the sketch moves onto it with what's drawn in it. **Save as DXF…** saves what's drawn in the sketch, and its text, as a DXF for a laser cutter or another drawing program; construction lines are left out.
- **F2** or **Rename…** gives a step a name of your own. It's kept in the file.
- Drag a row up or down to move the step (on a touch screen, press and hold it first, so the list can still scroll, or use **Move up** and **Move down** in its ⋮ menu). A step can't go above a step it uses, such as the sketch it was made from, or below a step that uses it, and steps that make or change bodies keep their order among themselves. A line shows where it would land. One undo takes a move back.
- Drag the orange bar in the list to roll back or forward to that place; clicking it when rolled back brings everything forward.
- **Ctrl+C**, **Ctrl+V** and **Ctrl+D** copy, paste and duplicate the step that's picked in the list (**Delete** removes it), or the one that made what's picked in the view. The copy goes in after the last step built, with its own name and the same sketch and faces as the original.

**Roll back to here** moves the end of the history back to that step, so the steps after it stop for now. Anything you add then goes in at that point. **Roll forward to here** brings them back.

**Turn off** keeps a step but leaves it out, to see the part without it.

A step that can't be built turns red and says why, and the steps after it still try. Usually it's because an edge or face it used isn't there any more, and opening it to pick again fixes it.

## Tool panels

A tool's panel has its choices along the top and its sizes below, with **Done** and **Cancel**. Most tools show a preview that updates as you change things. Fillet, Chamfer and the tools for faces show the body without the change while their panel is open, so you can keep picking edges and faces on it. If the step can't be made, the reason shows above **Done**. On a keyboard, **Enter** puts in the size you typed and keeps the panel open, and **Ctrl+Enter** is **Done**. Undo inside a panel takes back its sizes and choices one at a time, and in Fillet, Chamfer, Joint, the tools for faces and the construction tools also each edge, face or corner you picked. Picking another tool, a step in the history or something in the right-click menu while a panel is open keeps the step, or asks whether to drop it if it isn't ready.

Any size can be a sum, like `20+5` or `wall*2`, using your parameters (see Parameters and configurations). Sizes are in millimetres and angles in degrees.

On a touch screen with no keyboard, tapping a size brings up a number pad along the bottom. The panel scrolls so the size you're typing in, and the ones above it, stay above the pad. **abc** swaps it for the keyboard, for parameter names and units. ✓ moves on to the next size, and after the last one it sets the size and puts the pad away.

Most tools that make or change a shape ask what to do with it:

- **New body** keeps it as a body of its own.
- **Join** adds it to the bodies it touches.
- **Cut** takes it away from them.
- **Intersect** keeps only where they overlap.

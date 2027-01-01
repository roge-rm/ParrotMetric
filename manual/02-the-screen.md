# The screen
> Where things are, moving the view and picking things.

## Two layouts

Both layouts have five groups of tools, **Sketch**, **Create**, **Modify**, **Construct** and **Inspect**. When an instruction says to tap something, a mouse click works too. To see a button's name, hold it or rest the pointer on it.

- In the **Phone** layout, tap a group along the bottom to see its tools. Tool settings open at the bottom too. Under **Modify** you can switch between **Solid** and **Mesh**.
- In the **Large screen** layout, the groups are side by side in the top toolbar. Tap a group's name to see all its tools. **Sketch** lists the planes to sketch on, or starts right away if a flat face is picked. For instance, **Thread** is under **Holes and threads** in **Modify**. The parts and history are on the left and tool settings open on the right.

**Automatic** picks a layout by window size. Even a wide tablet can get the phone layout if the window is short. On a computer or in the browser only the width counts. To choose a layout yourself, open [Settings](16-settings.md).

The top bar has the menu under the parrot, the design's name and body count, the parts list button, undo and redo. Tap the name to rename the design. In the [projects folder](14-files.md#keeping-designs-in-sync) this also renames its file.

With a keyboard, press **S** in the model and type a tool's name to find it. See [Mouse and keyboard](15-mouse-and-keyboard.md#keys) for more shortcuts.

## The toolbar

The **Large screen** toolbar has buttons for the tools you use most, and the rest are in the menu under each group's name.

- To add or remove a button, open the group's menu and tap the pin beside the tool.
- The small arrow at the top right of a group collapses it to its name, and expands it again.
- **Toolbar size** in [Settings](16-settings.md) is **Automatic**, as big as fits, or **Small**, **Medium** or **Large**. Turn off **Fill the width** there to keep the buttons close together.
- In a narrow window some buttons are left out. Their tools are still in the menus. Collapse a group to make room for the others.
- **Reset the toolbar** at the bottom of these menus brings back the usual buttons and expands every group. It shows once you've changed something.

## Using the manual

Choose **Help** on the start screen or in the parrot menu. For the tool you're using, press **F1** or tap the question mark in its panel. In a sketch, drawing or sculpt, look for the question mark at the top.

**Index** lists topics by name. **Search** looks through all the chapters. Follow an underlined link to read more, then use the back arrow to return to the same place. The cross closes the manual.

Try the [plate](01-a-first-part.md), [box](17-project-box.md), [jar](18-screw-top-jar.md) or [hinged lid](19-hinged-lid.md). Each opens as an editable copy. [Save your work](14-files.md#saving) first if you want to keep the design under **Continue**.

## Moving the view

- One finger turns the view.
- Two fingers move it, and pinching zooms.
- Double tap fits everything in view, and so does the button under the cube.
- The cube in the corner shows which way you're looking. Tap one of its faces to look straight at that side.
- The camera button below them keeps the view as it is under a name, **Keep this view…**, and lists the views kept, to go back to. They're saved with the design.

The mouse controls appear at the bottom of the 3D view for the first minute after launch when a keyboard is attached. Turn off **Mouse hints for a minute after launch** in Settings to hide them completely.

With a mouse or touchpad, **right drag** turns the view and **Shift + right drag** moves it along (pans). No middle button is needed. The wheel zooms towards the pointer. **Home** or the button under the cube fits everything in view. If you have a middle button, dragging it pans, Shift and middle drag turns the view, and a double middle click fits everything.

In Settings, under **Mouse**, you can choose **Middle drag turns, Shift + middle pans**, **Middle drag turns, Ctrl + middle pans** or **Right drag pans, Ctrl + right turns**. Left click and left drag (a box) pick in all of them. **Wheel zooms towards the pointer** can be turned off to zoom about the centre. Both show only where there's a mouse.

## Picking things

Tap a face, an edge or a corner to pick it, and tap it again to drop it. Tap empty space to clear what's picked. With an edge picked, **Chain** in the picked chip adds the edges running on smoothly from it, such as all of a rounded outline. Holding on an edge picks it the same way. Inside a finished sketch, tap an area to pick it, which is what Extrude and other tools use.

With a mouse, a click picks just that thing and Shift or Ctrl and a click adds to what's picked. A double-click on an edge picks it and the edges running on smoothly from it, such as all of a rounded outline. Drag on empty space to pick everything in a box. Dragging to the right picks what's fully inside it, and dragging to the left also picks what it touches. A right-click opens a menu with **Repeat** for the last tool, the tools that suit what's picked, **Hide**, **Isolate**, **Fit the view** and **Clear selection**.

## The parts list

The layers button in the top bar opens the parts list on a phone. On a large screen it's on the left. It has every body in the design, grouped by component, and the construction planes.

- Under each body is its size along x, y and z.
- The eye shows or hides a body.
- With a tool open that works on whole bodies, such as Mirror, tap a body's name to pick it for the tool. Otherwise tapping its name picks the whole body in the view.
- The dot sets the body's colour, which also goes into 3MF files. Choose a finish such as **Matte**, **Steel** or **Translucent** to change how it looks in the [view](11-checking-a-part.md#presentation).
- The menu beside it has **Rename…**, **Isolate**, **See-through** and the choices for [grouping bodies into components](10-components-and-joints.md#components). A component's menu has **Isolate** and **See-through** too. A see-through body shows what's inside it, such as a board in its case. **Solid** turns it back.

**Isolate** shows only those bodies, or the bodies of the faces picked when chosen from the right-click menu, and leaves the rest out of view until you tap **Show all** on the note at the top of the view. Bodies outside the isolated group still count as visible for [export](14-files.md#exporting) unless you hide them with the eye.

Under **Planes** are the construction planes, each with an eye to hide it once you've drawn on it.

## The history

In the phone layout the steps that make the design run along the bottom, oldest on the left. Scroll sideways to see more. When the names don't fit, hold a button or hover over it to see the step's name.

In the large layout the steps run down the left under the parts, oldest at the top. A line through a name means that step is turned off. An orange name or an orange outline on a chip means the step couldn't be built. The orange bar marks the last step in use.

- Tap a chip to open that step's settings again. In the list, click a row to pick it, and double-click it or press **Enter** to open it. A tap on a touch screen opens it.
- Open a step's menu with ⋮, a right-click or a long press on a chip. Choose **Edit**, **Rename…**, **Roll back to here**, **Turn off** or **Delete**. The list's menu also has **Duplicate**, **Copy** and **Paste**.
- To move a sketch, pick a plane or a flat face first, then choose **Move to picked face** in the sketch's menu. Everything drawn in it moves too.
- **Save as DXF…** in a sketch's menu saves its curves and text for a laser cutter or another drawing program. Construction lines stay out of the file. For a bent sheet use [Save flat pattern as DXF](04-making-solids.md#sheet-metal) on the sheet step.
- **F2** or **Rename…** gives a step a name of your own. It's kept in the file.
- Drag a row up or down to move the step (on a touch screen, press and hold it first, so the list can still scroll, or use **Move up** and **Move down** in its ⋮ menu). A step can't go above a step it uses, such as the sketch it was made from, or below a step that uses it, and steps that make or change bodies keep their order among themselves. A line shows where it would land. One undo takes a move back.
- Drag the orange bar in the list to roll back or forward to that place. Clicking it when rolled back brings everything forward.
- **Ctrl+C**, **Ctrl+V** and **Ctrl+D** copy, paste and duplicate the step that's picked in the list (**Delete** removes it), or the one that made what's picked in the view. The copy goes in after the last step built, with its own name and the same sketch and faces as the original.

**Roll back to here** moves the end of the history back to that step, so the steps after it stop for now. Anything you add then goes in at that point. **Roll forward to here** brings them back.

**Turn off** keeps a step but leaves it out, to see the part without it.

Pick a failed step to see its message. Later steps still try to build, so start with the [first failed step](20-troubleshooting.md#a-step-fails-to-build).

## Tool panels

Use **Done** to keep a step and **Cancel** to discard your edits. In a compact panel these are the check mark and the cross beside the title.

Most previews change as you work. Fillet, Chamfer and the face tools keep the original body in view so you can keep picking. If a step can't be made, look for the reason in the panel.

- Press **Enter** to set the number you're typing. **Ctrl+Enter** finishes the step.
- Undo inside a panel takes back sizes and choices one at a time. In Fillet, Chamfer, Joint, the face tools and the construction tools it also takes back each pick.
- Picking another tool or step keeps the step you're working on, or asks whether to drop it if it isn't ready.

Sizes are in millimetres and angles in degrees. You can type a sum like `20+5`. Fields that use [parameters](13-parameters-and-configurations.md#parameters) also take expressions like `wall*2`.

On a touch screen with no keyboard, tapping a size brings up a number pad along the bottom. The panel scrolls so the size you're typing in, and the ones above it, stay above the pad. **abc** swaps it for the keyboard, for parameter names and units. ✓ moves on to the next size, and after the last one it sets the size and puts the pad away.

Most tools that make a shape offer [four choices](04-making-solids.md#new-body-join-cut-or-intersect).

- **New body** keeps it as a body of its own.
- **Join** adds it to the bodies it touches.
- **Cut** takes it away from them.
- **Intersect** keeps only where they overlap.

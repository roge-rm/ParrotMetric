# Sketching
> Drawing shapes, and setting their sizes and how they relate.

A sketch is a flat drawing on a plane. The closed areas in it are what [Extrude](04-making-solids.md#extrude), Revolve and the other tools turn into solids.

## Starting a sketch

- **Sketch** then **Top**, **Front** or **Right** draws on one of the three main planes.
- To draw on a flat face of a body, pick the face and tap **Sketch** (the pencil). It works the same on a construction plane, and on a flat area of a mesh. With nothing picked, **Sketch** drops down Top, Front, Right and the design's construction planes. The **N** key does the same as the button.

The view turns to look straight at the plane, with x running to the right. A sketch opened again from the history starts with **Select**. The fit button at the top brings the whole sketch into view, and undo and redo there work inside the sketch. **Finish** ends the sketch.

## Drawing

With touch, look along the bottom. The phone layout has **Select**, **Line**, **Rectangle**, **Circle** and **Arc**. Open **More** for **Point**, **Spline**, **Polygon**, **Slot**, **Ellipse**, **Conic** and **Text**. The large layout shows them together. With a mouse in the large layout, the [sketch tools](15-mouse-and-keyboard.md#in-a-sketch) run along the top.

### Snapping

Tap to place each point. A marker shows what it snapped to. Horizontal and vertical snaps also show a dashed guide to the point you're lined up with.

![Snap marks for ends, middles, centres, curves, horizontal, vertical, tangent, perpendicular and the grid.](illustrations/snaps.svg)

Points take priority over middles, then come tangent and perpendicular snaps, curves, alignment and finally the grid. Snapping adds the matching constraint where possible. A grid snap places a point without holding it there.

In a sketch on a face, points also snap to the face's edges, their ends and middles and the centres of its holes, and to the edges of other bodies whose top or bottom lies on the sketch's plane. The edge lights up while you're on it. Placing a point there brings that one edge into the sketch, as **Project** would, so the constraint holds and follows the body when it changes. Drawing a line from a point, it also snaps tangent to a body's circle or arc and square to a body's line. Only edges you place a point on come in, each once, and undo takes it back with what you drew.

### Drawing shapes

- **Line** carries on from the last point until you tap the first point again, which closes the shape, or tap **Line** again to stop. A line that ends on a point already there and comes out level or upright is held that way. Closing a shape whose sides all have lengths, the longest side across from the closing line lets its length go, so changing one side moves the sides joined to it.
- **Rectangle** is corner to corner, from the centre, or three points for one at an angle.
- **Circle** is a centre and a point on it, two points across it, or three points on it.
- **Arc** is a centre then its ends, three points along it, or tangent, which carries on smoothly from the end of a line or arc.
- **Point** places a single point. In a sketch on a face, place one at each centre for [holes](05-changing-solids.md#hole) or [mounting posts](05-changing-solids.md#mounting-post).
- **Polygon** has as many sides as you set, with its corners on the circle you draw or its sides touching it. Its size is that circle's diameter. Typed while drawing, the diameter comes first, then **Turn**, the angle its first corner points at, or its first side's middle when the sides touch the circle.
- **Slot** is centre to centre, end to end, or from the middle.
- **Spline** goes through the points you tap, or is pulled by them as control points. Tap **Spline** again to end it.
- **Ellipse** is a centre, then the end of one axis, then the width.
- **Conic** is two ends and a point the curve leans towards. Pick one and **Fullness** sets how full it is, between 0 and 1.

### Text

**Text** asks for the words, the height, the font, whether it's bold, where the point you tapped is on it (**From the left**, **Centred** or **From the right**) and how far it's **Turned**. Its letters are areas like any other, so they extrude. **Change text**, or a double click on the text, edits it later.

The fonts are **Sans**, **Serif**, **Mono** and **Rounded**. **Font file…** uses any TrueType or OpenType font (`.ttf` or `.otf`). It's kept with the design, so the text can be changed on any device. A font file has no bold.

**Into lines** turns the text into the lines and curves of its letters, so you can change their shapes, add to them or dimension them. It stops being text.

### Sizes and construction lines

Pick a drawing tool to see its styles.

As soon as a shape is placed, you can set its sizes, such as a rectangle's width and height or a circle's diameter. Type the sizes you want and tap **Set**, and they become dimensions. To leave it free, just carry on drawing.

**Construction** makes new curves construction curves, drawn dashed. They help you place things but don't make areas. With curves picked, it switches those instead.

## Dimensions

Choose **Dimension** and pick what to measure.

- a line for its length
- a circle for its diameter, or an arc for its radius
- two points, or a point and a line, for the distance between them
- two lines for the angle between them

Type the size and tap **Set**. With a mouse in the large layout, type next to the dimension and press **Enter**. A size can use your [parameters](13-parameters-and-configurations.md#parameters), like `width/2`. Tap a dimension later to change it.

You can also pick first and then tap **Dimension**. What can be measured goes straight to typing the size, and a point waits for you to tap what to measure it to.

A distance is drawn with arrows between short lines out from what it measures, a diameter or radius with an arrow at the edge of the circle, and an angle with an arc between the two lines. Drag a dimension's number to move it somewhere clearer. The lines follow it, and it stays there when you save. Picking a dimension, or with a mouse pointing at it, lights up what it measures.

## Constraints

Constraints keep things in place relative to each other. Pick the things it's about and **Constrain** lists what fits them.

With only part of what a constraint needs picked, **Constrain** and the right-click menu also list the ones that could be finished, such as **Parallel** with one line picked. Tap one, then pick the rest. The constraint's key does the same.

- **Coincident** joins points. **Concentric** lines up centres. **Midpoint** puts a point halfway along a line. **On line** and **On circle** let a point move along the curve.
- **Horizontal** and **Vertical** hold a direction. **Parallel** keeps two lines running the same way and **Collinear** puts them on the same straight line.
- **Perpendicular** holds a right angle. **Tangent** makes two curves meet smoothly.
- **Equal** keeps lengths or radii the same. **Symmetric** pairs points across a line.
- **Fix** holds a point where it is.

The count at the top shows how much in the sketch can still move. When it says **Fully set**, everything is held by a dimension or a constraint, and the curves change colour to show it.

Constraints show as small marks beside what they hold. Tap one to pick it, and **Delete** takes it off. If a new one can't fit with the rest, the sketch says so and leaves it out. See [When constraints conflict](20-troubleshooting.md#when-constraints-conflict).

## Changing what's drawn

Use **Select** to drag a point or curve. Tap a curve twice quickly to pick its whole outline. With touch, each tap adds or removes a pick. With a mouse, hold **Shift** or **Ctrl** to add to your selection. A right-click opens a menu with the constraints that fit, **Construction** and **Delete**.

On a narrow screen open **Change**, **Copy and move** or **Bring in**. Where there's room, the change and copy tools have their own buttons. Hover or press and hold for the name and key.

Pick first, then choose the tool. Trim, Extend and Break act on a single picked curve straight away. The others ask for anything still missing, such as the other line of a corner.

- **Trim** takes away the piece of a curve you tap, up to where it crosses other curves.
- **Extend** stretches the line end you tap to the next curve it would meet.
- **Break** cuts a curve in two where you tap.
- **Offset** makes a copy of the picked curves a set distance away. The copy keeps that distance as a size, typed as a parameter if you like, such as `gap+wall`, so changing the parameter moves the copy. A distance below 0 goes inwards, such as `-wall`. Round an outline with rounded corners, one size holds all of it.
- **Round corner** and **Cut corner** round off or cut corners. Pick the corner points, or the lines that meet there, or tap an outline twice to do all its corners. Sizes measured to a corner still measure to where the lines would meet.
- **Mirror** copies the picked curves across a line. Tap the line after **Mirror**, or pick a construction line along with the curves. They stay mirrored when you change them.
- **Move** and **Scale** move or resize the picked curves.
- **Pattern** copies them in a row, **X apart** and **Y apart**, and with **Rows** more than 1, repeats the row **Rows apart**, square to it. **Stagger the rows** puts every other row half a step along, for a honeycomb. The copies stay tied to what was copied. Move it and they follow, and the first step across and up are sizes you can change to respace them all. With circles picked, **Grow by** makes each circle that much bigger across than the one before, for a tolerance test. **Pattern round** copies them round a point.
- **Delete** takes away what's picked.

## Bringing things in

- **Project** brings a face's edges into a sketch drawn on that face, or where the bodies cross the sketch's plane, as fixed curves to draw against. They stay tied to what they came from. Change the part they came from, such as a board you're making a case for, and they move with it, along with anything sized from them. If its edges change shape, say a hole is added, the sketch says so and you project again.
- **Add drawing** brings in an SVG or DXF file's curves, at their size in the file in millimetres.
- A picture to trace over goes in with [Canvas](06-construction.md#canvas) under **Construct**.

## Repairing a projected edge

Missing projections show in red. For a single edge brought in by snapping, select that edge alone. Under **Bring in**, choose **Repair link** and pick its replacement on the body. The new edge has to fit the existing dimensions and constraints. If the edge shares a point with another projection, detach the other projection first.

**Detach edge** keeps the edge fixed where it is. For a whole projection, **Detach outline** stops the whole outline following the body. To follow a changed outline, [project it again](03-sketching.md#bringing-things-in).

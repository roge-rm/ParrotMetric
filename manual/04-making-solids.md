# Making solids
> Extrude, revolve, sweep, loft, pipe, coil and the ready-made shapes.

These are under **Create**. In the large layout look under **Sweep and loft** for Sweep, Loft, Frame member, Pipe and Coil. Most tools start from [sketch areas](03-sketching.md). Pick the areas, then the tool. You can also start the tool and tap areas while its panel is open.

## Extrude

Pushes areas straight out of their plane. Tap the areas first, or with none tapped it takes the newest sketch when it has only one. When that sketch has more, **Take all** takes every one of its areas.

A flat face of a body extrudes too, without a sketch. Tap it, then Extrude. It goes out from the face and joins the body, holes and all, or with **Cut** it sinks into the body.

- **Distance** goes a set distance, **Through all** goes through everything in the way, and **Up to** stops at a face or plane you pick.
- With a distance, a yellow handle sits on the far end in the view. Drag it to change the distance, and the field follows.
- With a distance, it goes **One side**, **Both ways** (the same each way) or **Two sides** (a different distance each way). **The other way** turns a one-sided extrude round, the same as a distance below 0. With **Through all**, pick **Forward**, **Back** or **Both ways**.
- **Through all** starts as **Cut**, since it goes through bodies.
- **Taper** leans the sides in or out by an angle.
- **Start at** starts it a distance away from the sketch's plane.
- **Thin wall** makes a wall of a set thickness round the outline instead of a solid. A sketch of just an open line, like the shape of a clip, extrudes as a wall that thick along the line, with round ends.

## Revolve

Turns areas round an axis. Choose the sketch's **Y axis**, its **X axis** or a line in the sketch. **Angle** is how far it goes, 360 for all the way round. **As a surface**, here and in Extrude, makes the sketch's lines a surface instead. See [Surfaces](09-surfaces.md).

## Sweep

Moves areas along a path made of a sketch's curves or edges you pick. Pick the areas, start **Sweep**, then choose the path under **Along**. To draw a cross-section square to the path, start with a [plane along an edge](06-construction.md#planes).

## Loft

Joins areas in different sketches into one shape, in the order you pick them. Each sketch is usually on a plane above the last. **Straight between them** joins them with flat sides instead of a smooth curve through all of them.

- **Twist** turns the areas round, the last by the angle given and those between in step, for twisted vases and columns.
- **Follow a guide** makes the sides run along a line from a sketch, or edges picked in the view. The line should start on the first area and end on the last.

## Pipe

A round pipe along a path, with its **Diameter**. **Hollow** makes it a tube with the inside diameter you give.

## Coil

A spring or a spiral, with no sketch needed. Set the plane it stands on, the **Diameter**, the **Pitch** (the rise for each turn), the number of **Turns**, and the **Wire** size, round or square.

## Shapes

**Box**, **Cylinder**, **Sphere**, **Torus** and **Cone** make a shape from sizes, without a sketch. In the large layout, Box and Cylinder have their own buttons. Look in **Shapes** for the rest. Pick the plane it sits on, its sizes and where its centre is. It sits on the side the plane faces, and **Grow the other way** puts it on the other side.

## Gear

Use **Gear** under **Create**, in **Shapes** on the large layout. Choose a plane to stand it on.

- **Module** sets the tooth size. Multiply it by the number of teeth to get the pitch diameter. Gears that mesh have the same module.
- **Teeth** and **Thickness**.
- **Straight**, **Helical** or **Herringbone** teeth, with the **Helix angle** for the last two. Herringbone teeth go one way then back, so the gears don't push each other sideways.
- **Pressure angle**, 20° unless you're matching a gear made otherwise.
- **Bore**, a hole through the middle for the shaft, 0 for none.
- **Clearance** takes a little off each tooth so printed gears don't bind. 0.1 to 0.2 mm suits most printers.

**Beside** puts it next to a gear made before it, turned so their teeth mesh, with the same module and the helix the other way. **Round from it** sets where round that gear it goes. It follows that gear when you change it. The panel shows how far apart their centres are. To turn both gears together, [link their joints](10-components-and-joints.md#gears).

## New body, join, cut or intersect

**New body** keeps the shape separate. To change an existing body, make sure the new shape reaches it.

- **Join** adds the new shape. This is the usual starting choice when you extrude a sketch on a face.
- **Cut** removes the part inside the new shape. Use a short cut for a pocket or **Through all** for a hole.
- **Intersect** keeps only the part the two shapes have in common.

![The coloured area is what remains after joining, cutting or intersecting two overlapping shapes.](illustrations/operations.svg)

Under **Changes**, pick which bodies the tool can change. For a socket opening in a case, choose the case so you can cut right through the wall without cutting the socket. **Any it reaches** is the default. See [A cut misses the body](20-troubleshooting.md#a-cut-misses-the-body).

## Frame member

Pick a straight edge, or draw a sketch with one straight line. Choose **Frame member** under **Create**, pick the path and choose **Box**, **Angle**, **Channel**, **I beam** or **Bar**. The path runs through the centre of the outside rectangle. Set its width and height, the wall thickness for hollow and open sections, and **Turn** to rotate the section around the path. Edit the line to change the length.

## Sheet metal

Pick **Sheet metal** under **Create**, in **Shapes** on the large layout. The base width and the two flange lengths are the straight parts up to the bends. Set either flange to zero to leave it out. Both bend up by the same angle, up to 90°. **End relief** sets the flanges back at both ends.

**Tab length** adds a tab one third of the base width at the front. **Slot length** cuts a slot one sheet thickness wide in the centre.

**Unfold** shows the flat part. Each bend adds `angle in radians × (inside radius + K factor × thickness)` to the width. Use the K factor for your material and tooling.

Open the sheet step's [history menu](02-the-screen.md#the-history) and pick **Save flat pattern as DXF…** for the cut outline in mm. It includes the tab, slot and reliefs. Later steps on the solid are left out.

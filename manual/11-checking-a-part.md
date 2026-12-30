# Checking a part
> Measuring, sections, and checks for printing.

These are under **Inspect**.

## Measure

Pick a face or an edge for its size. Pick two for the distance and angle between them. With a mouse hold **Shift** or **Ctrl** for the second pick.

The panel also shows the body's volume, overall size, area and centre of mass. Choose a material such as PLA, PETG, aluminium or steel to estimate the weight of a solid part. A print with less infill weighs less.

## Section

Pick a plane and slide it through the part to look inside. **Keep the other side** shows the other half. Close the panel to see the whole model again. Use [Split](05-changing-solids.md#bodies) to cut the actual body or [Section on a drawing](12-drawings.md#views) to put a cut view on paper.

## Print check

- **Overhangs** colours the faces that lean out further than **Steepest**, which may need support when printed.
- **Thin walls** colours the parts of walls thinner than **Thinnest**, which may not print.

## Surface check

- **Zebra** lays stripes over the part, as many as **Stripes**. Where two faces meet smoothly the stripes run on without a break.
- **Curvature** colours how tightly each part of a face curves, against the **Radius** you set.
- **Draft** shows whether a part comes out of a mould, pulled out square to **Top**, **Front**, **Right** or a **Picked face**, or **The other way**. Faces sloping out by at least the **Least draft** show green, or blue on the side it's pulled away from. Red faces slope less than that and would drag. Grey faces lie across the pull and come straight off.

## Interference

Check how much two bodies overlap. Pick a pair in the list to select them in the view. For a moving assembly you can also [stop a joint on collision](10-components-and-joints.md#motion-study).

## Presentation

Choose **Presentation** under **Inspect**. Turn the part to show the side you want, then choose the light and background. The part casts a shadow on the ground when seen from above. **Show edges** draws the outlines. Close the panel to go back to modelling.

**Save picture** saves the view as a PNG without the controls, sketches or construction planes. Tick **Transparent PNG** to leave out the background.

To change how a body catches the light, tap its colour dot in the [parts list](02-the-screen.md#the-parts-list) and pick a finish. You can use matte or glossy plastic, rubber, aluminium, steel, brass or translucent plastic. The design keeps each body's finish. It doesn't change the weight shown in Measure.

## Clearance

Set **Minimum gap** to the space you need between printed parts. The list shows pairs of visible solids closer than that, with the smallest distance between them. Tap a pair to zoom in on the gap and select the faces there. Touching or overlapping parts show zero. Use [Interference](11-checking-a-part.md#interference) to check how much they overlap. A gap involving a mesh is unavailable.

![A gap has a positive clearance. Touching and overlapping parts both read zero.](illustrations/clearance.svg)

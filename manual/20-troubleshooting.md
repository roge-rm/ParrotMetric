# Troubleshooting
> Find the first failed step, sort out constraints and reconnect missing edges, faces and dimensions.

## A step fails to build

When several steps fail after an edit, start with the earliest failed step in the [history](02-the-screen.md#the-history). For example, changing a sketch can remove the edge a fillet needs. Fixing the fillet may bring back a face used by the next sketch.

1. To keep a copy before making repairs, [save a version](14-files.md#versions).
2. Pick the first step with an orange outline or orange name to read the message. In the phone layout tap the step to edit it. In the large layout double-click the row, press **Enter** with it selected or tap it on a touch screen.
3. If a step it needs is turned off, cancel the edit and choose **Turn on** in that earlier step's menu. If you just deleted it, try Undo.
4. If the message names a missing face or edge, [pick the replacements](05-changing-solids.md#replacing-missing-edges-and-faces). Choose **Done** and check which steps still fail.

To see what the tool had to work with, choose **Roll back to here** on the step before it. When you're finished looking, choose **Roll forward to here** on the last step. Anything you add while rolled back goes into the middle of the history.

## A sketch has lost its face

Pick the replacement flat face or plane on the model. Open the sketch's menu in the history and choose **Move to picked face**. Check the position of the sketch and the direction of any extrusions that use it.

If the sketch opens but a projected edge is red, pick that edge alone and use **Bring in**, **Repair link**. Pick the matching body edge. If the sketch asks you to detach another projection, check which one shares an endpoint. [Detaching](03-sketching.md#repairing-a-projected-edge) fixes it in place and stops it following the body.

For a whole projected outline, **Detach outline** leaves the old curves in place. If you need the new outline, use **Project** again. Check any dimensions tied to the old curves before deleting them.

## When constraints conflict

**That's already set by other constraints** means the size or relationship is already determined. For example, two circles held **Equal** only need one diameter. Change that diameter to resize both.

**That doesn't fit the other constraints** means the sketch couldn't meet the new condition. If a line snapped horizontal when you drew it, giving it an angle may conflict with that snap.

1. Choose **Select** and zoom in on the line. Check its dimensions and the constraint marks beside it.
2. Pick the horizontal mark and choose **Delete** if you want the line to tilt. Take care to select the mark itself.
3. Try the angle again and check the rest of the sketch. Undo if a point moved the wrong way.

If the sketch still has free movement, drag a point gently with **Select** to see what moves, then undo the drag. A rectangle with a width and height can still slide around. Try making a corner [coincident](03-sketching.md#constraints) with the origin.

## A size will not take an expression

Try a plain number first. For a [parameter](13-parameters-and-configurations.md#parameters), check the spelling and case. In the parameter table, each expression can only use names above it. Use `2*wall` for twice the wall thickness. Check for a missing parenthesis or division by zero.

## Extrude cannot find an area

Finish the sketch and pick inside the outline, clear of its edges. If you can't pick the inside, reopen the sketch.

- Zoom in on each corner. If two ends almost meet, pick the two points and use **Constrain**, **Coincident**.
- Dashed construction lines don't close an area. Pick any that should form the outline and switch **Construction** off for them.
- For an open line that you want to turn into a strip, use [Thin wall](04-making-solids.md#extrude). To make a sheet, choose [As a surface](09-surfaces.md).

## A cut misses the body

Look from the side. For a sketch on top of a box the extrusion may point away from it. In **Extrude**, choose **Cut** and reverse the direction with **The other way** for a one-sided distance. For a through hole, try **Through all** and **Both ways**.

Under **Changes** select the body you want to cut. Use [Section](11-checking-a-part.md#section) to check the depth. If a cut removes part of a neighbouring body too, replace **Any it reaches** with just the intended body.

## A fillet or shell fails

For a [fillet](05-changing-solids.md#edges), choose **Pick edges again** and try one edge with a smaller radius. A radius that fits along a long side may run into a nearby hole at the corner. Check which edges were included around smooth corners.

For [Shell](05-changing-solids.md#faces), pick at least one face to leave open. Try a thinner wall. If a small round or hole is in the way, try hollowing out the plain shape first and adding the detail afterwards.

## A drawing dimension measures the wrong thing

After changing a part, check the ends of the dimension on the sheet. Select the dimension and choose [Repair](12-drawings.md#repairing-a-dimension). Pick two points in the same view for a distance or a round edge for a diameter or radius. Use **Select** to cancel. **Lay out the views again** removes dimensions.

## A joint stops or turns about the wrong point

- If **Joint** asks for components, put the moving body in its own [component](10-components-and-joints.md#components). Check **Moving** and **Joined to**.
- For a hinge, pick the edge along the hinge or the round side of its pin. An X, Y or Z axis through the origin can run parallel to the hinge but miss it.
- Check **Turn limits** or **Slide limits** if the slider stops early. If [Motion study](10-components-and-joints.md#motion-study) reports an overlap, note the position and the two names before choosing **Stop**. Set the joint to that position and inspect the pair with [Interference](11-checking-a-part.md#interference).

## A part is missing from an export

Open the [parts list](02-the-screen.md#the-parts-list) and check the eye beside the body and its component. Check that the history is rolled forward. In **Export…** select the bodies you want. **Isolate** alone won't leave the others out. For a missing thread, edit the [Thread](05-changing-solids.md#thread) step and turn off **Only draw it**.

If a mesh is missing from a drawing, the sheet only shows solids. For a small mesh try [To solid](07-meshes.md#tools-for-meshes). To share a view of the model instead, [save a picture](11-checking-a-part.md#presentation).

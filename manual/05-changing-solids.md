# Changing solids
> Rounding, hollowing, holes, patterns and the other Modify tools.

These are under **Modify**. In the phone layout choose **Solid**. In the large layout, **Modify** on the toolbar lists them under headings such as **Faces**, **Lids** and **Holes and threads**. Pick what the tool works on first, or start it and pick while its panel is open.

## Edges

- **Fillet** rounds edges. **Radius** is the same all along, **Start to end** goes from one radius to another along the edge, and **Across** sets the width of the round instead of its radius. With **Radius**, drag the yellow handle next to the edge to change it.
- **Chamfer** cuts edges off at an angle. **Equal** is the same distance on both faces, **Two distances** a different one on each, and **With angle** a distance and an angle. **Swap sides** swaps which face gets which.

Edges that join smoothly are taken together, so one tap can pick the whole way round a rounded corner. If the round fails, [try one edge first](20-troubleshooting.md#a-fillet-or-shell-fails).

## Faces

- **Shell** hollows a solid. Pick the faces to leave open and set **Walls** to the thickness you want. For an open box, pick just the top face. Check inside with [Section](11-checking-a-part.md#section).
- **Lip** stands a lip round the inside of an opening, on top of its wall. Tap the top face, then set the **Width** and **Height**. Under **Groove in**, pick the lid and it gets a groove the lip fits into, with the **Gap** you give all round (0.2 mm to start). The lid should sit on top of the wall. Try the [project box](17-project-box.md#add-the-lip-and-groove).
- **Snap fit** puts a clip at each point in a sketch on a face, such as points along the inside of the walls on a lid's underside. Each is a beam standing out of the face with a hook at its end, pointing away from the middle of the part, so it catches the wall. Set its **Length**, **Width** and **Thickness**, how far the hook sticks out (**Overhang**) and how long it is (**Hook**). Under **Catch in**, pick the other part and it gets a recess for each hook, with the **Gap** you give.
- **Press pull** moves a face in or out, and the faces next to it follow. A distance above 0 adds to the body, which makes a hole smaller. The panel says which way it goes. Drag the yellow handle on the face to change the distance.
- **Delete face** takes faces away and closes the gap, for getting rid of a round or a small feature.
- **Replace face** moves faces onto another face or a surface, growing the body out to it or cutting it back, for a top that follows a curve. Tap the faces, then **Surface to meet** and the surface. It goes straight out from each face, so the surface has to be over all of it.
- **Draft** tilts faces by an angle, for parts that need to come out of a mould. Pick the faces to tilt, then switch to **Pivot face** and pick the face they turn about.

## Holes and threads

### Hole

Place points in a [sketch](03-sketching.md#drawing) on a face and finish it. Choose **Hole**, then the sketch if you have several. Construction line ends and construction circle centres also count as hole positions. To put a hole at the origin, draw a construction circle centred there.

- **Simple** cuts a straight hole. **Counterbore** leaves a flat seat for a bolt head and **Countersink** cuts a cone for a flat head screw.
- Set **Diameter** and **Depth** or **All the way through**. Under **Changes** choose which bodies to cut. Check the settings carried over from the last hole.
- For M2 to M5 screws, **Insert** sizes a pocket for a heat-set insert, **Self-tap** lets the screw cut its own thread and **Clearance** lets it pass through. With Clearance, a countersink or counterbore also makes room for the head. Typing a diameter goes back to **Any size**.

### Mounting post

1. Start a sketch on the mounting face and put a **Point** at each screw centre. Finish the sketch.
2. Choose **Mounting post**. Set **Height** and **Outside diameter**. For a circuit board, set the height to the gap you need under the board.
3. Choose **Solid** for no hole, or start with a self-tapping, clearance or insert size. Check **Hole diameter** and **Hole depth** against your screw or insert. Zero depth runs the hole down to the mounting face.
4. **Base radius** rounds the foot and **Rib thickness** adds four braces. Check that the braces clear nearby parts with [Clearance](11-checking-a-part.md#clearance).

### Thread

Pick the cylindrical face of a shaft or hole. **Thread** cuts a thread into it. Set **Pitch** yourself or use **Metric** (M2 to M64) or **Inch** (UNC #2-56 to 1-8).

For a matching pair, start with the shaft. Read the nut size in the panel and make the hole that size. Use the same pitch on both. The hole's thread starts half a turn round from the shaft's, so a [jar and lid](18-screw-top-jar.md) mesh where they stand.

**Clearance** reduces the shaft or enlarges the hole before threading. Allow for both changes if you set it on both parts. **Only draw it** shows a fine spiral in the view. Turn this off if you want the thread in your [export](14-files.md#exporting).

### Fastener

Pick the round side of a hole or the cone of a countersink. **Fastener** picks the biggest size that fits. A screw starts as long as the hole is deep. Without a hole, set a position on a plane.

- Choose **Socket cap**, **Hex bolt**, **Countersunk**, **Nut** or **Washer**, with **Metric** (M2 to M12) or **Inch** (#4-40 to 1/2-13) sizes.
- **From the other end** puts it at the bottom of the hole, useful for a nut.
- Turn on **Model the thread** to cut the thread into the part.
- For a nut trap choose **Cut** with a little **Clearance**.

## Ribs and emboss

- **Rib** grows a wall from an open line in a sketch until it meets the body, like a support inside a box. **Web** is the same but lies flat in the sketch's plane. Set the **Thickness**. It grows towards the body by itself. When both sides reach the body, **Grow the other way** picks the other one.
- **Emboss** raises or sinks sketch areas into a face, flat or curved. Pick the areas and the face, choose **Raised** or **Sunk** and the depth. Text on a round part follows the curve. With no areas picked it uses all of the newest sketch, leaving the middles of letters open, which suits text drawn through the middle of a part where you can't tap it.

## Mirror and pattern

- **Mirror** copies across a plane or a flat face.
- **Pattern** makes copies **In a row** (and a second row for a grid, with **Stagger the rows** for every other row half a step along), **Round an axis**, or **Along a path**.

Both work on **Bodies**, or on **Features**, the steps that made something, like a hole and its fillet, which are done again at each copy. A mirror or pattern of features can itself be picked, so a groove mirrored the other way round can be patterned round a knob for a diamond knurl. Copies of bodies can be joined to the original with **Join to the original**.

Along a path, the copies are spread evenly along it or **Spaced** a set distance apart. **Turn with the path** turns each one to follow the path, and **Start from the other end** starts from the path's other end.

## Bodies

Tools that work on whole bodies also list them by name in their panel, to pick one that's hidden or hard to tap.

- **Combine** joins, cuts or intersects bodies with each other. Tap the body to keep first, then each body to use on it (with a mouse, Shift-click those). **Keep the others** keeps the bodies used as tools.
- **Split** cuts a body in two **By a plane** or **By a body**, keeping both pieces as bodies or only the side you want. It also trims surfaces.
- **Move** moves and turns bodies by set distances and an angle. **Move a copy** leaves the original where it was.
- **Scale** makes bodies bigger or smaller, the same every way or by a different amount along each axis.
- **Align** moves a body so the face you picked meets another face or plane, with a **Gap**, and can **Line up the middles** and make them **Face the same way**.

## Replacing missing edges and faces

Open the step in the history. For a fillet or chamfer, choose **Pick edges again** and select all the edges you want. For a shell, draft, press pull, deleted or replaced faces or an offset surface, use **Pick faces again**. These buttons clear the whole set of picks. The step keeps its sizes. Pick the pivot or replacement surface again too. For sketch edges, see [Repairing a projected edge](03-sketching.md#repairing-a-projected-edge).

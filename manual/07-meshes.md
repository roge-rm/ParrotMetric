# Meshes
> STL, 3MF and OBJ files, and what you can do with them.

A mesh is a shape made of triangles, like most files for 3D printing. ParrotMetric keeps one as a mesh body, which works with most of the tools for solids.

## Bringing one in

**Import** under **Create**, or **Open…** in the menu, with an STL, 3MF or OBJ file adds it to the design you're in as a mesh body. From the start screen it starts a new design. It's a step in the history like any other.

The import panel previews the mesh before **Done** adds it. **Cancel** leaves it out. You can reopen the import step in the history to change these settings:

- **Keep file position** keeps the coordinates stored in the file.
- **Centre at origin** puts the middle of its bounding box at X 0, Y 0, Z 0.
- **Centre with base on Top** centres it at X 0, Y 0 and puts its bottom at Z 0. New STL and OBJ imports start here. 3MF starts at its file position.
- **File units** sets the units used by an STL or OBJ: millimetres, centimetres, metres or inches. 3MF carries its own units.
- **mm per file unit** sets a custom conversion for an STL or OBJ. **Scale** resizes a 3MF after its units have been read.
- **File's up axis** turns the chosen axis to point up, before positioning the mesh.

The size readout shows X, Y and Z in millimetres after scaling and turning. Existing saved imports keep their placement.

On the way in it's repaired: points that should be shared are joined, faces are turned the right way out and small holes are closed. If it still isn't closed up, it says so, since some tools need a closed mesh.

## Tools for meshes

With a mesh picked, **Modify** shows the tools that work on it:

- **Plane cut** cuts it with a plane and keeps one side or both.
- **Reduce** uses fewer triangles, within the **Allowed error** you give.
- **Remesh** makes the triangles even, none longer than the **Longest edge**.
- **Smooth** rounds it off over a number of **Steps**, keeping edges sharper than the angle in **Sharp over**.
- **Hollow** leaves walls the **Wall** thickness all round inside, for a lighter print or less resin. The inside follows the outside, a little rougher. On a large part with thin walls it says to make them thicker.
- **Erase and fill** takes away the surface where you tap and fills each hole it leaves with a smooth patch that carries on the curve round it, to get rid of a bump, a seam or a bit of a scan you don't want. **Size** is how big the next spot is, and **Take back the last** takes the last spot back.
- **Separate** makes each piece that isn't joined to the rest a body of its own, the biggest keeping the name. It works on solids too.
- **To solid** turns a small mesh into a solid (the only one shown, if none is picked), joining flat triangles into faces, so Fillet and the other solid tools work on it. A big mesh gets slow, so reduce it first.
- **Hole**, **Mirror**, **Pattern**, **Combine**, **Split**, **Move**, **Scale**, **Align** and **Joint** work as they do for solids.

The panel shows how many triangles there are.

## Meshes and solids together

Combine and the join, cut and intersect choices work between a mesh and a solid. The result is a mesh.

To sketch on a mesh, pick a flat area of it and tap **On selected**. Then extrude, cut and so on as usual.

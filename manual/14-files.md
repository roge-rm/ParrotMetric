# Files
> Saving, opening, exporting, and keeping designs in sync.

## Saving

Use **Save as…** in the menu under the parrot to keep an editable copy. ParrotMetric files end in `.pmet` and include the history. **Save** writes to the same file. In a browser **Save as…** downloads a file.

The app also keeps a working copy. **Continue** on the start screen picks up the last design. This copy updates shortly after a history change, every 30 seconds while a sketch is open and when the app goes into the background or closes. Save a file of your own before switching designs.

With a [projects folder](14-files.md#keeping-designs-in-sync), new designs are saved there as you work. If you use **Save as…** to write to a separate file, use **Save** to update that file.

## Versions

Before a big change, open **Versions…** in the parrot menu. Choose **Keep this version…**, give it a name and save the design. The version stays in the same file.

Beside a saved version, choose **Go back…** then **Go back to this version**. Undo restores the design you just left. **Delete it** removes the saved version. To switch between sets of dimensions, use [Configurations](13-parameters-and-configurations.md#configurations).

## Opening

Use **Open…** to open a `.pmet` design in place of the current one. To start from another kind of file, choose **New design** first, then bring it in. To add to an existing design, open that design first.

- **Import** under **Create** adds an [STL, 3MF or OBJ mesh](07-meshes.md#bringing-one-in). On the large toolbar look under **Bring in**.
- **Import** also brings in STEP and IGES solids or [FCStd shapes](14-files.md#fcstd-documents). They appear as a single history step.
- **Insert a design** under **Create** adds another [editable design as a component](10-components-and-joints.md#designs-made-of-other-designs).
- [Canvas](06-construction.md#canvas) under **Construct** adds a PNG or JPEG picture on a plane to trace.
- In a sketch, **Bring in** then [Add drawing](03-sketching.md#bringing-things-in) reads SVG or DXF curves.

## Exporting

Choose **Export…** in the menu to save the bodies for printing or for other programs.

- **STL**, **3MF** and **OBJ** are meshes for slicers. 3MF keeps each body's colour. Choose **Fine**, **Medium** or **Coarse**, which is how closely the triangles follow curved faces.
- **STEP** and **IGES** keep the exact shapes, for other CAD programs.

Choose **All shown bodies** or pick just the bodies or components you want in the list. **Isolate** only changes the view. Use the eye in the [parts list](02-the-screen.md#the-parts-list) to leave a body out of the export list.

For a flat outline use the sketch's [history menu](02-the-screen.md#the-history) or the [flat pattern](04-making-solids.md#sheet-metal) for sheet metal. For a dimensioned sheet, [save a drawing](12-drawings.md#saving-the-drawing).

## Sending to a slicer

The Export sheet can also hand the part straight to a slicer, as a 3MF that keeps each body and its colour.

- On a computer there's an **Open in** button for each slicer it finds, including Bambu Studio, OrcaSlicer, PrusaSlicer and Cura. **Open with the default app** opens it in whatever opens 3MF files.
- On Android, **Share…** sends it through the share sheet, to Drive, an email or another app.

ParrotMetric doesn't slice, so printing goes through your slicer as usual. For a Bambu printer, open it in Bambu Studio or OrcaSlicer and print from there.

## Keeping designs in sync

In [Settings](16-settings.md), **Projects folder** lets you keep your designs in one place so they're the same on every device.

- **Choose folder…** picks a folder on the device. Use one that a sync app looks after, such as Nextcloud, Syncthing or Dropbox.
- **WebDAV server…** uses a folder on a WebDAV server, such as Nextcloud, directly. Enter the folder's address, your user name and password, and tap **Connect**.

For Nextcloud, the address looks like `https://your.server/remote.php/dav/files/USERNAME/ParrotMetric/`. Make the folder first, and use an app password from Nextcloud's security settings.

With a projects folder, the start screen lists up to 30 designs, newest first, and tapping one opens it. New designs are saved there as you work, named after the design.

When you come back to the app, it loads a newer copy if another device has changed the design you have open, as long as you haven't changed it here too. If it was changed in both places, both are kept. Yours is saved beside the other with the device's name added, like `Box (Pixel 5).pmet`.

The browser version can only use a server that allows requests from other sites (CORS), which most don't unless set up for it.

**Stop using** goes back to no projects folder. The designs stay where they are.

## FCStd documents

**Import** reads visible solids saved as BREP shapes in an FCStd file. They come in as one body, with the positions stored in the shapes. The feature history, links, assembly placements and mesh objects stay in the original document. For assemblies or files without saved shapes, use STEP.

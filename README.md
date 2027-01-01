# ParrotMetric

ParrotMetric is a parametric 3D modeller for designing things to 3D print. It runs on Android 8.1 or newer, Linux, Windows and in a browser, with touch, a mouse or a keyboard. Everything runs on your device, no account needed.

<img src="screenshots/desktop-assembly.png" width="800" alt="A project box pulled apart into its base, circuit board and lid, with the toolbar, parts list, history and bill of materials around it">

Draw a sketch, set its dimensions and turn it into a solid. Every step stays in the history, so you can go back and change a size and the rest of the part rebuilds to match. You can also fix up STL files, sculpt with brushes, put parts together with joints and make drawings of them.

[Quick start](#quick-start) · [Get it](#get-it) · [What you can do](#what-you-can-do) · [Screenshots](#screenshots) · [Controls](#controls) · [Sync your designs](#sync-your-designs) · [Build from source](#build-from-source)

## Quick start

1. [Open it in your browser](https://play.hunke.ws/parrotmetric/) to try it without installing, or [get it](#get-it) for your device.
2. Tap **Help** on the start screen and follow [A first part](manual/01-a-first-part.md). It makes a plate with a hole and rounded corners from start to finish.
3. Export it as 3MF or STL. On a computer you can open it straight in your slicer, and on Android you can share it.

There are also tutorials for a [project box](manual/17-project-box.md), a [screw-top jar](manual/18-screw-top-jar.md) and a [hinged lid](manual/19-hinged-lid.md), each with a finished design you can open and change. The [manual](manual/README.md) is in the app too, works offline and can be searched. Press **F1** or tap the question mark for help with the tool you're using.

It's usable for real parts, with rough edges still to fix. Let me know what works and what you'd like in #parrotmetric [on my discord](https://discord.gg/9Wun47jGC6), or open an issue here.

## Get it

Download it from the [latest release](https://github.com/roge-rm/ParrotMetric/releases/latest):

| For | File ending in |
|---|---|
| Most Android phones and tablets | `-64bit.apk` |
| Older 32-bit Android devices, like the Fire HD 8 | `-32bit.apk` |
| 64-bit Windows, installed | `-setup.exe` |
| 64-bit Windows, without installing | `-windows-x64.zip` |
| Debian, Ubuntu and the like on a PC | `_amd64.deb` |
| Raspberry Pi OS (64-bit) and other arm64 Debian | `_arm64.deb` |
| Any recent Linux on a PC | `-x86_64.AppImage` |
| Any recent arm64 Linux | `-aarch64.AppImage` |
| Your own web server | `-web.tar.gz` |

To get updates along with your other apps:

- **Android:** add my [F-Droid repo](https://hunke.ws/fdroid/repo).
- **Debian and Ubuntu:** add my apt repo with the commands at https://hunke.ws/apt/, then run `sudo apt install parrotmetric`.

The AppImages and the Windows builds bring their own Java. The .deb packages use the system's Java 21, which your package manager pulls in.

## What you can do

| Job | What's there | Guide |
|---|---|---|
| Sketch | Lines, arcs, splines, slots, polygons, text and more, with dimensions and constraints. Colours and a count show what's still free to move. Import SVG and DXF, trace a picture or project edges from a body | [Sketching](manual/03-sketching.md) |
| Make solids | Extrude, revolve, sweep, loft, pipe and coil, ready-made shapes, gears, frame members, and bent sheet metal that unfolds to a DXF | [Making solids](manual/04-making-solids.md) |
| Change solids | Fillets, chamfers, shells, drafts, ribs and embossing. Holes, threads, fasteners from M2 to M12 or #4-40 to 1/2-13, and mounting posts for screws and inserts. Mirror, pattern, split and combine | [Changing solids](manual/05-changing-solids.md) |
| Fix and remix meshes | Import STL, 3MF and OBJ with repairs on the way in. Cut and join them with solids, hollow, smooth, reduce, remesh, erase and fill. Small ones can be turned into solids | [Meshes](manual/07-meshes.md) |
| Sculpt | Eleven brushes with symmetry, pen pressure and detail added under the brush, or a control cage. Strokes stay in the history and are reapplied when an earlier step changes | [Sculpting](manual/08-sculpting.md) |
| Work with surfaces | Make them from sketches, open profiles or edges, then trim, offset, stitch and thicken them | [Surfaces](manual/09-surfaces.md) |
| Put parts together | Components, designs inside other designs, rigid, turning and sliding joints, gears and cams. Play a joint through its travel, stop on a collision and save it as an animated SVG. Exploded views and a bill of materials | [Components and joints](manual/10-components-and-joints.md) |
| Check a part | Measure sizes, volume and weight in common print materials. Look inside with a section, find overhangs, thin walls, overlaps and tight gaps, or check curvature with zebra stripes. Save a picture with your choice of finish and lighting | [Checking a part](manual/11-checking-a-part.md) |
| Make drawings | Front, side, top, isometric and section views with dimensions, hole callouts, notes and a title block, which follow changes to the part. Save as PDF at true size, DXF or SVG | [Drawings](manual/12-drawings.md) |
| Make versions of a part | Named parameters and expressions in number fields, and configurations that keep sets of values and steps to switch between | [Parameters and configurations](manual/13-parameters-and-configurations.md) |

### Files it reads and writes

| Type | Open or import | Save or export |
|---|---|---|
| .pmet, its own designs with the whole history and named versions | Yes | Yes |
| STL, OBJ | Yes | Yes |
| 3MF | Yes | Yes, with colours |
| STEP, IGES | Yes, as solids you can keep working on | Yes |
| FCStd | Visible solids only | No |
| SVG | Into a sketch | Drawings and joint motion |
| DXF | Into a sketch | Sketches, flat patterns and drawings |
| PDF | No | Drawings |

On a computer, a part can open straight in Bambu Studio, OrcaSlicer, PrusaSlicer or Cura. Your work is saved every 30 seconds, and whenever the app closes or goes to the background. See [Files](manual/14-files.md) for the rest.

## Screenshots

### Computers and tablets

| A sketch with its dimensions | A section through a threaded jar |
|---|---|
| <img src="screenshots/desktop-sketch.png" width="420" alt="A plate sketched with lengths, an angle, a radius and two hole diameters, and the sketch tools along the top"> | <img src="screenshots/desktop-section.png" width="420" alt="A screw-top jar cut in half, showing the threads between the jar and its cap"> |

| Sculpting a bunny | A drawing of a bracket |
|---|---|
| <img src="screenshots/desktop-sculpt.png" width="420" alt="A bunny head being sculpted, with the brushes along the bottom"> | <img src="screenshots/desktop-drawing.png" width="420" alt="A drawing sheet with four views of a corner bracket, its dimensions, a hole callout and a title block"> |

The toolbar is in groups you can collapse. Tap a group's name for all its tools, pin the ones you use, and change the toolbar's size in **Settings**.

### Phones

| A project box | A sketch | Sculpting |
|---|---|---|
| <img src="screenshots/box.png" width="200" alt="A project box with vents and a lid on a phone"> | <img src="screenshots/sketch.png" width="200" alt="A sketch with dimensions, angles and diameters on a phone"> | <img src="screenshots/sculpt.png" width="200" alt="A sculpted bunny on a phone"> |

| A drawing | An exploded box | A section |
|---|---|---|
| <img src="screenshots/drawing.png" width="200" alt="A drawing sheet with views, dimensions and a hole callout on a phone"> | <img src="screenshots/assembly.png" width="200" alt="An exploded project box on a phone"> | <img src="screenshots/section.png" width="200" alt="A section through a threaded jar on a phone"> |

The layout follows the size of the window, or you can pick one in **Settings**. The display detail is set by a quick speed test the first time it runs, so it stays smooth on older devices like the Fire HD 8.

## Controls

| To | Touch | Mouse | Keyboard |
|---|---|---|---|
| Turn the view | Drag with one finger | Right drag, or Shift + middle drag | **1** to **6** for the sides, **0** for home |
| Pan | Drag with two fingers | Middle drag, or Shift + right drag | |
| Zoom | Pinch | Wheel | |
| Fit everything | Double tap | Double middle click | **Home** or **F6** |
| Pick several things | Tap each one | Shift or Ctrl + click, or drag a box | |
| Open a menu | Long press a history step | Right click | |
| Find a tool | | | **S** |
| Finish or back out of a tool | **Done** or **Cancel** | ✓ or ✕ on the panel | **Ctrl+Enter** or **Esc** |
| Undo | Undo button | Undo button | **Ctrl+Z** |

Most tools have a letter, press **?** to see them all. You can change how the mouse turns and pans in **Settings**. The rest is in [Mouse and keyboard](manual/15-mouse-and-keyboard.md).

## Sync your designs

Set a projects folder and your designs are the same on every device. In **Settings**, under **Projects folder**, pick one of these:

- **Choose folder…** for a folder that an app like Nextcloud or Syncthing keeps in sync.
- **WebDAV server…** for a folder on a server such as Nextcloud. Make the folder first, then use an address like `https://your.server/remote.php/dav/files/USERNAME/ParrotMetric/` and an app password from Nextcloud's security settings.

The start screen lists the designs in the folder. When you come back to the app, it loads a newer copy if another device has changed the one you have open. If a design was changed in two places at once, both versions are kept.

The browser version can only use a server that allows requests from the page's address (CORS). Most don't by default.

## Build from source

Get the submodules first:

```sh
git submodule update --init --depth 1
```

To keep build output out of the checkout, set `parrotmetric.buildRoot=/some/folder` in `~/.gradle/gradle.properties`. Every module, the browser core and Open CASCADE then build under that folder.

Each target builds Open CASCADE for itself the first time, which takes a while. It's kept in `core/build/occt` (or under `PM_OCCT_ROOT`, which the build sets from `parrotmetric.buildRoot`) and reused after that.

### Android

This builds the 64-bit (arm64) APK, then the 32-bit (armv7) one. Debug builds add x86_64 or x86, for emulators.

```sh
./gradlew :app:assembleRelease
./gradlew :app:assembleRelease -Parm32
```

Release builds are signed with the key named in `../Keys/parrotmetric-keystore.properties`, when there is one.

### Linux and Windows

Run it on the machine you're on:

```sh
./gradlew :desktop:run
```

Build the packages, in Docker containers (`desktop/native/Dockerfile.*`):

```sh
./gradlew :desktop:debAmd64 :desktop:debArm64
./gradlew :desktop:appImageAmd64 :desktop:appImageArm64
./gradlew :desktop:windowsX64
```

### Browser

This needs Emscripten (emsdk, in `~/.local/share/emsdk` or wherever `EMSDK` says):

```sh
./gradlew :webApp:wasmJsBrowserDistribution
```

The page ends up in `web/app/build/dist/wasmJs/productionExecutable`, or `<buildRoot>/<checkout>/webApp/dist/wasmJs/productionExecutable`. If you change `NativeCore.kt`, run `web/core/gen_bridge.py` to update the browser's side of the calls.

## Thanks

ParrotMetric uses these libraries and tools for modelling, drawing and the app. Their authors did much of the work it relies on.

- [Open CASCADE Technology](https://dev.opencascade.org/) 8.0.1 does the solid modelling: booleans, fillets, sweeps, offsets, STEP and IGES, and the meshing for display and export. LGPL 2.1 with the Open CASCADE exception.
- [Manifold](https://github.com/elalish/manifold) 3.5.4 does the mesh bodies and their booleans, and the reduce and smooth tools. Apache 2.0.
- [Eigen](https://eigen.tuxfamily.org/) 5.0.1 does the maths in the sketch solver. MPL 2.0.
- [zlib](https://zlib.net/) 1.3.1 reads and writes 3MF files on desktop and in the browser. zlib licence.
- [stb_truetype and stb_image](https://github.com/nothings/stb) by Sean Barrett turn fonts into outlines and read pictures for canvases. MIT or public domain.
- [Noto Sans](https://fonts.google.com/noto/specimen/Noto+Sans), [DejaVu Serif](https://dejavu-fonts.github.io/), [Hack](https://sourcefoundry.org/hack/) and [Quicksand](https://github.com/andrew-paglinawan/QuicksandFamily) are the fonts for text in sketches, the last three cut down to Latin letters. SIL Open Font License 1.1 (Noto Sans and Quicksand), the Bitstream Vera licence (DejaVu) and MIT with the Bitstream Vera licence (Hack); the licences are in third_party/fonts/licences.
- The OpenGL ES and EGL headers are the [Khronos Group](https://www.khronos.org/)'s, under the MIT and Apache 2.0 licences in each file.
- The app is written in [Kotlin](https://kotlinlang.org/) with [Compose Multiplatform](https://www.jetbrains.com/compose-multiplatform/) by JetBrains, and uses AndroidX and kotlinx.coroutines (Apache 2.0).
- [OkHttp](https://square.github.io/okhttp/) by Square talks to WebDAV servers in the Android app. Apache 2.0.
- The browser build is made with [Emscripten](https://emscripten.org/) and [Binaryen](https://github.com/WebAssembly/binaryen).

Their licences are in [licences/](licences/), and their sources are in third_party/ as git submodules, apart from stb and the fonts, which are kept in the repository. If you got ParrotMetric as an app, the same licences come with it.

## Licence

ParrotMetric is under the GPL 3. See [LICENSE](LICENSE).

Disclaimer: I am not a great programmer so this was made using Claude Opus 5.5

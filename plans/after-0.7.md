# After 0.7.0

Dan's requests from using 0.7.0 on his Debian desktop, 2026-12-15. Same way of working as `plans/desktop-ux.md`: one builder per item, compile plus focused tests, then a review per finished item. Rules and building are at the top of `plans/missing-features.md`.

Done: middle and right drag pan in a sketch, and setting a size doesn't move the view (68ae6e7).

1. Sketch tools start from what's picked: Dimension, Round corner, Cut corner, Offset, Move, Mirror, Trim, Extend, Break. Pick first, then the tool, then the rest if more is needed. With nothing picked, a tool works as before. Done in 752f9bb. The Constrain list and the right-click menu also list constraints that need one more pick; tapping one waits for it, as the key does. Not tried by hand.
2. Dimensions drawn as dimensions:
   - distances get a dimension line with arrows and short extension lines
   - diameters and radii get a leader with an arrow at the edge
   - angles get an arc with arrows
   - the number can be dragged to a clearer spot
   - hovering or picking a dimension lights up what it measures
   Done in 85e81e6. The dragged number's offset is saved as `label` on the dimension. Not looked at by hand yet, on desktop or touch: how the arrows, extension lines and angle arcs look, dragging a number with a finger, and hover lighting.
3. A new shape doesn't snap to the sketch's own rectangle edges (seen on Top, no bodies). Reproduce and fix. Put aside by Dan 2026-12-16. To pick up: which tool, first click or later clicks, and whether any snap marker shows.
4. Snap to body edges without Project. In a sketch on a face, snap to the face's edges, their ends and middles, and circle centres, plus other body edges on the sketch's plane. Snapping to one projects it into the sketch so the constraint holds. Done in ffdd74c; after review, a snapped edge is found again by where it is, not its place in the outline, snaps, Project and Project body use the bodies as they were at the sketch's step, Project doesn't double a snapped edge, and other bodies on a slanted plane count. Since: Project body's list names only bodies there at the sketch's step, and spline edges snap at their ends and along them (a point along one is left free, as no constraint holds a point on a spline; a snapped spline is a spline through four points of it, which follow the body on a rebuild, and Project after it doesn't double it). A line from a point also snaps tangent to a body's circle or arc and square to a body's line. Body edges are gathered in the background when the sketch opens, once no rebuild holds the core, and a sketch the last rebuild left out gets the bodies built so far. A file with a one-edge link saves as version 2, which 0.7.0 refuses as newer; other files stay version 1. Left: not tried by hand on a real face yet.
5. The second sketch row (constraints, trim and the rest) shows icons only on a wide screen. It should show names beside them as the manual says. Done in 557fe69. After review, names come with a mouse on a sketch row 1200 dp or wider (a window of about 1280), wrapping onto a second row when they need it; touch is as before. Not seen on screen.
6. One Sketch button in place of the four (Top, Front, Right, On selected):
   - with a flat face or plane picked, it starts a sketch on it at once
   - otherwise it drops down with Top, Front, Right and the construction planes
   - N stays the key
   Done in 39d18d8. N with nothing picked drops the menu down too. After review, a curved face doesn't count as something to sketch on, and on the phone layout N with nothing picked opens the Sketch sheet. The menu bar and tool finder still list Top, Front, Right and Sketch. The phone sheet shows Sketch only while a face or plane is picked. Not seen on screen.
7. Ctrl+Q should quit the desktop app.
   Done in 02f99cc. Ctrl+Q works on every screen when the app can quit, goes through the close handling (save ask), and is in the File menu, the key list and the manual. Cmd+Q on macOS not added, as the code doesn't tell them apart. After review, Ctrl+Q and its key list entry are desktop only; Android keeps its Quit button.
8. The F-Droid publish job's browser build for ParrotMetric looked in `web/app/build/dist/...`. Done: `~/Projects/fdroid/web-builds.json` now points at `/mnt/scratch/parrotmetric/webbuild-parrotmetric/webApp/dist/wasmJs/productionExecutable`, where the publisher's worktree builds with `parrotmetric.buildRoot`. Checked on the next release.
9. New build and evidence layout. Done: build output was already on scratch; `web/core/build.sh` now builds there too, the stale `m4check` to `m7check` folders are gone, and the gap findings, release checks and old release files (0.3.3 to 0.6.2) moved to `/mnt/store/parrotmetric/`, linked from the debug folder. README, the rules in `plans/missing-features.md` and `resources.md` are updated. dan-34 wasn't running to reply to.

## Before the next release

See [0.8](0.8.md) for the new tools, fixes and their checks.

- `./gradlew :model:jvmTest :shared:desktopTest` in full (SketchPicksTest wasn't run after item 2), `pmcore_tests`, `web/core/build.sh` and the web build.
- The F-Droid publisher's browser build finds the page at the new scratch path (item 8).
- By hand on desktop: dimension lines, arrows, leaders and angle arcs at a few zooms; dragging a number, undo, save and reopen; hover lighting what a dimension measures; snapping to a face's edges, ends, middles and centres, then editing the body upstream and checking the sketch follows; Project after a snap; the action row with names at 1280 and 1920 wide; the Sketch button with a flat face, a curved face, a plane and nothing picked, and N; Ctrl+Q with unsaved work.
- On the emulator or Fire HD 8: one line picked, Parallel from the Constrain list, then a second line; dragging a dimension number by touch, the sketch action row on a phone held both ways and on a tablet (unchanged), the Sketch sheet on a phone, Ctrl+Q doing nothing on Android.

Run 2026-12-17 on 7f705d1, logs in `/mnt/store/parrotmetric/evidence/release-checks/next/`, screenshots in `/srv/downloads/temp/debug/parrotmetric/before-release-next/`. Passed: Kotlin tests (model 140, shared 111), `pmcore_tests` (124 cases), `web/core/build.sh` and the web build, every desktop and emulator check above. The publisher's path matches its worktree name (`webbuild-parrotmetric`) on paper; the real check is the release's publish. Not run: the Fire HD 8 (the emulator stood in), a construction plane in the phone's Sketch sheet, a radius dimension on the phone.

Fixed from the checks: two lines picked, then Dimension, crashed (`picks.single()` in `SketchEditor.selectTool`, 45a6fde, test in `SketchPicksTest`); a radius showed only its number with no leader, and a dragged number aimed the leader off the arc (fc7c556, checked on desktop). Both are Kotlin only, so the web build needs redoing at release but not the browser core.

Small things seen, not fixed:
- An angle's number starts out over most of its arc and over the Horizontal badge on desktop.
- Fit can leave an angle number dragged far out cut off at the screen edge (phone).
- Undo was greyed out after one number drag on the phone, enabled after the next.
- Phone on its side: a dimension number sat over the "12 free" chip.
- The Ctrl+Q save ask on desktop is a plain Swing dialog, not in the app's style.

Seen while making the F-Droid screenshots (2026-12-17, emulator), not fixed:
- Sculpted meshes show dark scribbly edge lines along creases in the model view.
- In Drawing, after closing the Sheet panel the sheet stays small until you leave and reopen Drawing.
- Save as didn't change the design's title ("part6-bracket" stayed after saving as "Corner bracket").
- Pinch zoom didn't work in the model view with injected touches (it did in Sculpt); may be the injection.

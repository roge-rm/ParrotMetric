# Desktop and mobile UX

The work from the UX review of 2026-12-13. On desktop and in the browser the app feels like a phone app adapted over. The typing and keys underneath are good. What's wrong is the window, sizes, mouse handling and a few workflow snags. Do the milestones in order, one or more commits each. Screenshots from the review are `/srv/downloads/temp/debug/parrotmetric/ux-desktop-01.png` to `13.png`.

For how the code is laid out, how to build and the rules for text, read the top of `plans/missing-features.md`. Two rules matter here: never name other CAD programs anywhere, and run `python3 tools/gen_manual.py` after changing `manual/`.

Status: milestones 1 (except thumbnails), 2, 3, 4, 5 and 6 done. 1 to 4 are committed (46fcf4f, 8faebaa, 906caa9, 1b5002c and the snap commit after it), milestone 5 commits ff5d874 to c26e171, milestone 6 commits 5cc2f87 to e2328cf, milestone 7 commits c2ba7e3 onward, all compiled only. Milestone 3 was run once on desktop: shaders compile, hover shows on faces and edges, Ctrl+A in a field keeps the selection. The rest is only compiled.

How this work runs: one fresh `builder` agent per milestone, briefed with this file. It compiles desktop, wasm and Android (`heavy build ./gradlew :shared:compileKotlinDesktop :desktop:compileKotlin :webApp:compileKotlinWasmJs :app:compileDebugKotlin`, plus `:desktop:buildCore` after core changes) and doesn't commit. The main session reads the diff and commits.

Uncommitted import-panel work (ImportDraft in DesignEditor.kt and FeaturePanels.kt, model/ files, manual/07-meshes.md, its part of Manual.kt) isn't part of this plan and stays out of these commits. Split it out by rebuilding the index copy as HEAD plus the non-import changes (difflib on HEAD vs the working file, then `git update-index --cacheinfo`). Don't use `git apply --unidiff-zero` for it: it misplaced lines in 8faebaa, which doesn't compile on its own; 906caa9 fixes that. Before committing a split, compile the staged tree in a throwaway worktree under ~/.worktrees/ParrotMetric/.

Running the desktop app for a check: it runs on :0 now (see the bug below), but the window can take up to a minute to appear there while skiko waits on the desktop portal. Or use your own `Xvfb :NNN -screen 0 1600x1000x24 +extension GLX +render`, with xdotool and ImageMagick `import`.

## 1. Window basics

- A desktop menu bar (`MenuBar` in `desktop/.../Main.kt`):
  - File: New, Open, Open recent, Save, Save as, Import, Export, Versions, Quit.
  - Edit: Undo, Redo, Delete.
  - View: Fit, the standard views, Fullscreen, Phone or Large layout, Keys.
  - Help: Manual, Mouse and keyboard.

  Wire each one to the actions the logo menu and keys already use, with the same accelerators.
- Window title "Bracket - ParrotMetric", with "*" after the name when the design has changes not yet written to its own file. An untitled design shows "Untitled".
- Closing: the autosave stays. When the design has its own file and changes not written to it, ask Save, Don't save, Cancel. Untitled designs close without asking, as the autosave keeps them.
- Files dropped onto the window: .pmet opens it, and STL, OBJ, 3MF and STEP import into the open design (or a new one from the start screen). Do the same in the browser.
- File dialogs filter by type (.pmet for Open, the import types for Import).
- Ctrl+N, Ctrl+O, Ctrl+S and Ctrl+Shift+S work on desktop and in the browser where the browser allows it.
- Browser tab title follows the design name the same way.
- Recent designs on the start screen with small thumbnails, if there's a reasonable way to get one (saved into the file on save, say). Otherwise leave the list and note it here.

Done (not run by hand, only compiled): menu bar (`desktop/.../Main.kt`, reaches the shortcuts and sheets through `MenuBridge`), window and tab titles (`AppController.windowTitle`, `documentDirty`), close prompt (`saveDocument`), drag and drop on desktop and browser, file type filters (`PlatformFiles.open(types, ...)`, `ModelActions.importFile`), Ctrl+N and Ctrl+O on the start screen, browser keeps Ctrl+S and Ctrl+O. The accelerators in the menu are shown as text, not registered with the menu bar, so a key never runs twice. A design opened from a file on desktop now saves back to that file (unless a projects folder is in use).

Thumbnails: skipped. They need an image written into the .pmet on save and read for the list, and the projects folder list only has names and times. Do it with its own milestone if wanted.

## 2. Desktop sizes and words

- Desktop and browser start in the large layout. The automatic breakpoint goes by width only there (`ModelScreen.kt:410`). Phones and tablets keep the current rule.
- A compact size on desktop and browser: fields about 32dp, rows about 28dp, smaller padding and corners, for panels, parts list, menus and the start screen. Touch devices keep the current sizes.
- Right-click and dropdown menus use compact rows. Long menus (16 rows on a face, screenshot 7) get grouped with dividers.
- Small ✓ and ✕ in the panel header on desktop, so you don't scroll to Cancel and Done.
- Docked panels and the parts list fill the height of their column (no 400dp and 320dp caps when docked).
- Hints say "Click" when there's a mouse ("Tap the edges to round", "Tap an area of a sketch", the Emboss hint and the rest).
- Errors stay in the panel until fixed, not a toast that fades after 3 seconds.
- The start screen on desktop uses the width: recent designs beside the buttons, not one 420dp column.

Done (compiled only): `ModelScreen(pointer = true)` from desktop and web `Main.kt`; sizes in `ui/Sizes.kt` (`LocalSizes`, touch set as before and a compact set; `MenuRow` replaces `DropdownMenuItem`); the large layout goes by width alone with a mouse; `tap()` gives Click or Tap in hints; right-click menu groups with dividers; ✓ and ✕ in the panel header (compact only) with the Cancel and Done row hidden; docked panel and parts list lose their height caps; Done errors show in the panel (`panelMessage`) until the panel changes; the start screen is two columns from 720dp wide when a projects folder is in use. Other toasts stay. The manual's touch sections still say Tap.

## 3. Mouse

- Hover highlighting in the model: the face, edge or point under the pointer lights up before you click. Needs a pick on mouse move in `DesktopView` and the browser view.
- Hover highlighting in the sketch, in every tool (`SketchEditor.kt:240`).
- Sketch clicks follow the model: a plain click replaces, Shift or Ctrl adds. Touch keeps toggling (`SketchEditor.kt:358`).
- Right-click in the sketch opens a menu: constraints for the selection, Construction, Delete. Middle-drag pans.
- The model's right-click menu gets Edit step, Delete, Turn on/off and Rename for the picked body's step, and something useful with nothing picked (sketch on Top/Front/Right, Fit, Show all).
- The parts list gets a right-click menu (same as its ⋮ menu), and clicking a body selects it in the view.
- The drawing screen gets box select, a right-click menu and hover, sharing the model's handling.
- Ctrl+A in a text field selects the text and leaves the selection in the view alone.

Done (compiled only, the browser's core not yet rebuilt):
- Hover in the model: new core calls `hover(x, y)` and `selectBody(body, add)` (`jni.cpp`, `NativeCore`, `Core.kt`, bridge regenerated). The renderer keeps a hover pick and writes it into the selection textures as 100 against 255 for picked; the face and edge shaders light it a pale orange, and a hovered corner is drawn a little bigger. `ViewControls.hover` is called on mouse moves with no button and with -1 on leaving or pressing. `DesktopView.hover` gathers moves and picks on the GL thread at most every 16 ms, not while the view moves; the browser's `WebView` picks once a frame in its draw loop and only draws again if what's lit changed. Each pick draws the whole id pass and reads back an 11-pixel square, so on a big model a moving mouse costs up to one extra id render a frame. The browser needs `web/core/build.sh` run before release; an old core throws on `hover` and the view stops asking.
- Sketch: `SketchEditor.hovered` (hit test on every mouse move, in every tool), drawn in a lighter colour. A plain mouse click replaces the selection, Shift or Ctrl adds (`tap(..., replace)`), touch still toggles. Right-click without moving picks what's under it (Select tool) and opens `SketchMenu`: constraints, Construction, Delete. Middle or right drag pans.
- Model right-click menu: Edit, Turn on/off and Delete for the step that made the picked face or edge (`DesignEditor.pickedStep`, from the face name's `F<id>` prefix). With nothing picked: Sketch on Top, Front, Right, and Show all (`showEverything`, also shows hidden bodies) when anything's hidden. Rename is left for milestone 5, as steps have no rename yet. A right-click first picks what's under it unless it's already picked (core `menuPick`). Fillet with only a face picked opens with no edges and the face pick is dropped: that's how it was before this milestone (`openEdges` takes edges only).
- Parts list: right-click on a body or component row opens its ⋮ menu; a click on a body name selects the whole body in the view (`ModelActions.selectBody`), Shift or Ctrl adds; with a body tool open it still picks for the tool.
- Drawing: hover lights views, notes and dimensions; a mouse drag from nothing draws a box (`DrawingState.pickBox`); Shift or Ctrl click adds (`DrawingState.more`, `click`); several picked show "N picked" with Delete; right-click opens `SheetMenu` (Section, hidden lines, Change, Delete, Dimension, Note, Fit the sheet). It keeps its own gesture code; the box and hover follow the model's rules.
- Ctrl+A: the field keys skip the shortcuts when a chain field has focus as well as a `typing()` one, and the screen's key handler ignores keys while any field types. The path that dropped the selection in the review wasn't found in the code, so check it by hand.

## 4. Sketcher on desktop

- On large screens a compact toolbar along the top (or side) with labels and key badges, in place of the two bottom rows of 64dp tiles. Phones keep the bottom rows.
- The constraint row gets labels or tooltips with keys. Every IconButton gets a tooltip (Fit, Undo, Redo in the top bar too).
- Editing a dimension opens a field at the dimension. Enter sets it, Esc cancels. Phones keep the bottom card.
- History and parts stay visible while sketching on large screens.
- Snap markers that show what they snapped to (end, middle, centre, on a curve, level, upright), and dashed guide lines.
- More snaps: tangent, perpendicular, grid, and lining up with other points.
- Keys for the common constraints (coincident, parallel, equal, tangent, and the rest that fit).
- The C key switches to Circle while another tool is active (it didn't from Rectangle in the review).
- The manual says how clicking selects in the sketch.

Done (compiled only), first half: on the large layout with a mouse (`bigSketch` in `ModelScreen.kt`) the sketch has `SketchToolbar` along the top (every tool with its name and key badge, the style choices, then the action row with key badges, constraint menu items with their keys) and the bottom rows are gone; the bottom only holds the size, text and pattern sheets. The parts list is docked on the left and the history sits along the bottom, dimmed and not clickable (opening a step would drop the sketch). A dimension is typed in `DimensionPopup` at the dimension (or at what's picked), Enter sets and Esc cancels; phones keep the bottom card. `Tip` (`ui/Tooltips.kt`) gives the sketch and model top bars' icon buttons a tooltip with the key. Constraint keys and the tool keys are in `constraintKeys` and `sketchToolKeys` (`Shortcuts.kt`), all in the key list and manual. The C key failed from Rectangle because the just-drawn size's field had the keys: while that field is untouched (`placedUntouched`), a letter that is a shortcut now goes to the shortcut. Other tool keys go through the same path. The manual has the keys, the top bar and the clicking rules. Tooltips on the other screens' icon buttons (sculpt, sheets, drawing) are not added. Not run by hand.

Done (compiled only, tests run), second half: `SketchEditor.snap` now goes points (End, Centre), line middles, then from the last point of a line tangent to a circle or arc and square to a line, on a curve, level or upright with any point (the origin and the last point reach a full touch, others half), the old 4 degree level and upright rule from the last point, and last the grid (`gridStep`, set from the zoom with the grid's own 1-2-5 step, reach 0.3 of a step). `Snap.kind` (`SnapKind`) picks the marker; `drawSnapMarker` in `SketchOverlay.kt` draws a distinct shape and a small name beside it (name hidden in the touch magnifier), and level and upright get dashed guides to the point they line up with. Constraints on placing: HorizontalPoints or VerticalPoints with the point (Horizontal or Vertical on the line when it's the line's own start), OnCircle plus TangentJoin for tangent (TangentLine is redundant to the solver at the touching point), OnLine plus Perpendicular for square; the grid adds none. Pure helpers (`gridStepFor`, `onGrid`, `tangentPoints`, `footOnLine`) are in `SketchSnaps.kt`, tests in `SketchSnapTest`. Touch distances are unchanged. The old axis snap is now level or upright with the origin. No setting to turn the grid snap off yet.

## 5. Workflow

- F (Fillet) with a face picked rounds that face's edges, in place of opening with nothing picked.

- Top, Front and Right as their own toolbar buttons. Clicking a plane or flat face in the view and pressing the sketch key starts a sketch on it. The sketch dropdown offers "On selected" when a face is picked.
- Shell, Hole, Mirror, Pattern, Box and Cylinder come out of their dropdowns on the large layout.
- Enter in a panel field applies that field and keeps the panel open. Ctrl+Enter (or Enter on a field that didn't change) confirms the feature. Enter in the sketch with nothing being drawn doesn't finish the sketch; Ctrl+Enter does.
- Typed values preview as you type, after a short pause, when they parse.
- Fix: typing 40 into Box Width, Tab, Done left the box at 20.
- Picking another tool or history step with a panel open asks to keep or drop the open one, or keeps it as the default. No silent loss.
- Undo and redo work inside an open panel (undoing the panel's own changes).
- History on the large layout is a vertical list in the left column with Parts. Rename steps, drag to reorder where the model allows, drag the roll-back marker.
- Copy, paste and duplicate for history steps and sketch shapes. Ctrl+A selects all in the sketch.
- Delete removes the picked body's step or the picked feature in the model. Edit > Delete in the menu bar runs it too (it only does the sketch Delete for now).
- Keys mean the same in every mode where they can: fit the view is one key everywhere (V means Vertical in the sketch, so pick a key that's free in both). Look at E (extrude and extend) the same way.
- The drawing screen gets shortcuts (dimension, note, Ctrl+S, Ctrl+Y, ? for the key list).
- Sculpt mirror and the mask actions get keys.
- After finishing a sketch the view goes back to where it was before the sketch. A new body is framed so it isn't cut off (screenshot 4).

Done (compiled only, key clash test run), part 5a: F with only a face picked rounds that face's edges (new core call `faceEdges`, `jni.cpp`, `NativeCore`, bridge regenerated, so the core needs a rebuild and the browser's `web/core/build.sh`; an old browser core isn't asked since `Viewport.faceEdges` is only used with faces picked). Top, Front and Right, Shell, Hole, Mirror, Pattern, Box and Cylinder have their own toolbar buttons on the large layout (`Tools.ownButton`); the plane menu lists "On selected" while a plane or flat face is picked, and N sketches on it. Delete in the model removes the step behind the picked face or edge, or the picked construction plane (`DesignEditor.deletePicked`, one undo step); Edit > Delete reaches it through the "Delete" shortcut. Fit the view is Home (`fitKey`) or F6 in the model, sketch, sculpt and drawing; V no longer fits. E stays extrude in the model and extend in the sketch: Shift+E is Revolve, and no other letter is free in the sketch. The drawing screen has `drawingShortcuts`: D dimension, N note, Delete, Home or F6 fit, Ctrl+S, Ctrl+Z, Ctrl+Shift+Z or Ctrl+Y, and ? for its own key list (its text fields now count as typing). Sculpt: Shift+X, Shift+Y, Shift+Z mirror, Shift+M clear the mask, Shift+I invert it. Manual: keys section, screen and sketching pages. Still open from the milestone: the panel Enter, preview, undo, history list, copy and paste, view return after a sketch. Not run by hand.

Done (compiled only, `PanelHistoryTest` run), part 5b: Enter in a panel field applies it and keeps the panel open (`FieldChain.Field.pending` and `apply`, the handler in `ModelScreen.kt`); Enter with nothing typed, or Ctrl+Enter, is Done. Enter in the sketch with nothing being drawn does nothing, Ctrl+Enter finishes it. The touch number pad is unchanged (its ✓ still applies and closes the pad). A typed value goes into the draft 300 ms after the last key when it parses (`NumberRow(panel = editor)`, only for panel fields); the field keeps its text while the value comes back. The Box bug: a field's text only reached the draft on focus loss or Enter, and Done read the draft without asking the fields, so anything typed and not yet blurred was lost. Not reproduced by hand; now every `Field` registers with the editor and `confirmPanel` applies typed text first (`applyTypedFields`). Only fields typed into are applied, so Done doesn't round other values. Leaving a panel: `leavePanel` in `Tools.run`, `openHistory` and the history menu keeps a ready panel as a step, and for one that isn't ready asks "Keep editing" or "Drop it". Undo and redo with a panel open use `PanelHistory`: number field edits only (typing and its preview are one step, within a second); toggles and picks aren't undoable, and Undo does nothing once it's empty. A focused field keeps its own text undo. Manual and key list updated.

Done (compiled only, `StepOrderTest`, `SketchPasteTest` and `DesignFileTest` run), part 5c: on the large layout (not in the sketch, which keeps the dimmed bar) the history is a list under Parts in the left column (`ui/design/HistoryList.kt`): icon, name, line through it when off, red on error; click opens, double-click or the menu renames, right-click gives the menu (Edit, Rename, Duplicate, Copy, Paste, roll, off, delete), a drag moves the step, dragging the orange bar rolls back. Phones keep the bar, whose menu got Rename. Names: steps already had a saved name (the default label), so renaming replaces the feature with a copy under the new name (`DesignEditor.renameStep`, a JSON round trip through `DesignFile.copyOf`, a sketch keeps its own `Sketch`), and the model's right-click menu has Rename. Order: `design/StepOrder.kt` (`references`, `uses`, `usedBy`, `moveRange`, `moveStep`); a step can't pass what it uses or what uses it, steps that touch bodies keep their order among themselves (body labels come from the order), and a step stays on its side of the marker. One undo per move. Copy, paste and duplicate of steps: Ctrl+C, Ctrl+V and Ctrl+D (what's picked in the view, else the list's pick), the copy gets a new id and "name copy" and goes in at the marker (the end unless rolled back); menu bar Edit has Select all, Copy, Paste and Duplicate. Sketch: `SketchOps.paste` copies curves and lone points, between sketches too, with constraints wholly among them (not Fixed); `SketchEditor.copySelection`, `pasteSelection` (offset two grid steps, more each time), `duplicateSelection`, `selectAll`; Ctrl+A is skipped while a field types. Texts in a sketch aren't copied. Not run by hand; touch drag in the list may fight scrolling. Ctrl+D is the browser's bookmark key.

Done (compiled only, core rebuilt with `:desktop:buildCore`), part 5d: opening a sketch keeps the camera (`AppController.viewBeforeSketch`, from the first sketch if one opens from another), and Done, Ctrl+Enter or leaving the sketch (all go through `finishSketch`, so a cancelled one too) moves back to it with `setView`, as long as the design has bodies; a view moved in the sketch isn't kept. A model that grows past the view is framed in `Renderer::setBodies`: only when its box reaches past the last one and isn't fully in the uncovered part of the view (`render/view_fit.h`, `boxInView` and `boxGrew`, test `core/tests/view_fit_test.cpp` added to CMake but not run in the full core suite, the header was checked with a small g++ program). A box still in view, or a change that doesn't grow the box (a fillet while zoomed in), leaves the view alone; steps with `refit = true` (open, new, import) and the first body still frame as before. Doubt: a sketch drawn out past the model while a panel previews it may re-frame. Not run by hand.

## 6. Mobile

- The number pad never covers the field it's typing into or the fields above it; the panel scrolls so the field shows above the pad.
- Anything only reachable by long press gets a visible way too (chain select in a menu or button).

Done (compiled only; `padScrollDelta` and `padFits` have tests in `NumberPadTest`): the pad (`NumberPad.kt`) docks at the bottom right of the window when its field is in a `PadColumn` (the feature panel, `SheetFrame` sheets, the sketch's text and move/pattern cards, which on touch scroll up to 360dp with Cancel and OK outside the scroll). On the phone layout of the model screen (`LocalPadLift`, `rememberPadLift`) the bottom panels are lifted by the pad's height while it's up, so the panel with its Cancel and Done ends above the pad; that needs the window to leave 240dp above the pad (`padFits`), as with a 360dp wide phone upright (640dp tall) or the Fire HD 8 on its side; on a shorter window (a phone on its side) the pad floats beside the field as before. Elsewhere (sketch cards, the large layout) the column adds the pad's height as space at its end. On focus, Tab or next, the field scrolls itself above the pad (`padScrollDelta`, from the field's and the scroll area's window positions). Fields outside a `PadColumn` (the sketch's size card, dimension card, drawing sheet) keep the pad beside the field, as before. Long presses found: step chip (menu): each chip has a ⋮ button on touch; history list row drag after a long press: Move up and Move down in its menu on touch; long press on an edge for chain select (`ViewGestures`, Android `ModelView`): a Chain button in the selection chip on touch. Tooltips on hover or long press stay as they are, they only repeat a name. Desktop and mouse unchanged (compact sizes). Manual: screen page and the first page.

Chain: the Chain button in the selection chip adds the edges running on smoothly from every picked edge at once (core `chainSelection`, `ModelActions.chainSelection`), so it's tap an edge, then Chain. `ChainTap` is gone. The browser needs `web/core/build.sh` for it.

## 7. Later

- Drag handles in the view for extrude distance, press pull and fillet size. Done (compiled, unit test run): `ui/design/DragHandles.kt`, core `handlePlace`. No handle for Through all, Up to, surface extrudes, Chamfer, or Fillet's Start to end and Across.
- A mouse style setting with a few common orbit, pan and zoom layouts. Done (compiled, unit test run): `ui/MouseStyle.kt`, Settings screen when there's a mouse.

## Bugs found during the review

- On the hidden X server :0 the desktop window stays on the launch splash and never redraws, with GL and with `SKIKO_RENDER_API=SOFTWARE`. It runs fine on Xvfb. Fixed: :0 has no monitor, so it reports a refresh rate of 0, and skiko on Linux then limits frames to 0 a second. `desktop/.../Main.kt` turns skiko's vsync off when the rate is 0. Checked on :0.

## Left for later

- Undo inside a panel doesn't cover the Point and Axis kind rows (they also set what's being picked) or the joint slider.

## Before release

Run 2026-12-14, fixes in f88772f to the commit after 02db95b. Passed:
- unit tests, core tests, the web build
- the whole-diff review and the import panel review
- hand checks on desktop, browser and the phone emulator

Not run: the tablet checks (Move up and down were checked on the emulator in the Large layout, and smooth scrolling with the pad up wasn't checked) and Tab through the number pad on a phone. Fixed since, compiled and unit tested only: ✓ on the pad goes to the next number field in the same `PadColumn` (top to bottom, then left to right) and after the last one does Done and closes the pad; the sketch's Text and Move cards are lifted above the docked pad (`rememberPadLift` in `SketchBottom`, the scrolling part gives way so Cancel and OK stay on screen); on Android only key events from a real alphabetic keyboard switch to keyboard mode (`hardwareKey` on `ModelScreen`, `isHardwareKey` in `MainActivity`). Also fixed: with a panel open, the right-click menu's Sketch on goes through `leavePanel` as Repeat, the tools and Edit already did; choice rows in the panels (operation, kinds, planes, axes, toggles, Changes, Catch in, hole presets and the like) are in the panel's undo through `DesignEditor.choose` and `change` (`recordSettings` in `PanelHistory.kt`, which also puts back typed expressions); a sculpt still getting ready when another design is opened or a new one started is dropped once ready, before the other design comes in (`sculptLoad` in `AppController`).

Run once at the end, not per milestone: `./gradlew :model:jvmTest :shared:desktopTest`, the core tests (`pmcore_tests`, including the new `view_fit_test.cpp`, which hasn't run yet; the host core build needs OCCT found by CMake), `web/core/build.sh`, the web build, a reviewer pass over the whole diff, and hand checks on desktop, browser, the emulator and the Fire HD 8 (menu bar, drag and drop, hover, compact sizes, phone layout unchanged, number pad, Box Width 40, Tab, Done gives 40, Enter and Ctrl+Enter in panels, undo inside a panel, sketch snaps and markers, the dimension field, on a phone: open a panel with many fields (Box, Hole, Pattern) and a sketch's Text and Move cards, tap the last field and Tab through them, each shows above the pad and the panel scrolls back when the pad closes, abc and Back still work; the ⋮ on step chips, Move up and Move down in the list menu on a tablet, an edge picked then Chain, that Fire HD 8 scrolling stays smooth with the pad up; drag handles on Extrude from a sketch and from a face, a one-sided Cut, Press pull and Fillet, dragged past a failing value then undone, the wheel and right-click over a handle, and on Android that a handle drag doesn't also turn the view; each mouse style and the wheel toggle; `web/core/build.sh` also carries `handlePlace`; on a phone: ✓ in a Box or Hole panel walks down the fields and closes the pad after the last, a sketch's Text and Move cards keep Cancel and OK above the pad upright and the pad sits beside the field on its side, `adb shell input text 5` and typing with an on-screen keyboard leave the pad on; with a panel open, right-click Sketch on Top keeps or asks about the panel; in Extrude switch Join to Cut and Distance to Through all and undo each inside the panel, and the same for a hole's fit and size; start sculpting a big body and open another design before it's ready: the new design opens with no sculpt).

Also on a device with a Bluetooth keyboard or a Chromebook: keys still switch to keyboard mode.

This work ships as 0.7.0 (release 18, set in app/build.gradle.kts). At release, update the version and download table in README.md.

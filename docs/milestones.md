# Color Studio — milestones

The plan for building Color Studio, a Swing desktop app for analysing and
optimising a painter's palette. It builds on the `colorwheel` work.

**References**
- Feature write-up and mock-up: https://claude.ai/artifact/J3Lwo3KmE8UJqCUmQHe57z and
  `~/temp/Palette Studio — Swing UI layout - Main window.html`.
  Treat both as general guidance, not as a specification.
- Package layout and dependency rules: the sections at the end of this file.

**How to use this file:** tick tasks as they land. Each milestone ends with
something you can run, described under **Done when**. Update the status table
when a milestone starts or finishes.

## Status

| #   | Milestone                              | Status      |
|-----|----------------------------------------|-------------|
| M0  | Restructure and build setup            | Done        |
| M1  | Application shell and core plumbing    | Done        |
| M2  | Colour space panel and inspector       | Done        |
| M3  | Custom palette and gamut               | Done        |
| M4  | Mixing pane                            | Done        |
| M5  | Target and optimal-mix search          | Done        |
| M6  | Sessions                               | Done        |
| M7  | Image I: load, view, sample            | Done        |
| M8  | Image II: operations pipeline          | Done (UI not yet run by hand) |
| M9  | Image III: clusters and optimisation   | In progress |
| M10 | Polish and acceptance                  | Not started |
| M11 | Physical palettes                      | Done (drag and drop not yet run by hand) |

---

## M0 — Restructure and build setup

- [x] Set `pom.xml` to Java 17 (`<release>17</release>`)
- [x] Add FlatLaf dependency (Jackson already present)
- [x] Move `com.sandy.scratchpad.colorwheel` → `com.sandy.scratchpad.colorstudio.colorwheel` (all subpackages)
- [x] Move `resources/colorwheel/*` → `resources/colorstudio/colorwheel/*`; update `PaletteConfigReader.DEFAULT_RESOURCE`
- [x] Let `WheelGeometry` work for a resizable, non-square component (centre and radius taken from the component's bounds); keep the existing constructor working for PNG export
- [x] Create empty package skeleton: `core`, `model`, `io`, `image`, `ui`

**Done when:** the project builds on Java 17, and `ColorWheelMain` still
writes the same `colorwheel.png`.

Notes: rolled back from Java 21 to **Java 17** (`release 17`, compiler plugin 3.13.0, Lombok
1.18.28 unchanged). Built and tested on JDK 17. Output checked byte for byte: the moved
`ColorWheelMain` writes the same PNG as before.

## M1 — Application shell and core plumbing

- [x] `ColorStudioMain`, `StudioFrame` with nested `JSplitPane`s (roughly 40% / 35% / 320 px)
- [x] `StudioActions` registry: one `Action` instance shared by menu and toolbar (actions that don't work yet are disabled)
- [x] `StudioMenuBar` (File, Edit, View, Palette, Mix, Image, Window, Help), `StudioToolBar`, `StatusBar`
- [x] `ui.theme.ThemeManager`: Light/Dark toggle, `FlatLaf.updateUI()`, choice saved with `java.util.prefs`
- [x] Theme `.properties` with custom keys (`Wheel.background`, `Wheel.grid`, `Wheel.axis.<family>`, `Mix.warnBackground`, `Target.color`, …)
- [x] `model.StudioModel`, sealed `ModelEvent` and `ModelListener`
- [x] `model.command.StudioCommand` + an `UndoManager` connected to the Undo/Redo actions
- [x] Placeholder panels in each region

**Done when:** the window opens with its full layout, the theme switches
without a restart and survives a relaunch, and Undo/Redo are connected (still
disabled).

Notes: run `com.sandy.colorstudio.ColorStudioMain`. Actions for later milestones
are disabled, with a tooltip naming their milestone. Tests: `CommandStackTest`, `WheelGeometryTest`.

## M2 — Colour space panel and inspector

- [x] `colorwheel.WheelMapper`: hex/RGB → (r, θ, L), the reverse of `paletteAppearance`; unit test that converting each supply paint there and back gives the same values
- [x] `colorwheel.HueFamily`: the nearest of the six axes
- [x] `ColourWheelComponent` drawn as layers: background, frame (reuse `L0_WheelFrameLayer`), colours, selection ring + label
- [x] `WheelHitTester`: click to select, hover tooltip (name · r · θ), labels placed so they stay inside the wheel
- [x] `FilterBar`: name search, family chips, r ≥ slider, θ from/to (range wraps through ±180°), Labels checkbox, Reset
- [x] Filtered-out colours are dimmed, not hidden; header shows "N of M shown"
- [x] Wheel fill: Off | Hue anchors | From supply paints, with a Strength slider; built as a cached image on a background thread
- [x] `InspectorPanel` for paints: swatch, name, hex, family, r, θ, L
- [x] Status bar shows the supply count and the selected colour

**Done when:** all 45 supply paints appear on the wheel, and filtering,
selecting, the inspector and wheel fill all work in both themes.

Notes:
- **Reuse.** `L0_WheelFrameLayer` gained a `Style` (colours and font scale). The PNG export
  uses `Style.PRINT` and the studio passes theme colours. L1's label placement moved to the
  shared `colorwheel.layers.LabelPlacer`. The export PNG is still byte-for-byte identical.
- **Round trip.** `WheelMapper` sends every supply paint to RGB and back: r within 0.01, L
  within 0.001. θ comes back within 0.9° wherever chroma ≥ 0.04. Dark, low-chroma earths
  (Burnt Umber, Van Dyke Brown, Payne's Grey) come back 2–5° off, because 8-bit rounding
  moves the hue of a near-grey colour.
- **Name filter.** It uses `PaletteManager`'s fuzzy match, which covers plain substring
  matches and also tolerates typos.
- **Selection.** Selection, filter and view settings are view state: set directly on the
  model, not undoable. Colours are identified by id; a paint's id is its name.
- **Swatch colours.** Wheel dots use the export's display colour, which lifts dark,
  low-saturation paints so they stay distinguishable. The inspector swatch and hex show
  the paint's true colour.
- **Labels.** Label placement is greedy (from L1): with every label on, a few crowded spots
  still overlap (e.g. Scarlet Lake / Cadmium Red).
- **Tests.** `WheelMapperTest`, `HueFamilyTest`, `WheelFillTest`, `WheelFilterTest`.

## M3 — Custom palette and gamut

- [x] `core.palette`: `ColorRef` (sealed: `PaintRef` | `MixRef`), `CustomPalette`
- [x] `PaletteListPanel` + `PaletteCellRenderer`: header counts, sort by θ | r | custom, × to remove
- [x] Commands: add to palette, remove from palette, reorder (when sorted by "custom")
- [x] Inspector "Add to palette" button (reads "In palette" and is disabled once added)
- [x] Selection kept in sync across wheel, palette list and inspector
- [x] `core.gamut.ConvexHull` + `Gamut.contains`; unit tests
- [x] Gamut layer (dotted outline, faint fill) + "Achievable gamut" checkbox
- [x] `io.PaletteFile` (with `version`) + New / Open / Save palette; "unsaved" marker; Save / Discard / Cancel prompt on close

**Done when:** you can build a palette, see its gamut, undo and redo the
changes, save it, and reload it to the same state.

Notes:
- **Undo.** `CustomPalette` is an immutable value. Every edit is one `PaletteEditCommand`
  that swaps before and after.
- **Name.** The palette's name is not part of the palette value: it comes from the file, so
  undo never renames.
- **Unsaved changes.** "Unsaved" means the current palette differs from the last
  opened/saved one, so undoing back to the saved state clears the marker. Opening or
  starting a palette clears the undo history.
- **Colour ids.** A paint's id is its name; mix ids start with `mix:` (M4).
- **Opening files.** Members not in the supply are left out with a warning. Files from a
  newer format version are refused.
- **Saving.** Saves write a temp file and move it into place, so a failed save never leaves
  a half-written file behind.
- **Gamut.** The gamut is the convex hull of the members' wheel vectors. Its straight edges
  stay straight on screen, because the wheel's screen mapping is linear in the vector.
- **Shared actions.** "Add selected to palette" (⇧⌘A) and "Remove selected from palette" are
  shared actions in the Palette menu. The inspector button uses the same action and reads
  "In palette" once added.
- **Palette list.** Click × or press Delete / Backspace to remove a row. Drag to reorder
  only works with Sort: custom.
- **Tests.** `ConvexHullTest`, `GamutTest`, `CustomPaletteTest`, `PaletteFileTest`,
  `PaletteEditingTest` (43 tests in all).
- **Wheel gestures (added after M3).**
  - Click selects a paint.
  - Ctrl-click adds it to the palette.
  - Ctrl-Shift-click adds one part of it to the mixing pane (beeps if every well is taken).
  - Right-click opens a menu: add or remove from the palette, add to mix, show only that hue
    family, copy hex, copy name.
  - Every gesture also selects the paint.
  - The gestures go by the mouse button, not `isPopupTrigger()`, because on macOS
    Ctrl-click is also the right-click signal. On a Mac trackpad, two-finger click opens the
    menu.
- **Gamut fill (added after M3).** A new wheel-fill mode that fills only the inside of the
  achievable gamut (first with hue-anchor colours, now true colour; see below). It is the default. Showing the gamut selects it,
  choosing it shows the gamut, and hiding the gamut turns it off. Another fill mode can
  still be chosen while the gamut outline is showing.
- **Lightness slice replaces "From supply paints" (changed after M5).** The fill shows every
  hue and saturation at one lightness, a page through the colour solid, so the colour under
  the pointer is exactly what Option-Shift-click picks as the target. An L slider next to the
  fill choice sets that lightness, and it is the same value as the target's L slider in the
  mixing strip: moving either moves both, and picking a target moves the slice to its L (a
  target lighter or darker than the slider's 0.05–0.98 range keeps its own L). Over the slice,
  paints fade with their distance in lightness from it (solid at the slice's L, faintest 0.3
  away), so the ones that belong at that value stand out. Fill strength now defaults to 100%.
  Water stays part of the optimal-mix search by default ("Allow water"), and the Other recipes
  list now says "+ water, 85% strength" or "no water" for each result.
- **The search runs by itself; the target can be dragged (changed after M5).** Every new
  target starts a search 350 ms after it stops changing, so dragging the target's L slider
  runs one search, not one per step. Changing Up to / Prefer palette / Allow water searches
  again for the same target. Find optimal mix stays, to search again by hand. A plain press
  on the target ring grabs it: the ring follows the pointer (filled with the colour it would
  pick, kept inside the wheel), and letting go makes that point the target at the target's
  lightness, which starts the search. A click on the ring without moving selects what is
  underneath, as before. The pointer turns into a move cursor over the ring.
- **Family pills are multi-select (changed after M5).** Any number of family pills can be on
  at once, and a paint passes if it is in any of them (OR). The other filters (name, r, θ)
  still narrow the result (AND). "All" clears the selection, and turning every family on, or
  the last one off, also means all. Right-click → "Show only <family> paints" still picks
  just that one family.
- **True-colour fills (changed after M5).** "From supply paints" and "Gamut fill" are now
  true colour. Each pixel is coloured the way a paint at that (r, θ) would be, with r taken
  as a share of the strongest colour possible at that lightness and hue. The lightness is
  blended linearly over a triangulation of the colours (Delaunay, in wheel coordinates);
  beyond the outermost colours it carries on from the nearest outer edge:
  - **From supply paints** blends from the supply paints.
  - **Gamut fill** blends from the palette's colours (paints and mixes), inside the gamut.

  On each colour's spot the field is that colour. Over these fills the paint dots are drawn
  in true colour, so at 100% strength they melt into the field, leaving only their outlines.
  An earlier version used inverse-distance weighting, which left light and dark halos
  around paints whose lightness differs from their neighbours'. The triangulation removes
  them: lightness changes evenly between neighbouring colours and never goes outside
  their range. Faint seams can show along triangle edges.
  Hue anchors is unchanged: the ideal wheel at one lightness (L 0.75). The old supply fill,
  which blended saturated paints around the rim at L 0.75, is gone.

- **Not yet automated.** The file dialogs and the Save / Discard / Cancel prompt are modal,
  so the automated checks call the model and `PaletteFile` directly. Try them by hand once.

## M4 — Mixing pane

- [x] `core.palette`: `Mix`, `Ingredient`, `RecipeResolver` (direct recipe → supply percentages), cycle check, `MissingSources` (followed through nested mixes)
- [x] `core.mixing`: `MixingModel`, `WheelVectorModel` (default), `LinearRgbModel`, `MixResult`
- [x] `model.MixingState`: ingredients, name, selected model; the live mix exists only here
- [x] `MixingPanel`: model selector, Clear, `MixingBoard` (drawn as a painter's palette: wells with − / parts / + / share / ×, mixing zone, proportion bar, drop target)
- [x] Ingredients not in the palette: amber dashed row, ringed swatch, "Not in palette · + add"
- [x] `ResultBlock`: swatch, name field, hex · r · θ · family, two-level explanation, "Add to palette (+N sources)", Locate on wheel
- [x] Live-mix layer on the wheel; mix squares on the wheel; inspector Recipe box for mixes
- [x] Enable the `ADD_TO_MIX` action. It drives the Inspector "Add to mix" button, the wheel's Ctrl-Shift-click and its right-click menu item
- [x] Inspector "Add to mix"; drag and drop from the wheel or palette list into the mixing pane and the palette list
- [x] Mixes saved inside the palette file; r, θ and hex recomputed on load

**Done when:** you can mix paints and existing mixes, see the live result on
the wheel, and add the mix (and any missing sources) to the palette as one
undoable step. Recipes survive a save and reload.

Notes:
- **The pane is a painter's palette.**
  - Colours sit in wells along the top. Under each well are its parts (− / +, or scroll over
    the well) and its share. × removes it on hover, and clicking the well selects its colour.
  - A colour not in the palette has an amber dashed ring and a "+ palette" link.
  - The mixing zone in the middle shows dilution: the mix from all water (bare paper) on the
    left to straight from the tube on the right. The puddle marks the strength you're working
    at. Drag it, or scroll over the zone in 5% steps, to add or take away water.
  - Strength is part of the mix: the live colour, its wheel position, its name ("… (23%)")
    and saved mixes all carry it. The minimum is 5%.
  - Dilution uses Beer–Lambert (a pigment layer over white paper), so a thin wash fades towards
    the paper instead of greying. Some colours drift in hue as they thin (Burnt Sienna goes
    more orange), and "Why?" reports the drift.
  - On the wheel, the ingredient lines meet at a small ring (the tube-strength mix), and a
    dotted line carries on to the diluted live mix.
  - A proportion bar runs under the zone. A thumb hole on the left is decoration only.
  - This replaced the planned ingredient rows with sliders.
- **Result column.** Swatch and name field (empty means an automatic name such as
  "2 Ultramarine + 1 Burnt Sienna"), hex · r · θ · family, a one-line summary, and "Why?" for
  the details: hue shift from the main paint, how much saturation cancels and why, where
  lightness comes from, and the supply-paint percentages for nested mixes. Then "Add to
  palette (+N sources)" and "Locate on wheel".
- **Adding to the palette.** One undoable command adds the mix and any missing sources.
  Missing sources are followed into a nested mix only when that mix is itself missing, so a
  paint you removed on purpose isn't put back. A recipe already in the palette (same model,
  same proportions, so 4:2 counts as 2:1) reads "In palette".
- **Mixes live in `CustomPalette`.** It holds the members plus `mixes` (the definitions).
  Definitions that nothing needs are dropped automatically, which keeps undo exact. Cycles
  are rejected.
- **Nested mixes.** A nested mix enters its parent as its own resolved colour, worked out with
  its own stored model.
- **Mixing-pane state.** The pane is `MixingState` (wells, name, model) and is not undoable.
  If an undo removes a mix that is in a well, the well is emptied.
- **Wheel.** Palette mixes are rounded squares. The live mix is a diamond with dashed lines to
  its ingredients, thicker for more parts. "Locate" plays a shrinking-ring pulse. Mixes can be
  clicked, right-clicked (adds "Load recipe into the mixing pane") and dragged.
- **Drag and drop.**
  - Wheel → mixing pane or palette list.
  - Palette row → mixing pane.
  - Palette row → palette list (reorder, Sort: custom only).
- **Mix rows in the palette list (added after M4).** A mix row grows with its recipe: one
  line per ingredient, with a small swatch and its parts. The subline adds the strength when
  the mix is diluted. A mix whose name was made automatically from its recipe is titled
  "Custom mix", because the name would only repeat the lines below. A typed name is shown
  as is.
- **Editing saved mixes (added after M4).** The mixing pane can be linked to a saved mix:
  loading a recipe (right-click → Edit in the mixing pane, a double-click on a mix row, or
  Mix → Edit selected mix) or saving the live mix starts editing it. The result column then
  shows "Editing <name> · changed / no changes" and two buttons:
  - **Update "<name>"** writes the name, parts, strength and model into that mix as one
    undoable step. Mixes built on it change with it. It's disabled if the new recipe would
    use the mix itself.
  - **Save as new mix** keeps the original and adds the pane as another mix. The pane then
    edits the new one. A name that's taken gets " (2)" added.
  Pressing **Enter** in the name field renames the edited mix straight away, as its own undo
  step. Other pending changes (parts, strength, model) wait for Update. A blank name goes
  back to the automatic one.
  Right-click → **Rename…** renames a mix directly. An automatic name stays automatic when
  its recipe changes. If undo removes the edited mix, the pane stops editing but keeps its
  wells.
- **Double-click on the wheel (added after M4).** Double-clicking a paint or saved mix on the
  wheel adds one part of it to the mixing pane. The first click has already selected it.
  Ctrl-Shift-click still works, and the tooltip and menu hint now mention the double-click.
- **Board reshaped (added after M4).** No thumb hole. The board is a rounded slab with
  modest corners. The wells are rounded rectangles (about 1.45 : 1) in one straight row. The
  mixing zone spans the board's full inner width and has rounded-rectangle ends, not a
  stadium. The 0% and 100% points sit just far enough in that the puddle never crosses the
  edge.
- **Palette list right-click (added after M4).** Right-clicking a palette row opens the same
  colour menu as the wheel (`ui.common.ColorMenu`): add to mix, remove from palette, load a
  mix's recipe, show only that family, copy hex or name. The shortcut hints show only on the
  wheel.
- **Mix menu.** Add selected to mix (⇧⌘M), Load selected mix into the mixing pane, Add live
  mix to palette, Clear mixing pane.
- **Palette file.** Mixes are embedded (`id`, `name`, `model`, `recipe`). On load, a mix that
  uses a missing paint, or a mix built on one, is dropped and reported. Colours are always
  recomputed, never stored.
- **Tests.** `MixingModelTest`, `MixPaletteTest`, `MixingTest`, `DilutionTest`, `MixEditingTest`; 76 tests in total.
- **Not yet automated.** Drag and drop (like the modal dialogs) isn't covered by the automated
  checks. Try it by hand once.

## M5 — Target and optimal-mix search

- [x] `model.Target` (rgb, r/θ/L placement, source: wheel | hex | colour | image, label)
- [x] Option-Shift-click on the wheel sets the target (replaced the planned pick-target mode)
- [x] Target layer on the wheel; `TargetStrip` with mix error Δ (OKLab ΔE), Max paints, Prefer palette paints, Find optimal mix, × to clear
- [x] `core.mixing.OptimalMixSearch`: singles, pairs with parts 1–8, triples with parts 1–5, ratios reduced; costs for extra paints (λₙ) and non-palette paints (λₚ); checks a cancel flag
- [x] Runs on a background thread; the result fills the mixing pane (see the decision on undo below)

**Done when:** Pick target, then one click, shows the target and fills the
mixing pane with the search result.

**Notes**
- **Ways to set a target.** There are four:
  - **Option-Shift-click on the wheel.** On a paint or mix, the target becomes that colour. On
    empty space, it becomes that point (r, θ) at the current target's lightness. There's no
    separate pick mode, button or menu item.
  - **Hex:** type it in the strip and press Enter.
  - **Set as target:** on the right-click menu of any paint or mix.
  - **The image:** from M7.
- **Lightness of a wheel pick.** A point on the wheel has no lightness of its own. A pick takes
  the current target's L, or 0.65 for the first one. The strip's L slider changes L and keeps
  r and θ.
- **Target strip** (top of the mixing pane):
  - The target swatch with a magenta ring, where it came from, and its hex, r, θ, L and family.
  - The L slider.
  - "Live mix ΔE n · very close / close / far off".
  - The hex field and ×.
  - A second row: Up to 1–3 colours, Prefer palette colours, Allow water, and Find optimal
    mix. While a search runs, Find becomes a progress bar and Cancel.
  - After a search: **Other recipes ▾** (the next 5, with ΔE) and **↶ Mix before search**.
- **On the wheel:** a dashed magenta ring with four ticks around the target's colour, with no
  text label. A dotted magenta line joins it to the live mix, labelled with ΔE. The legend has
  a Target entry. The live mix diamond has no "Live mix" label either; the legend explains
  both.
- **A new case clears the target.** These count as starting over:
  - adding a colour to the mix (double-click, Ctrl-Shift-click, a menu, or a drop);
  - clearing the pane;
  - loading a saved mix into the pane.

  Each clears the target, the search results and "Mix before search". Tuning the mix
  (parts, strength, name, model), filling it from a search, and going back to the mix before
  the search all keep the target.
- **Search.**
  - **Pool:** every supply paint plus every mix in the palette.
  - **Model:** the pane's current model.
  - **Water:** each recipe is tried at its best strength, found by a coarse scan and then a
    golden-section search, and only for candidates that could still make the list.
  - **Cost:** ΔE×100 + 0.6 per extra colour + 1.5 per colour not in the palette (when
    "Prefer palette" is on).
  - **Results:** reported through the real model and 8-bit colour, so the ΔE in the strip
    matches the search's promise exactly.
  - **Speed:** about 2–3 s with 3 colours on all cores. With 2 colours it's near-instant.
  - **Cancelling:** changing the target cancels a running search.
- **Tests.** `LightnessFieldTest` (added with the true-colour fills), `OptimalMixSearchTest` (exact recipes found, water for pale targets, distinct
  alternatives, max colours, lowest terms, palette preference, cancel) and `TargetSearchTest`;
  99 tests in total.

## M6 — Sessions

- [x] `io.SessionFile`: `{version, paletteFile, mixing, target, search, view, filter, selection, image}`; holds no mixes
- [x] Open / Save session; session name and "unsaved" marker in the title bar and toolbar
- [x] View settings saved and restored: filters, fill mode and strength, gamut/labels toggles, slice L, palette sort, selection (clusters toggle comes with M9)
- [x] `io.Migrations` hook

**Done when:** saving and reloading a session gives back the same UI state.

Notes:
- **File.** `*.session.json`, written in one step like palette files. The palette path is
  stored relative to the session file when they share a root, so a folder holding both can
  be moved. `image` is written as null until M7 fills it. Unknown fields are ignored; enum
  names this version doesn't know (a fill mode, a family) fall back to the defaults.
- **What is saved.** The mixing pane (wells, parts, name, model, strength, and which saved mix
  it is editing), the target (colour, wheel position, where it came from), the search
  settings, the view (fill mode, strength, slice L, labels, gamut, palette sort), the filters
  and the selection. Search results aren't saved: Find optimal mix gets them again.
- **Opening** loads the session's palette first (asking about unsaved palette changes), then
  puts the rest back without starting a new case or a search, so the pane and target come
  back exactly as saved. A missing palette file, or pane colours that are no longer in the
  palette, are reported and left out.
- **Saving** a session first saves the palette if it has unsaved changes, since the session
  only names the palette file (an empty, untitled palette needs nothing).
- **Unsaved.** The title shows "<session> (unsaved) · palette <name> (unsaved)" and the
  toolbar shows the session; macOS marks the close button if either is unsaved. Changing the
  selection alone doesn't make a session unsaved. Open session and Exit ask Save / Discard /
  Cancel. File → Save session as… added.
- **Code.** `io.SessionFile`, `io.Migrations`, `ui.SessionDocument` (model ↔ session,
  open/save, unsaved tracking), `StudioModel.restoreSession` / `isRestoring` (the search runner
  ignores target changes made while restoring).
- **Tests.** `SessionFileTest` (round trip, relative path, versions, unknown fields) and
  `SessionRoundTripTest` (save from one model, open in a fresh one, same state; a typed target
  keeps its exact colour; missing mixes leave the pane; unknown names fall back). 108 tests
  in total.
- **Reopen at launch and everything in the session (added after M6).** The session opened or
  saved last is remembered, and the app reopens it at launch (if its file is gone, or it
  can't be opened, it is forgotten). Sessions now also keep:
  - the last search: its recipes in order (colours worked out again on open), and what
    "Mix before search" would put back, so Other recipes and Mix before search work after
    reopening;
  - the window: theme, column 1's share of the width, the palette column's width, the
    inspector's height and the image's share of column 2.
  The theme and panel sizes are saved with the session but, like the selection, changing
  them doesn't by itself mark it unsaved. `SessionDocument.Shell` (the frame) captures and
  applies the layout; `StudioModel.restoreSession` takes the saved results. 110 tests in total.
- **New session (added after M9 started).** File → New session (⇧⌘N) starts an untitled
  session as at a first launch: one empty Untitled palette, default settings, no target, no
  mix and no image. It asks Save / Discard / Cancel about the session, then about each unsaved
  palette. The window layout and theme stay as they are. The old session is forgotten as the
  one to reopen at launch. Code: `SessionDocument.newSession`, the `NEW_SESSION` action.
  Test: `NewSessionTest` (3); 263 tests in total.

## M7 — Image I: load, view, sample

- [x] `image.ImageDocument` (source path + cached render)
- [x] `ImagePanel` header (file name, pixel size, Open image…), `ImageCanvas` in a scroll pane
- [x] Tool rail + `CanvasTool` interface; Pan, Zoom (click / Alt-click, 5–800%), zoom −/+ buttons
- [x] `image.sampling.Sampler` (5×5 average in linear light) + Eyedropper + `SampleReadout` (swatch, hex, nearest supply paint and Δ)
- [x] Value (greyscale) view, which doesn't change sampled colours
- [x] Match sample (set as target) → image-sourced target + search
- [x] Image path saved in the session; missing image → prompt to relink

**Done when:** you can load a photo, zoom, pan and sample it, then click
Match sample to get a mix.

Notes:
- **Loading.** Open image… (⇧⌘I, header button or Image menu), or drop an image file on the
  panel. Anything ImageIO reads (PNG, JPEG, GIF, BMP); transparency goes over white. Loading
  runs in the background (a 3000 × 2000 JPEG took about 1 s) and the image opens fitted to
  the view. × in the header closes it.
- **Viewing.** The tool rail has Pick (the eyedropper, the default), Pan and Zoom, and the
  Value toggle. Zoom tool: click to zoom in on a point, ⌥-click to zoom out. Header: −, the
  zoom level, +, Fit (also ⌘=, ⌘−, ⌘0). The middle button pans with any tool; the wheel
  scrolls, and with Ctrl / Cmd zooms around the pointer. The range is 5–800% rather than
  25–800%, so a large photo can be seen whole. Below 100% a smooth copy is made in the
  background; above, pixels are drawn as crisp squares.
- **Value view** shows each pixel as the grey of the same OKLab lightness, so a yellow stays
  light and a blue goes dark. It is made in the background the first time (about 0.8 s for
  6 megapixels). Samples always come from the colour pixels.
- **Sampling.** Click or drag with Pick: the 5 × 5 average in linear light. The readout shows
  the swatch, hex, r, θ, L, family and position, the nearest supply paint and the nearest
  palette colour with their ΔE. The sample is marked on the image. Match sample (readout
  button or Image menu) makes it the target (source "Image sample at x, y"), which starts the
  search.
- **Session.** `image: {path, valueView, sampleX, sampleY}`, the path relative to the session
  file when it can be. Zoom and position are saved with the layout (presentation: they don't
  mark the session unsaved). A missing image asks Locate… / Continue without it; locating
  keeps the sample and value view.
- **Code.** `image.ImageDocument`, `image.sampling.Sampler`, `image.filter.ValueView` (no
  model / ui imports); `model.ImageState`, `model.ImageSample`, `StudioModel` image methods
  and `nearestSupplyPaint` / `nearestPaletteColour`, events `ImageChanged` and
  `ImageSampleChanged`, `Target.ofImage`; `ui.image.ImagePanel`, `ImageCanvas`,
  `SampleReadout`, `tools.CanvasTool` with `PanTool`, `ZoomTool`, `EyedropperTool`.
- **Tests.** `ImageDocumentTest` (flat and speckled sampling, value view, loading, bad
  files), `ImageSamplingTest` (sample, clamp, match, stale loads, saved samples), and a
  session test for the image. 120 tests in total.

- **Icon buttons (changed after M7).** Every action button that showed text is now an icon
  with its label in the tooltip: the toolbar, the theme switch, the image header and tool
  rail, the sample readout, the mixing header, the target strip, the result column, the
  inspector and the filter bar's Reset. Labels that change (Undo "…", Update "…", Add to
  palette (+1 source), In palette) keep the tooltip up to date. The same icons appear in the
  menus. `ui.common.Icons` draws 31 glyphs in a 16 × 16 grid with the theme's button colour,
  greyed when disabled. Not changed: the family pills and the "Why?" disclosure (they are
  filters and a toggle, not actions), the well − / + glyphs and the palette rows' ×.

- **Palette menu and the palette's own toolbar (changed after M7).**
  - **Palette menu:** New, Open, Save and Save as moved here from File (shortcuts unchanged:
    ⌘N, ⌘O, ⌘S). Then Add selected / Remove selected, and a new **Clear palette**.
  - **Clear palette** removes every colour and mix as one undoable step. It keeps the
    palette's name and file, unlike New palette, so the next save overwrites that file. It is
    disabled while the palette is empty.
  - **Toolbar:** the Custom palette panel has its own toolbar under its header with the same
    commands as icons: New, Open, Save, Save as · Add selected, Remove selected · Clear. The
    main toolbar no longer has the palette's New / Open / Save buttons.
  - **Code:** `StudioModel.clearPalette`, the `CLEAR_PALETTE` action, `PaletteListPanel` now
    takes the actions, and new glyphs `SAVE_AS` (floppy with a pencil) and
    `REMOVE_FROM_PALETTE`.
  - **Tests:** one new `PaletteEditingTest` case; 143 tests in total.

- **Autosave (added after M7).**
  - **Setting:** File → Autosave session: Off (the default), every 30 s, 1 min, 2 min or 5 min,
    or Custom… for any number of seconds (at least 5). It is an app preference, not part of a
    session.
  - **What it saves:** on each tick, the open session, but only if it has a file and unsaved
    changes (its own, or its palette's). A palette with a file is saved along with it.
    Layout-only changes (sizes, panels, theme) don't count as changes, as before.
  - **No dialogs:** an untitled session is left alone. An untitled palette with colours pauses
    autosave until it has been saved once, because that needs a file chosen. Nothing is saved
    while a modal dialog is open (e.g. mid Save as).
  - **Status bar:** shows "Autosaved study at 14:32:05", "Autosave paused: …" or "Autosave
    failed: …" on the right; there is no error dialog.
  - **Code:** `ui.Autosave` (timer, preference, menu), `SessionDocument.autosave` and
    `AutosaveResult`, `PaletteDocument.writeQuietly`, `StatusBar.showMessage`.
    `SessionDocument` gained a constructor that takes a `Preferences` node, so tests don't touch
    the app's last-session setting.
  - **Tests:** `AutosaveTest`; 142 tests in total.

- **Double-click toggles a colour in the mix (changed after M7).**
  - **Double-click** on a paint or mix on the wheel puts it in the mixing pane. If it is
    already there, the double-click takes it out: the whole well, all its parts. Like the
    well's ×, removing is tuning the mix, so the target stays.
  - **Ctrl-Shift-click** still adds one more part.
  - **Right-click menu** for a colour in the pane: "Add one more part to mix" and "Remove from
    mix" in place of "Add to mix". The wheel tooltip says which one a double-click will do.
  - **Code:** `StudioModel.removeFromMix` and `isInMix`, `ColorMenu.toggleInMix`.
  - **Tests:** one new `MixingTest` case; 136 tests in total.

- **Eyedropper matches straight away (changed after M7).**
  - **Pointer:** with Pick active, the pointer is a crosshair drawn white over black with an
    open centre, so it shows on any photo. The system crosshair is a thin black cross that
    vanishes on dark areas.
  - **Click:** samples the colour and makes it the target, so the search starts at once.
    Clicking another spot matches that spot. To match the same spot again (after the target
    was set elsewhere), click the marker.
  - **Match sample removed:** the button under the image and the Image menu item are gone,
    since a click already does it. `StudioModel.matchSample` stays: the eyedropper uses it.
  - **Drag:** over the sample marker the pointer turns into a move cursor. Pressing there grabs
    the marker without it jumping to the pointer; dragging moves it, with the readout
    following, and it stops at the image's edges. Letting go matches the new spot, so a drag
    runs one search. A drag that starts elsewhere on the image works the same way; a press
    beside the image does nothing.
  - **Search timing:** a new target colour (image sample, wheel pick or ring drag, hex, Set as
    target) now starts its search at once. Only a lightness-only change (the L slider or slice
    slider) still waits 350 ms for the slider to settle. This is
    `MixSearchRunner.lightnessOnly`.
  - **Code:** `CanvasTool.moved` (for hover cursors), `ImageCanvas.isOnSampleMarker`,
    `getSample` and `toImageCoords`, and `EyedropperTool`.
  - **Tests:** `EyedropperToolTest` and `MixSearchRunnerTest`; 135 tests in total.

- **Showing and hiding panels (added after M7).**
  - **View menu:** a tick item for each panel: Colour space ⌘1, Inspector ⌘2, Image ⌘3,
    Mixing ⌘4, Custom palette ⌘5. Show all panels is ⇧⌘0. The last visible panel can't be
    hidden.
  - **Maximize image:** a button at the right end of the image header, also in the View menu
    as Maximize image / Restore panels (⇧⌘↩). It hides every other panel so the image fills
    the window, and its icon turns into Restore, which brings back exactly the panels that
    were showing. Maximizing shows the image even if it was hidden. Showing any other panel
    while maximized also restores.
  - **How it works:** the split panes are rebuilt from the visible panels, so a hidden panel
    leaves no gap or divider. A column with one panel holds it directly; a column with none
    is left out. The column sizes the user set are remembered and put back when panels return.
    A panel that was hidden during a theme switch is refreshed when it comes back.
  - **Session:** the layout also saves `hiddenPanels` (panel names) and `imageMaximized`. Like
    the other layout values, they don't mark the session unsaved. Older sessions show every
    panel.
  - **Code:** `ui.StudioPanel`, `ui.PanelVisibility` (the rules, no Swing), and
    `StudioFrame.arrangePanels`, `rememberSizes` and `sizeColumns`. The actions are in
    `StudioActions` (`showPanels` keeps the ticks, enabled state and Maximize/Restore in step),
    and the header button comes from `ImagePanel.addMaximizeButton`. Glyphs `MAXIMIZE` and
    `UNMAXIMIZE` were added.
  - **Tests:** `PanelVisibilityTest`, plus two `SessionFileTest` cases. 129 tests in total.

- **Secondary toolbars and the Value study (added after M7).**
  - **Secondary toolbars:** narrow vertical columns to the right of the tool rail, each with a
    divider on its left, so they take width (spare) rather than height (scarce): the active
    tool's own toolbar (`CanvasTool.optionsBar()`; none of the current tools has one yet), then
    the value study's while it is on. The value study's column: "Values", the 2–9 buttons in a
    two-column grid, then each group's swatch and share, lightest at the top like a value scale.
  - **Outlining groups:** the study's swatches are toggles, any number on at once. Each chosen
    group's areas are marked on the image: a one-screen-pixel magenta line round each area
    (where it meets another group, or the image's edge) and sparse dots inside, every 6 screen
    pixels on a grid fixed to the image. Each dot is the colour under it moved 35% towards white
    (on dark colours) or black (on light ones, OKLab L > 0.6), so it contrasts slightly with
    whatever area it is on. Chosen groups are marked separately, so two that touch keep the
    line between them, drawn once (one pixel). The study gives a mask labelling each pixel's
    chosen group (made in the background); the canvas draws line and dots at screen resolution for the part in view,
    so the line stays thin at any zoom. Not part of the image: Save and Export leave it out. The
    choice is kept while the same study is redrawn (e.g. Value view toggled) and cleared when the
    groups change; it isn't saved with the session. Code: `ValueStudy.mask`,
    `image/filter/RegionOverlay`, `ImageCanvas.setOverlayMask`, `ImagePanel.refreshOutline`.
    Tests: two `ValueStudyTest` cases.
  - **Value study** is a view toggle, like Value view, not a tool, so it works with any tool:
    pick colours with the study showing. It sits on the rail above Value view and in the Image
    menu. When on, the image is shown in a
    few value groups, each drawn flat in its **median colour** (per-channel median of the
    group's pixels, which is the same in sRGB and in linear light). The toolbar picks 2–9
    values (3 by default: dark, midtone, light) and shows each group's swatch and share of the
    image; the tooltip gives the hex, L and lightness range. With Value view on,
    the groups are drawn in greys of the same lightness.
  - **Eyedropper with the study on:** a click picks the **median colour of the value group**
    under it (in colour, even with Value view on), not the 5×5 average. The readout says
    "median of Dark (1 of 3)" and the target is labelled "Value study: Dark (1 of 3) at x, y".
    Turning the study on or off, or changing the number of values, re-reads the sample (the
    readout follows) but doesn't change the target.
  - **Session:** `image.valueStudy` holds the number of values while the study is on (absent
    when off; older sessions open with it off). Like Value view, it counts as a session
    change. Opening another image keeps it. The last number used is also an app preference,
    for turning the study on afresh.
  - **Grouping:** by OKLab lightness in 256 bins, split into contiguous groups with the least
    within-group variance (exact multi-level Otsu / Jenks by dynamic programming). The breaks
    follow the image, so a low-key photo doesn't get an empty light group. An image with fewer
    distinct values gets fewer groups. 6 MP: about 0.4 s the first time, then about 0.15 s per
    change, in the background.
  - **Code:** `image.filter.ValueStudy`, `ImageDocument.valueStudy` / `valueStudyIfReady` (keeps
    the lightness bins and the last study), `ValueView.grey`, `ui.image.ValueStudyControls`,
    glyph `VALUE_STUDY`; `ImageState.valueStudy`, `StudioModel.setValueStudy`,
    `ImageSample.valueGroup`, `ImageDocument.studyFor`.

- **Save, Save as and Export the image (added after M7).**
  - All three write the **raster being shown**: the image, its value view or the value study
    (and, later, the M8 operations). In the image header (after Open) and the Image menu.
  - **Save image** writes over the image's own file, after a warning that it can't be undone.
    It is disabled while the original pixels are shown, since the file already holds them. A
    file type that can't be written (e.g. .tif) goes to Save as.
  - **Save image as…** writes a new file, which becomes the session's image, keeping the zoom,
    position, value view and sample position (the sample is re-read from the new pixels; the
    target stays).
  - **Export image…** writes a copy and changes nothing else.
  - Files are PNG, JPEG, BMP or GIF by extension (.png is added if none is given). The suggested
    name says what is in it (`dusk-values3.png`, `dusk-value.png`, `dusk-copy.png`). Writes run
    in the background through a temporary file, so a failed write leaves the old file whole.
    The status bar says "Saved …" / "Exported …".
  - **Code:** `ImageDocument.write` / `formatFor`, `StudioModel.replaceImage`,
    `ImagePanel.addStatusListener`, glyph `EXPORT`.
  - **Tests:** `ValueStudyTest` (8), two `ImageDocumentTest` cases, three `ImageSamplingTest`
    cases, one each in `SessionFileTest` and `SessionRoundTripTest`; 158 tests in total.

- **Several palettes, as tabs (added after M9 started).**
  - **Tabs:** the Custom palette panel has a tab for each open palette, under its toolbar. • marks
    unsaved changes; × closes the tab; the tooltip gives the file and colour count. The selected
    tab is the **active palette**: the list, the wheel, the gamut, the inspector, the mix
    search's "prefer palette", mixes and every Palette command work on it.
  - **New palette** (⌘N) opens an empty tab; **Open palette…** (⌘O) opens one or more files,
    each in its own tab (a file already open just comes forward). An untouched, empty Untitled
    tab is reused instead of left behind. **Close palette** (⌘W, also on the palette toolbar)
    closes the active tab, asking Save / Discard / Cancel if it has unsaved changes. Closing the
    last tab leaves an empty Untitled one. Save as refuses a file that is open in another tab.
  - **Undo:** each palette keeps its own undo history, and Undo / Redo follow the active tab.
  - **Switching tabs:** mixes belong to their palette, and mix ids repeat across palettes, so
    switching drops the previous palette's mixes from the mixing pane (paints stay), stops
    editing a saved mix, and drops search results and "Mix before search" states that use them.
    A selected mix is deselected.
  - **Quitting** asks about each palette with unsaved changes. The window's "modified" mark
    shows if any is unsaved; the title names the active one.
  - **Session:** `palettes` lists every open palette with a file, in tab order; `paletteFile`
    stays and names the active one, so older sessions (and older versions) still work. Opening
    a session reopens the tabs with the active one in front; if exactly those palettes are open
    and saved already they are kept, with their undo history. Saving a session first offers
    to save every unsaved palette; an empty Untitled tab is left out. Autosave saves every
    unsaved palette that has a file, and pauses while an untitled one has colours.
  - **Code:** `StudioModel.OpenPalette` (inner: value, saved value, name, file, `CommandStack`),
    `getOpenPalettes`, `getActivePaletteIndex`, `activatePalette`, `openPalette`,
    `closePalette`, `replaceOpenPalettes`, `findOpenPalette`, `paletteSaved(index, …)`,
    `addAllToPalette(index, …)`; event `OpenPalettesChanged`. The single-palette methods
    (`getPalette`, `getPaletteName`, `getCommands`, …) mean the active palette.
    `PaletteDocument.open(File)`, `close(index)`, `confirmDiscardAll`, `save(index)`,
    `writeQuietly(index)`; the `CLOSE_PALETTE` action; `SessionFile.Session.palettes` and
    `openPalettes()`.
  - **Tests:** `OpenPalettesTest` (6) and two `AutosaveTest` cases; 176 tests in total.

- **Window layout kept across launches (changed after M9 started).** Layout changes don't
  make a session unsaved, so a session file only had the layout from its last save, and an
  untitled session kept none. Now the layout (column and split sizes, hidden panels,
  maximize, theme, image zoom and position) is also written to the app's preferences on quit
  and put back at launch, after the last session reopens. The image's zoom and position come
  back only if the same session file is open again; otherwise the session's own are kept.
  Opening a session later still applies that session's layout. Code:
  `StudioFrame.rememberLayout` / `reopenLastSession`, `SessionFile.layoutToJson` /
  `layoutFromJson`, `Layout.withoutImageView`. Test: one `SessionFileTest` case; 177 in total.

## M8 — Image II: operations pipeline

- [x] `image.pipeline`: sealed `ImageOp` (Crop, RegionBlur, RegionPixelate, GlobalBlur, GlobalPixelate), immutable `Pipeline`, `PipelineRenderer` (cache per pipeline prefix; the canvas keeps caching per zoom)
- [x] `image.filter`: `GaussianBlur`, `Pixelate`, `ValueView` (pure raster functions, unit tested)
- [x] `image.region`: `Region` (rect | lasso polygon, in original-image coords), `RegionMask`
- [x] Tools: Crop (Enter applies, Esc cancels), Blur region, Pixelate region, Select region (lasso)
- [x] Operations strip: Blur σ 0–20, Pixelate 1–64 (apply to the selected region if one exists), Reset ops
- [x] Each op is an undoable command; ops saved in the session and replayed on load
- [x] Rendering on a background thread, can be cancelled

**Done when:** crop, blur, pixelate and lasso work, can be undone, and come
back after a session reload. The UI never freezes.

Notes:
- **Pipeline.** At most one Crop, always first; a new crop replaces it. Other ops apply in order to
  the cropped pixels; regions are in file pixels, so they stay put when the crop changes. Blur and
  pixelate work in linear light (blur: exact kernel up to σ 3, three box blurs above). Pixelate
  blocks sit on a grid fixed to the file. Region edges are anti-aliased.
- **Everything reads the result:** the eyedropper, value view/study, line sketch, clusters, Extract
  palette, Save / Save as / Export. The file is never changed (except Crop with Apply to file, which
  now keeps the blurs, moved onto the new file's pixels).
- **Rendering.** `ImageDocument.render` / `renderIfReady`; a crop alone is instant. `ImagePanel`
  renders pending ops in a SwingWorker (a newer change cancels it) and hands the result to
  `StudioModel.imageRendered`, which drops stale ones. Meanwhile the last result stays (or, after a
  crop change, the cropped original). The canvas keeps its zoom when a new render of the same size
  arrives. Header shows "· rendering…"; Save is disabled until done.
- **Undo.** The image has its own history (`getImageCommands`). Edit → Undo / Redo use
  `getUndoStack()`: the image's after an image edit or a press in the image panel, the palette's
  after a palette edit or a press in any other panel; falls back to the other if one is empty.
- **Tools.** One **Blur / pixelate region** tool: drag a rectangle (⌥: lasso); on release it becomes
  the selection and is blurred or pixelated, as the tool panel's Blur | Pixelate switch says. **Select
  region**: drag a lasso (⌥: rectangle). With either, a click on the image or Esc clears the
  selection. The selection is drawn as a dotted line (black and white dots, visible on any colour).
- **Tool control panel** (`ToolControlPanel`, a column between the tool rail and the image):
  one collapsible section, under a shaded title bar, per thing with settings, in order: the active tool's (Crop; Blur / pixelate for both region
  tools), then Value study and Line sketch while they are on. Folded sections are app preferences;
  the panel scrolls if tall and hides when empty. It replaced the strips above the image and the
  columns beside the rail (`CanvasTool.controls()` replaced `topBar()` / `optionsBar()`; the
  `*Bar` classes became `OperationsControls`, `ValueStudyControls`, `LineSketchControls`).
- **Blur / pixelate section:** [Blur | Pixelate] switch (what a drag applies) · Blur σ slider ·
  Pixelate block slider · a line saying whether the sliders act on the selection or the whole image ·
  Undo, Redo, Undo all. Apply, Clear selection, Reset operations and Undo all are in the Image menu. Undo all undoes every image
  step (Redo steps forward again); Reset removes blurs and pixelation as one step, keeping the crop.
- **Closing a section:** each title bar has a close (×) button beside the fold chevron. A closed
  section stays hidden while it is still wanted, and comes back once it has gone away and is asked
  for again (another tool picked, or the view turned off and on).
- **Grid section:** while the grid is on, the panel has Columns, Rows and Line colour, applied and
  saved as they change (`GridControls`; the Grid options… dialog is gone: the menu item now turns the
  grid on and reopens its section, `ToolControlPanel.reopen`).
- **Line sketch smoothness** (0–10, app preference, default 0): 0 inks edge pixels as found; above
  0 the lines are traced into paths (`LineSketch.trace`), each point is Gaussian-averaged with its
  neighbours along the path (σ = 0.8 · k px per 1000 px of the image; ends fixed, loops wrap;
  `LineSketch.smooth`) and drawn anti-aliased. Finding edges (`LineSketch.edges`) is cached per
  detail in `ImageDocument`, so changing smoothness only redraws (`LineSketch.draw`). Export names
  gain `s<k>`, e.g. `-sketch5s4`.
- **Centred image.** When the image is smaller than the view the canvas draws it in the middle;
  events are shifted to the image's corner as they come in and painting as it goes out, so tools and
  `toImage` / `toCanvas` are unchanged (`ImageCanvas.marginX/Y`).
- **Live sliders.** Moving a slider applies at once (while dragging, after a 150 ms pause; and on
  release) to the selection, else the whole image. It changes that area's existing blur (or
  pixelation) in place rather than adding another; σ 0 / 1 px removes it. Consecutive changes to the
  same area merge into one undo step (`ImageEditCommand.Slot`, `addEdit`); `StudioModel.adjustBlur` /
  `adjustPixelate`. Apply (Image menu) does the same with the slider where it is. Mode, σ and block size are app
  preferences.
- **Session.** `image.crop` as before plus `image.ops` (`{op, sigma|block, region: {rect|lasso}}`);
  unreadable entries are skipped. Selection isn't saved.
- **Tests.** `GaussianBlurTest`, `PixelateTest`, `RegionMaskTest`, `PipelineTest`,
  `ImageOperationsTest`, `RegionToolTest`, two `SessionRoundTripTest` cases; 241 tests in total.
- **Not yet done:** the new UI hasn't been tried by hand; M9 clusters still use the whole result,
  not just the selection.

## M9 — Image III: clusters and optimisation

- [x] `image.analysis.ColourClusters`: k-means in OKLab (k 3–16, default 10) on the whole image (cropped / region pixels wait for M8)
- [ ] Extract clusters; clusters layer on the wheel (hollow diamonds, red ring when outside the gamut); Image clusters checkbox
- [ ] Coverage line: "N / k image clusters inside the palette gamut", updates live
- [x] `core.mixing.PaletteOptimiser` (greedy, weighted by cluster size, scored by best-mix ΔE) + `ui.image.ExtractPaletteDialog`

**Done when:** extracting clusters from a photo puts them on the wheel, the
coverage figure follows palette edits, and Optimise palette suggests paints.

Notes:
- **Extract palette… (image header button, Image menu).** Finds the supply paints that best
  mix the image's main colours. Settings: Paints to suggest (1–12, default 6), Image colours
  (3–16, default 10), and "Build on the current palette (N paints)", shown when the palette has
  paints, which keeps them and suggests the ones that complement them. It runs in the
  background with a progress bar and starts again 0.4 s after a setting changes. The settings
  are app preferences.
- **What it shows.** The suggested paints in the order they were picked (most useful first),
  with the palette's own paints above them when building on it. Each image colour is shown with
  its share, the best mix from the final paints (swatch, ΔE, recipe with parts and strength;
  ΔE over 5 in red), and a summary: weighted mean ΔE (and the palette's own figure before).
- **Using it.** "Add to “name”" adds the new paints to the active palette (the selected tab)
  as one undo step. "Add to…" (shown when more than one palette is open) lists the other open
  palettes; the chosen one becomes active and gets the paints. "New palette" opens a new,
  unsaved tab named "<image> palette" with the paints (the active palette's own ones too when
  building on it). "Build on" always means the active palette. The status bar confirms each.
- **Scoring.** A colour's error is the ΔE of the best recipe the paints can make (as in the mix
  search: up to 3 colours, parts 1–8 / 1–5, water, λn), capped at 25 so an unreachable colour
  doesn't swamp the rest. Weighted by the colour's share. Greedy: each step adds the paint
  that lowers the weighted mean most, trying only recipes that use it
  (`OptimalMixSearch.bestWith`). It stops early when the next paint would gain under 0.15.
  This scores real mixes instead of gamut set cover, so it also accounts for lightness and
  for mixes that fall short inside the gamut. Only supply paints are suggested, not palette
  mixes.
- **Speed.** 10 colours, 8 paints from the 45-paint supply: about 5 s; clustering 0.2 s. Uses
  all cores.
- **Not yet:** the clusters layer on the wheel and the live coverage line.
- **Tests.** `ColourClustersTest` (4), `PaletteOptimiserTest` (5, including `bestWith`), one
  `PaletteEditingTest` case; 168 tests in total.

- **Perspective guides (added during M9).**
  - **What it does:** a view toggle like the grid (tool rail, Image menu, ⇧⌘P). It finds the
    image's vanishing points and draws, for each in its own colour (red, green, blue, amber): a
    fan of guide lines from the point across the image (parallel lines for a point at
    infinity), the straight lines found that run to it with dashed traces carrying them on to
    it, and a marker: a ring in the image, or an arrow at the nearest place on the edge for a
    point off the image. The estimated horizon is a dashed yellow line. Lines have a faint dark
    halo. Not part of the image: Save and Export leave it out; hidden while cropping.
  - **Perspective section** (tool panel): what was found ("3 vanishing points from 309 lines"),
    a row per point (swatch, tick to hide it, line count, where it lies: "off to the left, at
    −460, 397", "at infinity: lines stay upright"); Find up to 1–4 points; Shortest line 1–10%
    of the longer side (both search again); Guide lines per point 0–40; Lines found, traced to
    their point; Horizon; Opacity. All app preferences; on/off and hidden points are not saved
    with the session.
  - **Lines:** the image is reduced to 1000 px, greyed, lightly blurred, Sobel gradient. Edge
    pixels pointing the same way (within 22.5°) are grown into regions, strongest first (the
    core of LSD); a region long (≥ the shortest line), thin (4 : 1) and well filled (45%)
    becomes a segment along its weighted main axis. A region that fails is grown again at
    11.25° and 5.6°, which splits an edge from a neighbour it ran into (the sea line from the
    wave crests under it).
  - **Points:** sequential RANSAC in homogeneous coordinates (so points at infinity come
    naturally): two length-weighted segments meet at a candidate, scored by the length of the
    segments pointing at it within 2°; refined by weighted least squares (smallest eigenvector,
    Jacobi), up to three rounds. Its segments are then taken out and the search repeats. A point
    needs 5 segments not all on one line, and 8% of the first point's support. A point within
    12° of one already found, as a camera (focal 1.5 half-sizes) sees them, is the same one and
    dropped. Farther than 60 half-sizes counts as at infinity. Fixed seed: same image, same points.
  - **Horizon:** through the two best level points (not the verticals' point: one above or below
    the image), or through a single one square to the verticals; refused if steeper than 30°.
    But if a level edge spans 30% of the width (a sea or plain horizon) and every level point
    still fits at least 60% as well when moved onto it, that edge is the horizon and the level
    points are moved onto it (searched along it in 0.1° steps out to infinity, in order, each
    claiming its lines). In a building photo the level points' sharp positions fail that test,
    so a long frontal edge can't take over.
  - **Speed:** about 0.2–0.5 s for a 1–2 MP photo (up to ~1 s with the horizon search), in the
    background; a new image, render or detection option cancels it.
  - **Code:** `image.analysis.VanishingPoints`; `ui.image.PerspectiveOptions`,
    `PerspectiveControls`, `PerspectiveGuides` (painting, Liang–Barsky clipping),
    `ImageCanvas.setPerspective`, `ImagePanel.refreshPerspective`; glyph `PERSPECTIVE`.
  - **Tests:** `VanishingPointsTest` (6: one-point, two-point with verticals and horizon, sea
    horizon with a point off the image, blank, cancel, eigenvector), `PerspectiveGuidesTest` (3).
  - **Not yet run by hand** in the app.

- **Perspective: types, fine tuning, moving and locking points (added during M9).**
  - **Perspective type** (Auto / 1-point / 2-point / 3-point). Auto is the search as before, up to
    "Find up to" points (that spinner is greyed out for the others). 1-point sets aside lines
    within 3° (or twice the tolerance) of level or upright, the planes facing the viewer, finds one
    point, and draws the horizon level through it. 2-point puts the verticals' point straight up
    at infinity (its lines are taken out even when too few to show it, so slightly leaning
    verticals can't make a false third point), then finds two level points. 3-point finds the
    verticals' point among lines within 30° of upright only, then two level points.
  - **Fine tuning** (folded away under "▸ Fine tuning"): line angle tolerance 0.5–6° (2°), edge
    sensitivity 0–100% (80% = the old Sobel threshold of 20; 0% → 80, 100% → 5), lines needed per
    point 3–20 (5), smallest gap between points 4–30° (12°), lens Wide angle / Normal / Telephoto
    (focal 0.8 / 1.5 / 3 half-sizes), and Defaults. Detection sliders search again when let go.
    Changing only how the points are found reuses the lines found (only the shortest line and
    the sensitivity change those). All app preferences.
  - **Moving a point:** drag its marker on the image (the pointer becomes a hand over it). A point
    in or off the image moves with the pointer; a point at infinity turns to the direction from
    the image's centre to the pointer. Its lines and the horizon follow live. When let go it is
    locked there; the status bar says where and how many lines run to it. A press on a marker
    takes it rather than going to the tool; Shift-drag still pans.
  - **Locking:** each point row has a Lock tick. Locked points stay put through Search again and
    any change of settings, keep their number and colour (slot), and the search finds the others
    around them (a locked point counts towards the type's points; the verticals' rule is skipped
    if a locked point is the verticals'). With a locked level point the visible-horizon rule is
    skipped, and the horizon goes through the locked points first. Locked points have a square
    marker (or a white-outlined arrow) and "· locked" on the canvas and in their row. Unlock all
    lets them go and searches again. Locks belong to the image file at its size: they survive
    blur and pixelate, and are dropped for another image or a crop. Not saved with the session.
  - **Code:** `VanishingPoints.Settings` / `Type` / `Lens` / `Lock`, `detect( …, Settings, locks, … )`
    (also from known segments), `move`, `lock`, `locks`; `Point.locked`; `PerspectiveOptions`
    holds the `Settings`; `PerspectiveControls.Listener`; `PerspectiveGuides.marker` / `markerAt`
    / `dragTo`; `ImageCanvas.setPerspectiveDragListener`; `ImagePanel` keeps the locks.
  - **Tests:** 10 more in `VanishingPointsTest` (each type, a lock in its slot, moving, tolerance,
    sensitivity, support, settings, known lines) and 5 more in `PerspectiveGuidesTest` (grabbing,
    dragging, locked markers, options saved, controls); 278 tests in total.
  - **Not yet run by hand** in the app.

- **Export with guides (added during M9).** Export image… shows an **Include guides** tick
  beside the file list while the grid or the perspective guides are showing (on by default,
  remembered). It draws them into the exported copy as they are shown: grid lines; guide
  lines, found lines and traces, horizon and markers, without hidden points, at the chosen
  opacity. They are drawn as on a view of about 1000 px, so in a larger image the lines,
  markers and labels scale up to match (×4 for a 4000 px image) and never come out thinner
  than on screen. Transparency is kept. The status bar says "Exported x.png with the grid and
  perspective guides". Save and Save as never include them, so the image in use stays clean.
  Code: `ui.image.ExportGuides`, `ImageCanvas.paintGrid( g, grid, w, h, width )` (shared with
  the screen), `getGrid` / `getShownPerspective`, `ImagePanel.exportImage`. Test:
  `ExportGuidesTest` (6); 284 tests in total. Not yet run by hand.

## M10 — Polish and acceptance

- [ ] Go through the acceptance checklist in the write-up (layout, both themes)
- [ ] Responsiveness: no UI freeze over 100 ms during search, fill rendering or image ops
- [ ] Keyboard shortcuts for menu actions; tooltips
- [ ] Confirmation when removing a paint that a palette mix uses

**Done when:** the acceptance checklist passes.

---

## M11 — Physical palettes

- [x] `core.physical`: `PaletteDesign` (parts in mm: body, well, mixing area, hole), `Arrangement` (colours in wells, puddles), `DesignTemplates`
- [x] `CustomPalette.arrangements`: several per palette, undoable, saved in the palette file
- [x] `io.DesignFile`, `io.DesignLibrary`: the user's designs, one `.physical.json` each in `~/.colorstudio/physical-palettes`
- [x] `ui.physical`: `PaletteRenderer`, `PhysicalView` + `ArrangementCanvas` beside or below the list, `PaletteDesigner`
- [x] Mixing pane: the result is a footer, so the board has the full width

Notes:
- **Own copy.** An arrangement embeds its design (without the tracing photo), so a palette file stands
  alone. Saving a design updates the active palette's arrangements that use it, as one undo step. Other
  palettes get it from the physical palette menu, "Use the latest version of its design".
- **Ids.** Designs and their parts keep their ids through edits, so colours stay in their wells. Paint
  in a well that was deleted, or a puddle no longer on a mixing area, is dropped.
- **Members only.** An arrangement only shows palette members. Dropping another colour in a well adds it
  to the palette in the same undo step; removing a colour from the palette empties its wells.
- **Ticks.** With the physical view on, the list ticks (or hides, if asked) the colours on the arrangement
  being shown, not on the palette's other arrangements.
- **Dragging.** Well to well moves (swapping with what is there), Alt copies. Mixing areas take only mixes.
- **Designer.** Crosshairs, and parts being drawn, moved or resized, snap to the sides and centres of
  other parts (6 px), before the 1 mm grid. Align works on the box around the selection; same width /
  height follow the part selected first; distribute makes the gaps equal. A drawn part takes the shape
  of the last of its kind drawn or changed, or the one set in "Draw as". A circle stays round when resized.
- **File format.** `arrangements` is an optional field, written only if there are any; the version stays 1.
  An older Color Studio opens such a file but loses the arrangements if it saves it.

---

## Decisions

| Date       | Decision |
|------------|----------|
| 2026-12-10 | Mock-up and write-up are guidance, not specification. |
| 2026-12-10 | Supply = existing `palette.json` (`name, r, theta, L`); paint id = name; hex is always computed. |
| 2026-12-10 | Reuse the colorwheel code; move it to `colorstudio.colorwheel`. |
| 2026-12-10 | Kubelka–Munk dropped. Models: wheel-vector (default) and linear-RGB. Distances in OKLab ΔE. |
| 2026-12-10 | Mixes live only in the custom palette. The live mix is mixing-zone state. Sessions hold no mixes. |
| 2026-12-10 | Java 17 (first set to 21, then rolled back). Use language features up to 17 only: records, sealed types, `instanceof` patterns; no pattern-matching `switch` or record patterns. |
| 2026-12-10 | Wheel-vector model: a mix's lightness L is the parts-weighted average of its ingredients' L. |
| 2026-12-10 | Mixing pane drawn as a porcelain palette: one row of rectangular wells, a full-width mixing zone, no thumb hole; wells for the colours; the mixing zone shows the mix thinned with water, from all water to straight from the tube. |
| 2026-12-10 | The mixing pane edits a saved mix after loading or saving it: Update writes changes in place (one undo step), Save as new keeps the original. Two mixes may never share a recipe, so Save as new needs a changed recipe, not just a new name. |
| 2026-12-10 | Supply-paint and gamut fills are true colour: wheel position plus lightness interpolated over a Delaunay triangulation of the colours they are built from. Dots over them are true colour too. The 2D wheel can't show every lightness, so between colours the field is an estimate. |
| 2026-12-10 | Optimal-mix search treats water as part of the recipe: each candidate is tried at its best strength (5–100%). |
| 2026-12-10 | A search result fills the mixing pane without an undo step, since the pane isn't undoable. Instead, "↶ Mix before search" brings back what the pane held before the first result, even after trying alternatives. |
| 2026-12-10 | ΔE is OKLab Euclidean distance, shown ×100 (about 2 is just noticeable). Search costs are in the same units: λₙ = 0.6 per extra colour, λₚ = 1.5 per colour not in the palette. |
| 2026-12-10 | No pick-target mode: Option-Shift-click on the wheel sets the target directly. The target and live mix carry no text labels on the wheel. |
| 2026-12-10 | Adding a colour to the mix, clearing the pane or loading a saved mix starts a new case and clears the target. Tuning parts, strength, name or model keeps it. |
| 2026-12-10 | A wheel-picked target takes its lightness from the previous target (0.65 at first) and has an L slider. |
| 2026-12-10 | Dilution is part of a mix (strength, 5–100%), modelled with Beer–Lambert over white paper. Saved mixes store it (`"strength"`, written only when below 1). Same recipe at another strength is a different mix. |
| 2026-12-10 | "Add to palette" follows missing sources into nested mixes only when the nested mix is itself missing. |
| 2026-12-10 | Layout: the Inspector sits under the colour space (column 1, a wide strip about 150 px tall). The custom palette takes all of column 3. The app opens maximized. |
| 2026-12-10 | Action buttons are icon-only; the label (and any description) is the tooltip. Icons are drawn in Java2D (`ui.common.Icons`), so there is no icon library and they follow the theme. Menus show the same icons next to their text. |
| 2026-12-10 | Image zoom range is 5–800% (fit can go below 25% for large photos). The image's zoom and position are saved with the session layout; its file, value view and sample count as session changes. |
| 2026-12-10 | The app reopens the last session at launch. Sessions also save the last search's results, the theme and the panel sizes; the theme and panel sizes, like the selection, don't count as unsaved changes. |
| 2026-12-11 | Palette file commands live in the Palette menu and on the palette panel's own toolbar, not in File or the main toolbar. Clear palette is undoable and keeps the palette's file. |
| 2026-12-11 | Match sample is gone: an eyedropper click matches; clicking the marker re-matches the same spot. |
| 2026-12-11 | Autosave is an app preference (off by default). It saves only a named session with unsaved changes (and its palette if that has a file), never asks anything, and reports in the status bar. |
| 2026-12-11 | Double-click on the wheel toggles a colour in the mixing pane (adds it, or removes its whole well). Ctrl-Shift-click adds a part. Removing keeps the target. |
| 2026-12-11 | An eyedropper click (or the release of a marker drag) sets the target, and a new target colour is searched at once; only lightness-only changes wait 350 ms. |
| 2026-12-11 | Any panel can be hidden (View menu); the image can be maximized to fill the window and restored. Panel visibility is saved with the session layout and, like panel sizes, isn't an unsaved change. |
| 2026-12-11 | Image tools can have a secondary toolbar under the image header. Value study is a view toggle (like Value view), usable with any tool, with its own secondary toolbar while on; with it on, the eyedropper picks the group's median colour. It is saved with the session (number of values, or absent when off). It (2–9 values, default 3) groups pixels by OKLab lightness with an optimal (Jenks/Otsu) split and draws each group in its per-channel median colour. |
| 2026-12-11 | Save / Save as / Export image write the raster being shown. Save overwrites the image file (with a warning); Save as switches the session to the new file; Export only writes a copy. |
| 2026-12-11 | Extract palette scores paints by how close their best mixes come to the image's main colours (weighted by share), not by gamut set cover. It suggests supply paints only. It can build on the current palette, and its result is added to the active palette or starts a new unsaved one. |
| 2026-12-11 | Several palettes can be open, one tab each; the selected tab is the active palette that everything else uses. Each keeps its own undo history. Switching tabs drops the previous palette's mixes from the mixing pane and results. Sessions list every open palette with a file (`palettes`) and keep `paletteFile` for the active one. |
| 2026-12-11 | Shift + left drag pans the image with any tool, like the middle button (tools never see it). |
| 2026-12-11 | Value-study swatches are multi-select toggles; chosen groups are outlined on the image as an overlay (not saved, not in the session). |
| 2026-12-11 | The window layout is also kept in the app's preferences, written on quit and applied at launch over the reopened session's (image view only for the same session). Image secondary toolbars are vertical columns beside the tool rail. |
| 2026-12-11 | Image ops: one crop, first; regions in file pixels; ops in linear light; everything (sampling, studies, saving) reads the result. The image has its own undo history; Edit → Undo follows the panel last worked in. Reset operations keeps the crop. |
| 2026-12-10 | Sessions save the selection but it doesn't count as an unsaved change. Saving a session saves unsaved palette changes first. Restoring a session never starts a search. |
| 2026-12-11 | Layout: the image takes column 2's full width; mixing and the custom palette share one row under it (palette on the right, keeping its width). Image tools' settings live in a tool control panel beside the rail (titled, foldable, closable sections) instead of strips and side columns. |
| 2026-12-11 | The main toolbar is gone (it held only Open / Save session, Undo / Redo, Find mix and the theme switch, all in the menus; the session name is in the window title). View → Main toolbar and its preference went with it. |
| 2026-12-28 | Wheel labels are a choice of Off / Palette / All instead of a checkbox. Palette and All also name the palette's mixes. Sessions store it as `labelMode`; without one, the old `labels` flag means All or Off. |
| 2026-12-28 | On the wheel, the custom palette's paints get a double border (a gap, then a ring in the paint's own colour) and are drawn over the other paints. Mixes keep their squares, which already set them apart. |
| 2026-12-28 | The wheel and the physical palette export as pictures drawn afresh at 2400 px, not screenshots, so they don't depend on the window size. Both leave out the selection ring; the wheel keeps its current view settings and theme, the palette is on white. |

## Open questions

- None at the moment.

## Package layout

```
colorstudio
├── colorwheel   wheel maths + existing PNG export (WheelGeometry, WheelColorModel, WheelMapper, HueFamily, layers, palette = supply)
├── core         domain + maths, no Swing: color, palette, physical, mixing, gamut
├── model        StudioModel, MixingState, Target, Selection, ViewSettings; event; command
├── io           Jackson DTOs: PaletteFile, SessionFile, DesignFile, DesignLibrary, Migrations
├── image        no model/ui imports: ImageDocument, pipeline, region, filter, sampling, analysis
└── ui           StudioFrame, actions, theme, common, wheel(+layers), image(+tools), mixing, inspector, palette, physical
```

Dependency rules: `colorwheel ← core ← model ← ui`; `io → core`; `image → colorwheel, core.color` only.
Other packages use `image` only through `ImageDocument` and its value types. Panels never
talk to each other: they listen to `StudioModel` and change it only through commands.

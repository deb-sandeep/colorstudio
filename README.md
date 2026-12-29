# ColorStudio

A Swing desktop app for analysing and optimising a painter's palette. Place
your supply paints on a colour wheel, build custom palettes and see their
achievable gamut, mix colours on a virtual porcelain palette, let the app find
the best recipe for a target colour, and study reference photos (value
studies, line sketches, colour sampling) to decide which paints a painting
needs. Originally incubated in the Scratchpad project.

![Color Studio main window](docs/images/overview-light.png)

*The main window: colour space and inspector on the left; the reference image,
mixing pane and custom palette on the right. A colour sampled from the sky has
become the target, and the optimal-mix search has filled the mixing pane with a
recipe that matches it (ΔE 0.3).*

## Features

### Colour space: the paint wheel

![Colour wheel with the lightness-slice fill and labels](docs/images/wheel-slice.png)

- All 50 supply paints are placed on a wheel by **saturation (r)** and
  **hue (θ)**, with six hue-family axes (Blue, Violet, Red, Orange, Yellow,
  Green). Hover for name · r · θ; click to select.
- **Filters:** fuzzy name search, multi-select family pills, an `r ≥`
  slider and a θ range (which can wrap through ±180°). Filtered-out paints are
  dimmed, not hidden.
- **Wheel fills**
  - *Gamut fill* shows the true colours your palette can reach, inside its
    gamut.
  - *Lightness slice* shows every hue and saturation at one lightness, a page
    through the colour solid. Paints fade by their distance from that
    lightness.
  - *Hue anchors* shows the ideal wheel.
  - *Off*.
- **Palette paints** have a double border, an outer ring in the paint's own
  colour, so they stand out from the rest of the supply.
- **Export:** the panel's export button (or File → *Export colour space
  image…*) writes a 2400 px picture of the wheel with its current fill, filters,
  labels and theme. The selection ring is left out.
- **Labels:** *Off*, *Palette* (only your palette's paints and mixes) or *All*.
  The selected colour is always named.
- **Achievable gamut:** the convex hull of the palette's colours, drawn as a
  dotted outline.
- **Gestures:**
  - Ctrl-click adds a paint to the palette.
  - Double-click toggles it in the mixing pane.
  - Option-Shift-click sets the target colour.
  - Right-click gives a colour menu.
  - You can drag colours to the mixing pane or the palette.
- **Inspector:** swatch, name, hex, family, r, θ, L and, for mixes, the
  recipe. Buttons add the colour to the palette or the mix.

### Custom palettes

<img src="docs/images/palette.png" alt="Custom palette list" width="320" align="right">

- Build a working palette from supply paints and your own mixes. Sort it by θ,
  r or a custom order: choose *custom* and drag the rows to arrange them.
- Lay it out on a **physical palette** like your own, shown beside or below the
  list. Drag colours into its wells (the same colour can go in several) and drop
  mixes on its mixing areas. Placed colours are ticked in the list, and can be
  hidden to see what is left. One palette can have several such layouts, saved in
  its file.
- **Export** the physical palette as a picture, 2400 px on its longest side, with
  every colour named in its well: the export button above it, or the File menu.
- Draw your own physical palettes, to scale, in the **palette designer**: body
  parts, wells, mixing areas and thumb holes, as rectangles, ovals or circles, freehand or traced over a photo.
  Designs are kept in `~/.colorstudio/physical-palettes`.
- A mix row lists its recipe: each ingredient with its swatch and parts.
- **Several palettes at once**, one tab each. The selected tab is the active
  palette that the wheel, gamut, search and commands use.
- Each palette has its own **undo/redo** history.
- Palettes are saved as JSON with a format version. Unsaved changes are
  marked, and closing asks Save / Discard / Cancel.
- **Clear palette** removes every colour as one undoable step.

<br clear="right">

### Mixing pane

![Mixing pane](docs/images/mixing.png)

- The pane is drawn as a **porcelain painter's palette**:
  - Colours sit in wells, with − / + for parts and each well's share.
  - In the mixing zone you drag the puddle to dilute, from *all water* to
    *straight from the tube*.
  - A proportion bar runs under the zone.
- **Two mixing models:** wheel-vector (the default) and linear RGB.
  **Dilution** uses Beer–Lambert, a pigment layer over white paper, so washes
  fade towards the paper instead of greying.
- **Live result:**
  - Swatch, hex, r, θ and family.
  - A plain-language summary ("Moderate violet… the hues partly cancel…").
  - A **Why?** breakdown of hue shift, saturation loss and where the lightness
    comes from.
- The live mix is drawn on the wheel as a diamond, with lines to its
  ingredients.
- **Add to palette (+N sources)** saves the mix, plus any paints it needs, as
  one undoable step. Mixes can be nested, edited in place (*Update*) or forked
  (*Save as new mix*).

### Target and optimal-mix search

- Set a **target colour** in any of these ways:
  - Option-Shift-click on the wheel.
  - Type a hex value.
  - Use *Set as target* on any colour.
  - Click the reference image with the eyedropper.
- The **search** tries single paints, pairs (1–8 parts) and triples (1–5
  parts), each at its best water strength. Results are scored by OKLab ΔE,
  with small costs for using more paints or paints outside the palette.
- It runs in the background on all cores (about 2–3 s for 3 colours) and
  starts by itself when the target changes. The best recipe fills the mixing
  pane, with:
  - **Other recipes ▾**, the next five alternatives with their ΔE;
  - **↶ Mix before search**, which puts back what the pane held before.
- Options: up to 1–3 colours, *Prefer palette colours*, *Allow water*.

### Reference image tools

![Value study](docs/images/value-study.png)

- Open a photo (PNG, JPEG, GIF or BMP), or drop it on the panel. Zoom from 5%
  to 800%, pan, and fit to the view.
- **Eyedropper:** samples a 5 × 5 average in linear light. The readout gives
  hex, r, θ, L, family, and the **nearest supply paint** and **nearest palette
  colour** with their ΔE. A click makes the sample the target, which starts
  the search.
- **Value view:** a greyscale view by OKLab lightness.
- **Value study:** splits the image into 2–9 value groups with an optimal
  (Jenks/Otsu) split. Each group is drawn in its median colour. Click a
  group's swatch to outline its areas on the image. With the study on, the
  eyedropper picks the group's median colour.
- **Line sketch:** an edge drawing of the image, with adjustable detail and
  smoothness. It can show over a faded copy of the image.
- **Grid overlay** with set columns, rows and line colour, for transferring a
  drawing.
- **Perspective guides** (⇧⌘P): finds the image's vanishing points (up to 4)
  and draws guide lines running to each, in its own colour, with the lines it
  found traced on to their point and the estimated horizon. A point can lie in
  the image, off it (an arrow on the edge points to it) or at infinity
  (parallel guides).
  - Choose the perspective: Auto, 1-point, 2-point (verticals kept upright) or
    3-point (a verticals' point found among the steep lines).
  - Fine tuning for natural subjects: line angle tolerance, edge sensitivity,
    lines needed per point, the smallest gap between points, and the lens.
  - Drag a point's marker to move it; it is then locked. Lock any point, and
    Search again finds the others around it.
  - Set the shortest line used, the guides per point and their opacity; hide
    any point.
- **Operations pipeline:**
  - Crop, which has ratio presets.
  - Blur and pixelate, applied to the whole image or to a rectangle or lasso
    region.
  - Each step is undoable, and the operations are saved with the session.
  - Everything reads the processed image: sampling, studies and exports.
- **Save / Save as / Export** writes the image as it is shown (for example the
  value study or the line sketch). The grid and perspective guides are left
  out, except that Export offers **Include guides** while they are showing,
  which draws them into the copy, scaled to the image's size.

![Line sketch](docs/images/line-sketch.png)

### Extract a palette from an image

![Extract palette dialog](docs/images/extract-palette.png)

- *Extract palette…* clusters the image's main colours (k-means in OKLab).
- It then suggests the supply paints whose **mixes** match those colours best,
  weighted by how much of the image each colour covers. It can build on your
  current palette, suggesting only the paints that complement it.
- For each image colour it shows the best recipe and its ΔE.
- Add the suggestions to an open palette, or start a new palette with them.

### Sessions, layout and themes

![Dark theme](docs/images/overview-dark.png)

- **Sessions** (`*.session.json`) save everything you were working on:
  - the open palettes;
  - the mixing pane and target;
  - the last search results;
  - the filters, view settings and selection;
  - the image, with its operations, studies and sample.

  The last session reopens at launch. **Autosave** can run every 30 s to
  5 min, or at a custom interval.
- **Light and dark themes** (FlatLaf), switchable without a restart.
- **Flexible layout:**
  - All panels are resizable.
  - Any panel can be hidden from the View menu (⌘1–⌘5).
  - The image can be maximized to fill the window (⇧⌘↩).
  - The layout is remembered across launches.
- Icon toolbars with tooltips, keyboard shortcuts, and a status bar for
  autosave, save and export messages.

## Build and run

    mvn clean package                  # runs the tests, builds target/ColorStudio-1.0-bin.{tar.gz,zip}
    mvn -Dmaven.test.skip=true package # skip the tests

The distribution unpacks to `ColorStudio-1.0/` with a `colorstudio` launcher
script and a `lib/` folder. Requires Java 17+.

Local install: `cs-deploy-app` builds and installs into
`~/softwares/bin/ColorStudio-1.0` (previous install kept as `.bak`); `cs`
launches it.

Design notes and progress: `docs/milestones.md`.

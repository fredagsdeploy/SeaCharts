# SeaCharts Requirements

This document tracks requirements. Update it whenever scope changes. Read before making new changes.

## MVP (Iteration 1)

- Load S-57-derived GeoPackage (`.gpkg`) files from `charts/` directory. (GeoJSON support retained for legacy.)
- Assume CRS84 (lon/lat) input; project to Web Mercator for rendering.
- Pan/zoom interactive map in Compose Multiplatform (Android + Desktop).
  - UI overlays (e.g., scale bar) must respect platform safe areas using `windowInsetsPadding(WindowInsets.safeDrawing)`.
- Render baseline layers with correct z-order:
  - Coastline `COALNE` (lines)
  - Administrative/caution areas like `ADMARE`, `CTNARE` (polygons)
  - Meta overlays `M_VDAT`, `M_NSYS` (polygons; optional toggle)
  - Selected point features: `BCNSPP` (beacons), `BOYLAT` (lateral buoys)
- Styling (S-52-inspired, simplified):
  - Distinct fill/line styles for areas/lines
  - Basic vector symbols for buoys/beacons; color reflect `COLOUR`/`CATLAM` where available
  - Basic point labels using `OBJNAM` where present
- Spatial index per layer (R-tree) and per-zoom tile cache
- Geometry simplification by screen tolerance per zoom
- Performance: aim for smooth interaction (~60 FPS) on desktop and mid-range Android
 - UI overlay elements must not intercept gestures intended for the map; map gestures must remain responsive under overlays.

## Non-functional

- Cross-platform via Kotlin Multiplatform; shared logic for data, projection, indexing, styling, and rendering commands
- No network requirement; read-only local data
- Memory bound: keep active viewport feature memory under reasonable limits via culling and tiling

## Nice-to-have (Backlog)

- Full S-52 symbol catalog and conditional symbology
  - Initial layer-specific styles: `COALNE`, `LNDARE`, `CTNARE`, `SLCONS` (submarine cable/line), `RECTRC` (recommended track) in magenta, `PIPSOL` (pipeline) in brown, `TOPMAR` in black; extend mapping incrementally
- Safety contour logic for depth-related layers
- Advanced label placement with collision avoidance and line/polygon labels
- Incremental/background loading and tile prefetch
- Night/dusk palettes and user-selectable themes
- Offline packaging of chart sets and updates
- World wrap handling and anti-meridian robustness

## Data and schema notes

- Files inspected include: `COALNE.json`, `BCNSPP.json`, `BOYLAT.json`, `CTNARE.json`, `M_VDAT.json`, `M_NSYS.json`, `DSID.json`
- Common attributes: `OBJL`, `SCAMIN`, `BCNSHP`, `CATSPM`, `BOYSHP`, `CATLAM`, `COLOUR`, `INFORM`, `NINFOM`, `VERDAT`, `MARSYS`, IDs like `LNAM`
- Some layers provide `crs.name = urn:ogc:def:crs:OGC:1.3:CRS84`

## Out of scope (for MVP)

- ECDIS-accurate portrayal per S-52 (full spec)
- ENC exchange set management; updates/patches
- Soundings, tide/current predictions
- Route planning and AIS



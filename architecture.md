# SeaCharts Architecture

This document tracks the application architecture for the SeaCharts renderer. It includes diagrams and responsibilities per the Single Responsibility Principle (SRP). Keep this file updated as the design evolves.

## High-level architecture

```mermaid
graph TD
  subgraph "App Layers"
    UI[Compose UI\n+    - Map Canvas\n+    - Safe-inset Overlay (Scale Bar)]
    VM[MapViewModel / Controller]
    R[Renderer Skia via Compose]
  end

  subgraph "Core"
    VP[Viewport & Projection]
    S52[S-52-inspired Portrayal & Styling]
    SYM[Symbol Catalog SVG/Canvas paths]
    LAB[Label Placement]
    TILE[Tiling & Level-of-Detail]
    RTree[Spatial Index]
    SIMP[Geometry Simplification\n(RDP over mil.nga.sf.Point)]
  end

  subgraph "Data"
    CP[ChartProvider]
    GL[GeoJSON Loader okio + kotlinx.serialization]
    C[Tile/Feature Cache]
    FS[Local Store: charts/]
  end

  FS --> GL --> CP --> RTree
  CP --> TILE
  RTree --> TILE
  VP --> TILE
  TILE --> R
  S52 --> R
  SYM --> R
  LAB --> R
  C <--> CP
  UI --> VM --> VP
  VM --> R
```

## Render flow (pan/zoom)

```mermaid
sequenceDiagram
  participant User
  participant UI as Compose UI
  participant VM as Map VM
  participant VP as Viewport
  participant Prov as ChartProvider
  participant TI as Tiler/Index
  participant Ren as Renderer

  User->>UI: Pan / Zoom
  UI->>VM: gesture events
  VM->>VP: update camera (center, zoom)
  VM->>Prov: request bbox+scale features
  Prov->>TI: query spatial index
  TI-->>Prov: visible features by layer
  VM->>Ren: render(viewport, features, styles)
  Ren->>Ren: order, symbolization, labeling
  Ren-->>UI: draw to canvas
```

## Modules and responsibilities (SRP)

- Core Geometry/Projection: Web Mercator projection, viewport math, world wrapping where applicable.
- Spatial Index: Build and query per-layer R-tree from GeoJSON features.
- Tiling & LOD: Logical tiles per zoom; screen-tolerance simplification and caches per zoom.
- Portrayal: Layer ordering, visibility rules, simple S-52-inspired styles for points/lines/polygons.
- Symbol Catalog: Minimal vector symbols for MVP; expandable to full S-52.
- Labeling: Basic point labels for MVP; collision avoidance later.
- Data Loader/Provider: Streaming parse of GeoJSON files from `charts/`, yielding features per bounding box.
- Renderer: Compose Multiplatform Canvas (Skia) drawing commands; batching by layer and style.
- UI/ViewModel: State (center, zoom), gestures, and render orchestration.

## Data assumptions (validated)

- Input format: GeoJSON FeatureCollections grouped by S-57 object class (e.g., `COALNE`, `BCNSPP`, `BOYLAT`, `CTNARE`, `M_VDAT`, `M_NSYS`, etc.).
- Coordinate reference: `crs.name = "urn:ogc:def:crs:OGC:1.3:CRS84"` (lon/lat == EPSG:4326 axis order). We will project to Web Mercator for rendering.
- Common S-57 properties observed: `OBJL`, `SCAMIN`, `BCNSHP`, `CATSPM`, `BOYSHP`, `CATLAM`, `INFORM`, `NINFOM`, `VERDAT`, `MARSYS`, plus feature identifiers (`RCID`, `LNAM`, etc.).

## Layer ordering (initial MVP)

1. Land/areas (if available) and coastline (`COALNE`) as base.
2. Administrative/caution areas (`ADMARE`, `CTNARE`).
3. Meta layers (`M_VDAT`, `M_NSYS`) for context if enabled.
4. Lines/contours (as available).
5. Point features (buoys `BOYLAT`, beacons `BCNSPP`, etc.), with simple symbols and optional labels.

## Performance and caching

- Build spatial indices once at startup (or lazily per file) and cache per zoom tile.
- Simplify geometries using a screen-space tolerance proportional to zoom.
- Batch draw calls by style to minimize state changes.
- Target 60 FPS in typical viewport sizes on desktop and mid-range Android devices.

## Platform considerations

- Shared Kotlin Multiplatform module contains: data loading, indices, projection, portrayal rules, renderer commands.
- Platform code handles windowing, gestures, and permissions (Android) via Compose Multiplatform.



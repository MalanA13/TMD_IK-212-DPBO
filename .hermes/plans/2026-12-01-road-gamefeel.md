# Eco Warrior — Road and Game-Feel Pass

## Goal
Make the current road gameplay readable and comfortable before expanding side-scene art. Preserve Java Swing/Java2D, MVP, world rules, asset pipeline, 800×700 viewport, and 800×2400 world. Road, enemy-base horizon, and roadside assets are three visual layers of one projected scene, not three separate perspective systems.

## Phase boundary
This pass covers road projection, deployment/input consistency, road-to-base alignment, debug diagnostics, and compact gameplay HUD/card layout. Do not redesign or add roadside art yet. Review phase result before the separate roadside-art pass.

## Evidence and resolved regressions
- `WorldProjection` is the shared curved-road projection and inverse pointer mapping. Pixel review confirmed gate opening and road centerline align within about 2 px at the horizon; apparent road-side imbalance was perspective/curvature, not geometry error.
- The original card selection mismatch came from five-card hit-test geometry versus six rendered/keyboard slots. Renderer and hit-testing now share six `getCardBounds` rectangles; tests cover card edges, gaps, costs, troop order, turret, hotkeys and cancellation.
- Placement preview and deployed entities use the same projected foot anchor. Troop/turret footprints use their distinct heights; accepted lane matches presenter muster margins.
- Roadside ground grid was competing with road; reduced line opacity to 4.5%. Visual review: road remains focal and six-card deck is readable.
- Selected placement showed three overlapping labels (`PANGKAL PASUKAN`, `TITIK RALLY`, `SIAP`). Removed redundant rally label and moved status badge beside ghost; refreshed screenshot shows no collision.
- F3 diagnostics remain opt-in. Debug marker bounds and road/base geometry are visible; test now asserts toggling F3 does not mutate gameplay state.
- Direct interactive GUI play remains unverified because no display/Xvfb is available; headless rendering and event tests cover controls.

## Latest implementation and verification
- Shared six-card geometry in `GamePlayView` fixes card hit zones; deployment tests cover hotkeys, cost, select/cancel, drag, edges/gaps and turret footprint.
- Roadside ground-grid opacity reduced to 4.5%; selected placement badge no longer collides with stage label.
- `GameplayCameraSnapshotTest` verifies three camera positions; F3 overlay event test checks off-road bounds, valid cursor marker and unchanged gameplay state.
- Latest full suite passed: `GameplayDeploymentInputTest`, `GameplayCameraSnapshotTest`, `GameplayDebugOverlayTest`, `WorldProjectionTest`, `EnemyRoadBoundaryTest`, `GameplayRoadGeometryTest`, `GameplayRenderCompletesTest`, `CombatAndPerformanceTest`, `TugOfWarInteractionTest`, `FogAndAchievementBannerTest`.
- Screenshots: `/data/app_data/hermes/home/cache/scratch/eco-warrior-review/camera-top.png`, `camera-middle.png`, `camera-muster.png`, `gameplay-muster-preview.png`, `gameplay-debug-overlay.png`.
- GUI still needs manual play test; no display/Xvfb available. Keep roadside asset redesign out of scope until Alan reviews.

## Decisions
- Road width/curve, entity bounds, deployment lane, and mouse conversion must use `WorldProjection` as one source of truth.
- Deploy cards: five troop units in PRD order (Barisan Muda, Pengendara, Tim Redam, Barisan Kampus, Suara Tajam) plus Pos Suara, with matching displayed costs, hotkeys, click bounds, ghost sprites, and presenter indices.
- Placement preview anchor represents the same world point as the deployed unit's feet. Invalid placement gives a clear reason; selected card remains selected until successful deployment or cancel.
- Keep keyboard and mouse behavior predictable; no double-tap auto-deploy. Right-click cancels selection.
- Mark enemy base only as horizon/road terminus in this phase. Its alignment must be evaluated against road vanishing point; no new props or art pass yet.
- F3 diagnostics stay opt-in and must not alter gameplay state.

## Work sequence
1. Reproduce test failure from current source and record exact card geometry; add/adjust a minimal input regression test if existing test misses hit-bound edges.
2. Fix card rendering, hit-testing, keyboard bindings, unit index/order/cost mapping, and preview placement from one shared layout definition; validate left/right card edge, gap, select, deploy, cancel, and drag.
3. Verify projected road, road-bound enemy bodies, deployment footprint and preview/deployed feet across top, middle and bottom camera positions. Repair only demonstrable mismatches.
4. Inspect fresh 800×700 screenshots at top/middle/bottom cameras with selection on/off and F3 on/off. Tune only road markings/edge contrast and HUD/card density; keep pixel-art scaling crisp and controls unobstructed.
5. Check road centerline/horizon against level gate/base entrance. Fix only if measured mismatch exists; retain current base assets.
6. Run compile and focused + regression tests. Report GUI playability as unverified if no display is available.

## Acceptance criteria
- `./compile.sh` succeeds.
- `GameplayDeploymentInputTest` passes all troop order, six-card bounds, costs, selected state, valid/invalid placement, drag, turret, and cancel assertions.
- `WorldProjectionTest`, `EnemyRoadBoundaryTest`, `GameplayRoadGeometryTest`, `GameplayRenderCompletesTest`, `TugOfWarInteractionTest`, and `FogAndAchievementBannerTest` pass.
- Placement ghost and deployed unit share projected foot anchor within 1 px in tested cases; no accepted placement outside muster bounds.
- Debug F3 overlay toggles without changing game state and reports entity / cursor / placement reasons coherently.
- Fresh snapshots show road remains focal, gate/base is centered on the vanishing point, and essential HUD/card text is not clipped or overlapping.
- No new dependencies, gameplay rules, or roadside asset additions.

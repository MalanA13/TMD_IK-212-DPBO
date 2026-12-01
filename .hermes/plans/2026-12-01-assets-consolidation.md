# Plan — Consolidate Eco Warrior image assets

Status: completed and verified. Alan approved execution; all image moves and runtime checks passed.

## Goal
Use one runtime image root, `assets/images/`, and one archive root, `assets/images_unused/`. Keep category subfolders; do not flatten 175+ files into an unreadable directory. Leave `assets/audio/`, gameplay behavior, and image bytes unchanged.

## Inventory evidence
- `assets/images/`: 220 PNGs. 154 are in runtime category folders; 66 are under `lawan_backup_old/` and `pasukan_backup_old/`.
- `assets/images_chatgpt/`: 154 PNGs. `AssetManager` loads 21 by path: 5 world buildings, 9 world environment images, 7 world props. Remaining 133 are not in current loader mappings.
- Exact duplicate PNGs exist across directories. Archive them unchanged; do not deduplicate or delete.
- Runtime currently resolves `assets/images/`; `AssetManager.java` has three paths reaching into `../images_chatgpt/`.

## Proposed layout
- Keep current runtime assets under `assets/images/{bangunan,efek,lawan,markas,pasukan,pertahanan,prop,ui}`.
- Move the 21 currently loaded world images into `assets/images/world/{buildings,environment,props}`.
- Move the 66 old backups to `assets/images_unused/legacy_backups/{lawan_backup_old,pasukan_backup_old}`.
- Move the 133 not-loaded generated images to `assets/images_unused/from_images_chatgpt/`, preserving their category paths.
- Remove empty `assets/images_chatgpt/` only after moves and runtime verification.
- Update only the three world-asset mappings in `AssetManager.java` to paths relative to `assets/images/`.
- Add an archive manifest with original path and SHA-256 for every moved file; no source image gets deleted.

## Execution sequence after approval
1. Capture a complete pre-move file/size/hash manifest. Confirm counts: 175 runtime images and 199 archive images.
2. Create destination directories and move assets, preserving PNG bytes and subfolder names.
3. Update `AssetManager.java` paths. Keep classpath fallback rooted at `/assets/images/`.
4. Verify every moved file matches pre-move SHA-256; check no image key reports `[AssetManager] Not found`.
5. Run `./compile.sh`, `GameplayRoadGeometryTest`, `GameplayRenderCompletesTest`, `CombatAndPerformanceTest`, then full existing gameplay regression suite.
6. Inspect rendered gameplay snapshot. Keep archive intact if any check fails; restore paths/moves from manifest before reporting.

## Result
- Consolidated runtime images: `assets/images/` (175 PNGs), with `world/buildings`, `world/environment`, and `world/props` added.
- Archived 199 unused/backup PNGs under `assets/images_unused/`; exact `assets/images_chatgpt/` duplicate root removed.
- `ASSET_ARCHIVE_MANIFEST.json` records original path, destination, size, category and SHA-256 for all 374 inventoried PNGs. Final audit: 374 entries, 0 hash mismatches.
- `AssetManager.java` now resolves world images from the shared runtime root.
- `./compile.sh` passed. `GameplayRoadGeometryTest`, `GameplayRenderCompletesTest`, `CombatAndPerformanceTest`, `GameplayDeploymentInputTest`, `GameplayCameraSnapshotTest`, `GameplayDebugOverlayTest`, `WorldProjectionTest`, `EnemyRoadBoundaryTest`, `TugOfWarInteractionTest`, and `FogAndAchievementBannerTest` all passed.
- `assets/audio/` and gameplay semantics unchanged.

## Acceptance
- Single runtime image tree: `assets/images/`; archive tree: `assets/images_unused/`; no `assets/images_chatgpt/` remains.
- 175 runtime images resolve, including dynamic world images; 199 unused/backup images retained with a reversible manifest.
- No image bytes change, no missing asset diagnostics, compile and gameplay asset/render tests pass.
- `assets/audio/` and gameplay semantics unchanged.

## Scope ceiling
No visual redesign, asset deletion, PNG optimization, renaming, deduplication, or audio reorganization.
# Track Current Project and Recover Pre-HD2D Source Plan

## Goal
Track the current Eco Warrior project locally, preserve a verified recovery point, and restore a complete pre-pseudo-3D source tree only if a trustworthy full copy is found.

## Current facts
- Project root is not a Git repository and has no configured remote.
- A full snapshot of the current working tree already exists at `../Pemrograman_snapshot_2026-12-01_after-hd2d-in-progress/`; 386 files were SHA-256 checked with zero mismatches.
- A pre-HD2D scratch backup exists at `/data/app_data/hermes/home/cache/scratch/eco-ui-backup/`, but contains only `GamePlayView.java`, `CityBackgroundRenderer.java`, and `GameplayRoadGeometryTest.java`.
- No full pre-HD2D source tree has been found yet. Restoring those three files alone could create an inconsistent project.
- Do not configure a remote or push data.

## Safe approach
1. Inspect candidate sources of old files: IDE Local History, project snapshots, and existing filesystem backups. Do not mutate source while searching.
2. Initialize Git locally after review. Add a minimal `.gitignore` for build outputs and mutable SQLite database files; keep source, assets (including archived assets), libraries, scripts, and project documentation tracked unless secret-bearing files are discovered.
3. Create a local baseline commit representing the exact current state before any rollback. Verify repository status is clean and commit does not contain database state or build output.
4. If and only if a complete pre-HD2D tree is found, validate its timestamp/contents and compile/test it in a separate recovery worktree or copy first. Do not overwrite the current working tree directly.
5. If no complete source is found, retain the current project and Git baseline. Report which source is missing and ask Alan to provide the original project folder/archive or approve a clearly scoped reconstruction; do not infer missing code from partial files.
6. After any candidate restore, verify compilation and relevant tests; compare tracked file inventory before presenting it as a complete rollback.

## Likely files and effects
- Create `.gitignore`.
- Create local `.git/` metadata and one baseline commit; no remote.
- Do not modify Java source unless a complete old baseline is independently verified and restoration is explicitly authorized.
- Keep the existing full snapshot untouched.

## Acceptance checks
- `git rev-parse --is-inside-work-tree` succeeds.
- Baseline commit exists locally; `git remote -v` returns no remotes.
- `git status --short` is empty after baseline.
- Mutable database files and compiled `build/` output are untracked/ignored.
- Any claimed pre-HD2D restore is a complete project tree, compiles, and passes the identified tests. Otherwise, no restore is claimed or applied.

## Risk
A partial restore of view files can mismatch current model, presenter, camera and render APIs. Preserve current tree and require an independently verified complete source before swapping versions.

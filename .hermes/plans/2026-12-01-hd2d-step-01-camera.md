# Eco Warrior HD-2D — Step 1: Camera Projection

Status: Step 1 complete. Gameplay renderer integration intentionally remains for later approved steps.

## Scope
- Centralize the approved tunable camera constants in `view/render/RenderConfig.java`.
- Implement perspective camera state and pure `project` / `unproject` math in `engine/Camera.java`.
- Add immutable `engine/ScreenPoint.java` for projected screen position, depth and scale.
- Add a standalone console test for round-trip inversion, screen rows at z=0/350/1000/1800, follow smoothing, manual mode, and no-frontline default.

## Formula
`z = camY - worldY`; `scale = FOCAL / (FOCAL + z)`; `screenX = VIEW_W/2 + (worldX-camX)*scale`; `screenY = HORIZON_Y + GROUND_PX*scale`.
For ground unprojection, invert scale from screenY, then recover z, worldY, worldX.

## Integration boundary / risk
Current gameplay still stores camera state in `GameStateModel` and renders through `view.WorldProjection`; this step leaves those call sites unchanged. The new engine camera is isolated until later approved steps migrate render/input. Model, collision and scoring remain untouched.

## Verification
Run `./compile.sh`, then `java -ea -cp 'build:lib/*' com.ecowarrior.test.CameraProjectionTest`. Test prints screen rows for the four required z values and checks projection inversion plus camera follow invariants.

## Non-goals
No `GameStateModel`, presenter, collision, view renderer, asset, UI, or gameplay edits. No RoadProfile, road renderer, sprite work, or camera integration in this step.
# Development status

Last updated: 2026-12-13. Honest status only: "verified" says by what.

## Branches and pull requests
| Branch | PR | State |
|---|---|---|
| `main` | none | Untouched. Contains only `app_logo.jpg` |
| `phase-1` | #1 into `main` | Open, not merged. CI green |
| `phase-2` | #2 into `phase-1` | Open, not merged. CI green (run 49061580010 and PR run 49061846166) |
| `architecture-audit` | to be opened into `phase-2` | Docs only |

## Completed
- **Phase 1** (CI verified): Material 3 theme with light and dark tokens, project dashboard,
  create, rename, duplicate, delete, import and export of project files, 3 bundled templates,
  preview player, settings, export history log, validated JSON project format.
- **Phase 2** (CI verified: unit tests, lint, debug APK): editor canvas with move, resize, rotate,
  zoom and pan; shape palette with tap and drag; text styling; layers with visibility, lock,
  rename, reorder; timeline with clips and keyframe markers; real-time preview; undo and redo;
  autosave.

## In progress
- **Architecture migration**, milestone M0 (audit and plan): `docs/ARCHITECTURE_AUDIT.md` and
  `docs/MIGRATION_PLAN.md` are written. No code has been migrated.

## Remaining (see `docs/MIGRATION_PLAN.md`)
M1 build scaffolding, M2 typed model, M3 native animation runtime, M4 editor migration,
M5 GPU renderer, M6 persistence and migration, M7 MP4 export, M8 retire the legacy runtime.

## Build status
Last known: `phase-2` CI green. Steps unit tests, lint, build debug APK all succeeded.

## Test results
85 unit tests exist (7 classes). CI reports the Gradle task passed. Per-test counts are not
readable from here because artifact downloads are blocked. No instrumented, emulator, native or
rendering tests exist yet.

## Known gaps and bugs
- Nothing has been run on a device or emulator.
- The project file is still JSON. There is no native code, no Kotlin, no OpenGL ES and no video
  export. Export history only records project file exports.
- Typed model is thin (no Composition, Layer, Clip, Effect, Mask, audio or video types).
- Animation is tween based with four easings. No Bezier curves.
- Selection uses bounding boxes. Text does not wrap.

## Next milestone
M1: build scaffolding (Kotlin, CMake, NDK, JNI smoke test, host C++ tests, emulator job).
Waiting on confirmation of the decisions D1 to D6 in the migration plan, or I proceed with the
recommendations.

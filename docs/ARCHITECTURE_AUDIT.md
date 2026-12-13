# Architecture audit: JSON dependency report

Audit of branch `phase-2` at commit `41d5016`. Nothing in the code was changed for this audit.
Every claim below comes from reading the source (file and line references are to that commit) or
from the CI run listed at the end.

## 1. Headline findings

1. **The runtime is already typed. JSON is not the in-memory or per-frame representation.**
   The editor, the animation evaluator and the renderer all operate on plain Java objects
   (`Project`, `Scene`, `Element`, `PropertyAnimation`). None of them imports `org.json` or parses
   text. Nothing parses JSON during playback, scrubbing or rendering.
2. **JSON is the on-disk project format and the import/export/AI-interchange format.**
   `ProjectRepository` writes one `<id>.json` per project and parses it on every load. That is
   the part of the request that is true today, and the part this migration changes.
3. **The typed model is much thinner than the target architecture.** It has no Composition, Layer,
   Clip, Transform, Effect, Mask, VectorPath, AudioTrack, VideoTrack or AssetReference types, no
   parenting, no time remapping and no Bezier curves. A single 34-field `Element` class stands in
   for every layer kind.
4. **There is no native code, no Kotlin, no OpenGL ES and no video export.** The renderer is the
   Android `Canvas` API. There is no JNI, no C++, no GLSL, no MediaCodec. "Export" in Phase 1 and
   2 means writing the project's JSON file, not rendering a video.

Consequence: acceptance criteria 2 and 3 ("runtime does not depend on JSON", "rendering does not
parse JSON") are already true. Criteria 1, 4, 5, 7 and 10 need real work. See section 6.

## 2. Inventory

| Item | Count |
|---|---|
| Main Java source files | 48 (about 8,000 lines) |
| Unit tests | 85 in 7 classes |
| Kotlin, C++, `.proto` files | 0 |
| Files importing `org.json` | 3 |

Largest files: `ProjectJson` 793 lines, `PropertiesPanel` 1,138, `EditorSession` 812, `TimelineView` 718.

## 3. Every JSON touchpoint

| # | File | What it does | Layer |
|---|---|---|---|
| 1 | `schema/ProjectJson.java` | The only parser and serializer of project JSON. Imports `org.json`. Validates by JSON path, allow-lists element keys and animatable properties, warns on unknown fonts. | Boundary |
| 2 | `schema/ParseResult.java`, `ValidationIssue.java` | Error and warning report for the parser | Boundary |
| 3 | `data/ProjectRepository.java:89` | `save()` serializes the whole project to JSON and writes `<id>.json` atomically (temp file, fsync, rename) | Persistence |
| 4 | `data/ProjectRepository.java:171` | `readFile()` parses the file with `ProjectJson` on every `load()` | Persistence |
| 5 | `data/ProjectRepository.java:122, 138` | `importJson` / `exportJson`: user-facing import and export of project files | Interchange |
| 6 | `ui/templates/TemplatesActivity.java:100` | Parses the 3 bundled template files in `assets/templates/*.json`, plus reads their `meta` block with `org.json` directly | Interchange |
| 7 | `ui/preview/PreviewActivity.java:165` | "Show JSON" inspector dialog: serializes the open project for display | Debug view |
| 8 | `data/ExportHistory.java` | Stores the export log as JSON in SharedPreferences. **Unrelated to projects**; it does not touch the project model | Unrelated |
| 9 | `editor/EditorSession.java:23` | A comment only. No code dependency | None |
| 10 | tests | `ProjectJsonTest`, `ProjectJsonTextAndClipTest`, `EditorSessionTest:58` (uses a JSON round trip to prove the project stays valid) | Tests |

There are no AI-related JSON dependencies yet. Phase 1 designed `ProjectJson` as the validated
gateway for future AI output (closed property list, closed element list, path-data checker), but
no AI client exists.

## 4. Component dependency report

### 4.1 Project model (`model/`)
Mutable Java classes with public fields. `Project` has scenes; `Scene` has `Element` lists;
`Element` has `PropertyAnimation` lists.

- Properties are identified by **strings** (`"x"`, `"opacity"`, `"fill"` in `AnimatableProperty`).
  Evaluation compares strings per property, per frame.
- `Element` carries the union of all fields for all 11 shape kinds (corner radius, star ratio,
  path data, text, font, and so on). There is no `Transform` type: position, rotation, scale and
  opacity are loose fields.
- Layer order is list order. There is no parent link and no group.
- JSON dependency: **none**. `Easing` and `ElementType` carry a `jsonName` string, which is a
  small leak of the file format into the model, but no JSON library is used.

### 4.2 Animation engine (`engine/`)
- `AnimationEvaluator.evaluate(Element, t, ElementState)` resolves every property at a scene-local
  time given in **double seconds**. It scans the element's tween list per property. It allocates
  nothing per frame.
- Model: tweens (`from`, `to`, `start`, `duration`, easing). The only easings are linear, ease-in,
  ease-out, ease-in-out (fixed cubic polynomials). There is **no cubic Bezier, no hold, no
  per-keyframe handles, no time remapping, no parenting, no procedural animation**.
- `Timeline` maps global time to a scene and local time. Scenes play back to back.
- JSON dependency: **none**.

### 4.3 Keyframes (`editor/Keyframes.java`)
The editor and timeline show keyframes, but the stored model is tweens. `Keyframes` converts
between the two. The conversion is lossless only for back-to-back tween chains. A hand-written
file with a gap between tweens becomes a smooth transition after the first edit. This adapter
exists only because the model has no real keyframe type. It is the main thing a typed keyframe
model removes.

### 4.4 Editor (`editor/EditorSession`, `ui/editor/*`)
- `EditorSession` holds the `Project`, selection, playhead and undo history. Undo is **full-project
  deep-copy snapshots** (up to 100), taken by `checkpoint()`.
- All commands mutate `Element` fields directly. All UI panels read those fields.
- JSON dependency: **none**. The document handed to autosave is `project.copy()`.

### 4.5 Rendering (`render/FrameRenderer`)
- Draws with `android.graphics.Canvas` and `Paint`. Consumes the typed `Project` directly. No JSON.
- Not present: OpenGL ES, GLSL, framebuffers, texture management, a render graph, effects,
  blend modes, masks, frame cache, video or image layers.
- Text uses `Paint`/`Typeface`; custom paths use `android.graphics.Path` parsed from SVG path data
  and cached per element.
- It is used by `PlayerView` (preview), `EditorCanvasView` (editor) and `ProjectThumbnailView`.

### 4.6 Persistence (`data/ProjectRepository`)
- One JSON file per project in `filesDir/projects`.
- Good already: atomic write with fsync, id validation, 5 MB read limit.
- Missing: a version migration path (an unsupported `version` is rejected, not migrated), backup
  generations, a crash-recovery journal, checksums, partial-corruption handling.
- Every autosave rewrites the whole document.
- Every `load()` validates and parses the whole file. That cost is paid once per open, not per
  frame.

### 4.7 Build
Gradle 8.9, AGP 8.7.3, Java 8 language level (written in Java 7 style). **No Kotlin plugin, no
`externalNativeBuild`, no CMake, no NDK use, no protobuf plugin.** CI runs unit tests, lint and
`assembleDebug` on `ubuntu-latest`. There is no emulator job and no instrumented test.

## 5. Gap analysis against the requested architecture

| Requirement | Today | Gap |
|---|---|---|
| Typed project types (MotionProject, Composition, Scene, Layer, Clip, Transform, Keyframe, AnimationCurve, Effect, Mask, VectorPath, AudioTrack, VideoTrack, AssetReference) | `Project`, `Scene`, `Element`, `PropertyAnimation` only | 10 of 14 types do not exist. `Scene` and `Element` exist but are not the requested `Scene` / `Layer` / `Clip` split |
| Kotlin model and app logic | Java | Kotlin plugin not set up. Everything compiles only on CI (see 7) |
| C++ animation and rendering via JNI | none | Entire native layer is new |
| Frame-based evaluation | double seconds | Needs integer frame time and a defined rounding rule |
| Cubic Bezier, hold, time remap, parenting | no | New |
| Layer compositing, blend modes | no | New |
| OpenGL ES, GLSL, FBOs, render graph, frame cache | no (Canvas) | New renderer |
| Vector and text rendering | Canvas/Paint | Must be reimplemented or bridged on the GPU path |
| Native persistence (Protobuf or binary) | JSON file | New format, migration, recovery |
| JSON import of old projects | `ProjectJson` already parses them | Reuse as the one-time importer |
| Real export (MP4) | does not exist | New. Needed to meet criterion 10 |
| Verified rendering | `FrameRenderer` has no pixel tests | New tests |

## 6. Acceptance criteria: where each one stands

| # | Criterion | Today |
|---|---|---|
| 1 | Editor operates on typed native project models | Typed, but Java classes of the old shape, not the requested model. **Not met** |
| 2 | Animation runtime does not depend on JSON | **Already true** |
| 3 | Rendering does not parse JSON | **Already true** |
| 4 | Keyframe evaluation through the native runtime | No native runtime. **Not met** |
| 5 | Save/load through the new persistence layer | No new layer. **Not met** |
| 6 | Phase 2 editing keeps working | True today. Must be protected by tests throughout |
| 7 | Existing projects import or migrate | The old format is the only format. **Not met** (needs the migration layer) |
| 8 | Automated tests pass | 85 tests, CI green. Must stay green |
| 9 | Debug APK builds | CI green |
| 10 | Actual rendering and export verified | **Cannot be verified: no export exists** |

## 7. Verification constraints (what can and cannot be checked)

This matters because the plan promises only what can be checked.

- **Android code cannot be compiled in my sandbox.** The Android SDK, Maven and Google Maven are
  blocked. GitHub Actions is the only Android compiler. Each Kotlin or Java change costs one CI
  round trip (about 2 to 3 minutes).
- **C++ can be built and tested locally.** `g++` 13, `clang`, `cmake` and `ninja` are present. A
  native animation core written without Android dependencies can be compiled and tested here and
  in CI on the host.
- **A `protoc` is obtainable.** PyPI is reachable, so `grpcio-tools` provides a `protoc` for local
  generation and tests. Android-side Protobuf code generation would run on CI.
- **GL on host is unverified.** Mesa EGL and GLES2 runtime libraries exist here, but the
  development headers do not. Whether I can run offscreen GLES locally is untested. I will not
  assume it.
- **The NDK on the CI runner is unverified.** The first native milestone will find out.
- **No device or emulator has been used.** Real rendering and export verification needs an
  emulator job on CI. That job does not exist yet and is part of the plan.
- **CI test counts cannot be read** (artifact downloads are blocked), so "tests pass" means the
  Gradle task succeeded.

## 8. CI evidence for this audit

`phase-2` at `41d5016`: run 49061580010. Steps unit tests, lint, build debug APK, upload reports,
upload APK all concluded `success`.

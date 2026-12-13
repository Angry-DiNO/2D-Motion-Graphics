# Migration plan: typed native architecture

Companion to `ARCHITECTURE_AUDIT.md`. This is a plan, not a status report. Nothing in it is
implemented yet. Status lives in `DEVELOPMENT_STATUS.md`.

## 1. Target architecture

```
          Kotlin (app + editor logic)                       C++ (native core, no Android deps)
 ┌──────────────────────────────────────┐          ┌─────────────────────────────────────────┐
 │ EditorActivity / panels / timeline   │          │ SceneCompiler  (typed data -> flat scene)│
 │ EditorSession (commands, undo/redo)  │  JNI     │ AnimationRuntime (frame eval, curves,    │
 │ Typed model: MotionProject,          │ ───────▶ │   Bezier, parenting, time remap)         │
 │  Composition, Layer, Clip, Transform,│          │ RenderGraph / Compositor                 │
 │  Keyframe, AnimationCurve, Effect,   │          │ Vector + text raster, GLSL effects,      │
 │  Mask, VectorPath, AudioTrack,       │          │ texture / FBO / frame cache (GLES 3.0)   │
 │  VideoTrack, AssetReference          │          └─────────────────────────────────────────┘
 │ Persistence (Protobuf envelope)      │                         ▲
 │ Interchange: JSON import/export/AI   │                         │ Surface / MediaCodec
 └──────────────────────────────────────┘                    export + preview
```

Source of truth: the **Kotlin typed model** owns the document (selection, undo, UI binding are
easiest on the JVM). The native side owns a **compiled, immutable scene snapshot** built from it.
The native runtime evaluates and renders that snapshot. Neither side reads JSON.

JSON survives only in an `interchange` package: one-time import of old `.json` projects, template
files, user import/export, and future validated AI commands. The validation rules in `ProjectJson`
(closed property list, path-data check) carry over there.

## 2. Decisions that need confirming

These are my recommendations. Each one can be changed before the milestone that depends on it.

| # | Decision | Recommendation | Needed by |
|---|---|---|---|
| D1 | Language split | Kotlin for new model and logic. Existing Java UI stays and calls it through interop. This replaces the earlier "Java 7 style" rule from the first master prompt | M1 |
| D2 | Document owner | Kotlin owns the document, C++ owns a compiled snapshot (above) | M2 |
| D3 | Project file format | Protocol Buffers (lite) in a versioned envelope. Table below | M6 |
| D4 | Vector and text on GPU | C++ flattens paths (text via `Paint.getTextPath` outlines) and the GPU fills them with stencil-then-cover. No FreeType needed | M5 |
| D5 | Verifying render and export | Add a CI emulator job running instrumented tests. Host-side C++ tests cover the math | M1, M7 |
| D6 | ABIs | `arm64-v8a`, `armeabi-v7a`, `x86_64` (emulator). Larger APK, which I will report | M1 |

### D3: persistence format evaluation

| Option | For | Against |
|---|---|---|
| **Protocol Buffers (lite)** | Field-number schema evolution. Same schema usable from C++ and from a desktop app later. Strong typing. Tooling for generation | Needs the protobuf Gradle plugin and runtime on Android. Breaking changes still need explicit migration code |
| Custom versioned binary | No dependency. Full control | I must build and test evolution, tooling and fuzz-safety myself. No sharing with a desktop app |
| SQLite / Room | Transactional. Good for many small records | A project is one document with whole-document undo. Not a natural fit. Better kept for the asset library later |
| Keep JSON | Already works | Rejected by the requirement |

Envelope: magic bytes, format version, payload length, CRC32, then the proto payload. Writes keep
the atomic temp-file/fsync/rename pattern and keep one previous generation as `.bak`. Loading
tries the file, then `.bak`, then reports. A migration chain handles breaking format changes
version by version.

## 3. Milestones

Order follows your instruction: model, then animation runtime, then rendering, then persistence.
Each milestone is built, tested on CI and committed on its own branch before the next begins.
Each lists what **verified** means. A milestone is not called done on code that merely exists.

### M0: audit and plan (this milestone)
Docs only. Verified by: CI still green.

### M1: build scaffolding
- Kotlin plugin, CMake with `externalNativeBuild`, NDK ABIs, protobuf plugin wired in.
- A tiny native library and JNI call as the smoke test.
- Native core builds as a **host** library so JVM unit tests can load it and exercise the real
  JNI path without a device.
- CI: host C++ tests, JVM tests including a JNI round trip, lint, APK. Check the APK contains the
  `.so` files. Add the emulator job skeleton.
- Verified by: CI green with all of the above, and a test that fails if the native lib is missing.
- Risk: NDK and CMake availability on the runner, and emulator reliability. Found out here.

### M2: typed model
- Kotlin types: `MotionProject`, `Composition`, `Scene`, `Layer` (sealed kinds), `Clip`,
  `Transform`, `Keyframe`, `AnimationCurve`, `Effect`, `Mask`, `VectorPath`, `AudioTrack`,
  `VideoTrack`, `AssetReference`. Immutable values with copy-on-edit so undo is cheap and safe.
- Layer kinds that have no runtime yet (video, audio, effects, masks) exist as **types** with
  validated data, and the editor shows them as unsupported rather than faking behaviour.
- Compatibility adapter: legacy `Project` <-> `MotionProject`, so Phase 2 keeps working while the
  model moves. Round-trip tests prove no field is lost.
- Verified by: adapter round-trip tests over all 3 templates and the editor test projects.

### M3: native animation runtime
- C++ `SceneCompiler`: typed scene to flat arrays (no strings, no per-frame allocation).
- Integer frame time. Linear, hold, Bezier segments, the 3 existing easings expressed as Bezier or
  equivalent. Transform evaluation, parenting, time remap, compositing order.
- JNI bridge. Replace `AnimationEvaluator` calls behind an interface.
- Verified by: (a) host C++ tests with hand-computed values; (b) the 8 existing
  `AnimationEvaluatorTest` expectations re-run through the native runtime as a **regression
  guard**; (c) a JVM test calling the host-built JNI library.

### M4: editor on the new model
- `EditorSession` and panels operate on `MotionProject` through the adapter, then directly.
- Real keyframes replace the tween conversion in `Keyframes`. Undo/redo, autosave, layers,
  timeline, properties and canvas keep working.
- Verified by: all existing `EditorSessionTest` and `KeyframesTest` scenarios ported and passing,
  plus new keyframe tests. Manual device checks are reported as **not done** unless done.

### M5: GPU renderer
- GLES 3.0 renderer in C++: context management, textures, framebuffers, render graph, path fill
  and stroke, text through glyph outlines, compositing, frame cache. Preview moves from `Canvas`
  to it. The `Canvas` renderer stays for thumbnails until the GPU path matches it.
- Verified by: pixel comparison tests on the CI emulator against reference images, using the
  template projects. If the emulator job proves unreliable I will say so and not claim pixel
  verification.

### M6: persistence and migration
- Proto schema and envelope as in D3, migration chain, `.bak` recovery, corruption tests.
- One-time import of existing `.json` projects on first run, keeping the original file.
- Verified by: round-trip, truncated-file, bad-CRC, future-version and legacy-import tests.

### M7: export
- Offscreen GL render loop feeding a `MediaCodec` surface encoder and `MediaMuxer`, written to
  disk frame by frame, never held in memory.
- Verified by: an emulator test that exports a short MP4 and checks duration, frame count and
  non-blank frames with `MediaExtractor` / `MediaMetadataRetriever`. This is the only way
  criterion 10 can be genuinely met.

### M8: retire the legacy runtime
- Delete legacy `Project`/`Element` classes and the old evaluator. `ProjectJson` moves under
  `interchange` and is no longer on any save, load, edit or render path.
- Verified by: a test or build check that the core and renderer packages do not import
  `org.json`, plus the full suite.

## 4. Rules for the whole migration
- One branch per milestone, PR only, `main` untouched.
- CI must run unit tests, lint and APK build, and I confirm each step ran and passed.
- No milestone is reported complete on the strength of files existing.
- No Phase 3 effects work until M1 to M8 acceptance criteria are met or you say otherwise.
- `DEVELOPMENT_STATUS.md` is updated with each milestone, including what was not verified.

## 5. Risks
- **Compile loop is CI-only for Android and Kotlin.** Expect more failed runs than in Phase 2.
  Native C++ is faster to iterate locally.
- **Emulator GL may be flaky or slow on CI**, which affects M5 and M7 verification.
- **Dual models during M2 to M4** raise the risk of drift. Round-trip tests are the control.
- **Vector and text on GPU (M5) is the largest single piece of work** and the most likely to slip.
- **APK size** grows with three ABIs.
- **Scope:** the typed model includes types (video, audio, effects, masks) whose behaviour belongs
  to later phases. They will be representable and persisted, not functional.

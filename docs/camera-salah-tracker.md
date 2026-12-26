# Camera-based Salah posture tracker — design

## 1. Goal

Add a "guided prayer" mode to the Namaz tab that uses the phone camera to
observe the user's postures during Salah, identifies the standard Salah
postures from pose keypoints, counts rak'ahs through a finite-state machine,
and records a per-session timeline. All inference is local.

The output is **observational**:
- posture durations
- rak'ah count
- transition timeline
- session summary
- a basic quality readout (see §15) — purely about posture steadiness and
  timing, never about religious validity.

## 2. Non-goals

- No cloud inference or video upload — frames stay on-device.
- No judgment on the correctness, acceptance or spiritual quality of the
  prayer. The quality score in §15 is explicitly observational — it measures
  what the camera sees (how long each posture held, how steady the body was,
  whether the transitions were abrupt), never whether the Salah is
  religiously accepted.
- No background / screen-off tracking in v1 — a Salah session is active only
  while the camera viewfinder is open.
- No multi-person detection — SinglePose is enough; follow-up for MultiPose.
- No posture recognition for voluntary (Nafl / Witr) prayers that differ in
  rak'ah count conventions beyond what the FSM supports (configurable
  target rak'ahs, see §10).

## 3. User flow

```
Namaz tab → "Start guided prayer" FAB
  → Permission gate (CAMERA)
  → Setup card
     • Choose prayer (Fajr / Dhuhr / Asr / Maghrib / Isha) — default = current waqt
     • Choose portion (Fard / Sunnah — picks target rak'ahs from PrayerUnitCatalog)
     • "How to position your phone" diagram
  → Viewfinder
     • Camera preview (back camera, side-view hint)
     • Skeleton overlay (MoveNet keypoints + edges)
     • Live posture label
     • Rak'ah counter, Sujood counter
     • Session timeline (compact chip strip)
     • Pause / End buttons
  → Session summary sheet
     • Rak'ahs completed vs target
     • Posture durations
     • "Mark these units completed" → persists via existing PrayerRepository
```

When the session ends, we offer to mark the corresponding `PrayerUnit`s as
completed through the same `togglePrayerUnits()` path the manual tick uses,
so the Namaz cards update exactly as they do today. The camera session itself
is an *input* to the existing tracker, never a parallel system.

## 4. High-level architecture

```
camera (CameraX ImageAnalysis)
    └─► frame (YUV_420 or RGBA)
         └─► pose estimator (TFLite + MoveNet SinglePose Lightning INT8)
              └─► PoseFrame { keypoints[17], scores[17], timestamp }
                   ├─► skeleton overlay (Compose Canvas) ──────► viewfinder
                   └─► feature extractor (geometry)
                        └─► PostureFeatures { torsoAngle, hipAngle, kneeAngle,
                                               headY, hipY, visibility }
                             └─► PostureClassifier (rule-based thresholds)
                                  └─► Posture (UNKNOWN / QIYAM / RUKU /
                                               QAUMAH / SUJOOD / JALSA)
                                       └─► StablePostureGate (temporal validation)
                                            └─► SalahStateMachine
                                                 ├─► SessionLog (events + durations)
                                                 ├─► rakahCount, sujoodCount
                                                 └─► UI state flow
```

All stages above `SessionLog` are pure Kotlin — testable without a camera.

### Module layout

```
app/src/main/java/com/mua/prayertracker/
  camera/
    CameraSession.kt            # CameraX binding + lifecycle
    FrameAnalyzer.kt            # ImageAnalysis.Analyzer, calls pose.inference
  vision/
    Keypoint.kt                 # enum + aliases (nose, left_eye, …)
    PoseEstimator.kt            # TFLite interpreter + helpers
    PoseFrame.kt                # output model
    Geometry.kt                 # angle / distance helpers
    PostureFeatures.kt
    PostureClassifier.kt
    StablePostureGate.kt
  salah/
    Posture.kt                  # enum (UNKNOWN, QIYAM, …)
    SalahStateMachine.kt
    SalahSession.kt             # aggregate: start, consume frame, finish
    SalahSessionLog.kt          # event list + durations
  ui/screens/guidedprayer/
    GuidedPrayerScreen.kt       # viewfinder host
    PoseOverlay.kt              # Compose Canvas drawing keypoints/edges
    GuidedPrayerViewModel.kt
    SessionSummarySheet.kt
```

## 5. Model choice

**MoveNet SinglePose Lightning INT8** (TFLite) — default and only option in
v1. The architecture keeps the model behind a `PoseEstimator` interface so a
future settings toggle can swap in Thunder (256×256 FP16, higher accuracy,
~12 MB, ~15 fps on older phones) without any UI code changing.

- Rationale: 192×192 input, INT8, ~3 MB model, 30+ fps on mid-range phones.
- Single-person — matches our use case.

**TFLite runtime:** Play Services ML for TFLite —
`com.google.android.gms:play-services-tflite-java` +
`com.google.android.gms:play-services-tflite-support`.

- No bundled runtime in the APK (~5 MB saved vs `org.tensorflow:tensorflow-lite`).
- NNAPI / GPU delegate pick-up via `TfLite.initialize()`.
- Falls back gracefully on devices without Google Play services.

**Model packaging:** ship the `.tflite` file as an `assets/` resource.

**Input tensor:** `[1, 192, 192, 3]`, uint8, no normalization (raw pixels),
letterbox-padded with `ImageProcessor` from `tensorflow-lite-support` or
hand-rolled YUV→RGB + resize.

**Output tensor:** `[1, 1, 17, 3]` — `(y, x, score)` per COCO keypoint,
y/x normalized to [0, 1] against the *padded* input, so we reverse the
letterbox to recover frame-relative coordinates.

### Keypoint indices (COCO, 17)

```
0 nose
1 left_eye         2 right_eye
3 left_ear         4 right_ear
5 left_shoulder    6 right_shoulder
7 left_elbow       8 right_elbow
9 left_wrist      10 right_wrist
11 left_hip       12 right_hip
13 left_knee      14 right_knee
15 left_ankle     16 right_ankle
```

### Skeleton edges (for the overlay)

Face/arms: (0,1) (0,2) (1,3) (2,4) (0,5) (0,6) (5,7) (7,9) (6,8) (8,10)
Torso:     (5,6) (5,11) (6,12) (11,12)
Legs:      (11,13) (13,15) (12,14) (14,16)

## 6. Geometric features per frame

Normalized against image width/height — camera resolution doesn't affect
thresholds.

| Feature                     | Formula                                           |
|-----------------------------|---------------------------------------------------|
| `torsoAngle`                | `atan2(shoulderMidY − hipMidY, shoulderMidX − hipMidX)` — degrees from vertical |
| `hipAngle`                  | 3-point angle (shoulderMid, hipMid, kneeMid)      |
| `kneeAngle`                 | 3-point angle (hipMid, kneeMid, ankleMid)         |
| `headY`                     | nose.y (normalized frame-relative)                |
| `hipY`                      | hipMid.y                                          |
| `shoulderY`                 | shoulderMid.y                                     |
| `headToHipGap`              | `abs(headY − hipY)`                               |
| `shoulderToHipGap`          | `abs(shoulderY − hipY)`                           |
| `trackedCount`              | number of keypoints with `score ≥ 0.3`            |
| `torsoVisibility`           | min score of the 4 torso points (both shoulders + both hips) |

Angles via `acos(dot / (|BA| · |BC|))` with a numerical-safety clamp to
`[-1, 1]`. A frame with `trackedCount < 10` or `torsoVisibility < 0.4` is
treated as **UNKNOWN** — classifier is skipped entirely.

## 7. Posture classifier (v1: rule-based)

Side-view camera assumption, so most of the angle math works. Thresholds
deliberately generous; tighten after first field testing.

```
if torsoVisibility < 0.4         → UNKNOWN
if headY > 0.80 and hipY > 0.75  → SUJOOD      # head and hips both low
if torsoAngle in [-30°, 30°]      → QIYAM       # near-vertical trunk, upright
   and kneeAngle > 150°
if torsoAngle in [-30°, 30°]      → JALSA       # upright but seated
   and kneeAngle < 100°
   and hipY > 0.55
if torsoAngle in [60°, 120°]      → RUKU        # trunk near-horizontal, knees straight
   and kneeAngle > 140°
otherwise                          → UNKNOWN
```

`QAUMAH` (standing after Ruku) is **not** classified from one frame — it is
only decided by the state machine, when the posture sequence RUKU → QIYAM
closes. Same for the distinction between inter-Sujood Jalsa and final
Tashahhud: the frame classifier only ever outputs `JALSA`; context gives
the meaning.

### v2 (post-MVP): on-device MLP

Collect labeled posture samples in-app ("confirm this frame as SUJOOD"),
train a tiny MLP on the 7 geometric features. Only once we have enough data
from real prayers. The state machine doesn't care which classifier wins —
it consumes the same `Posture` enum.

## 8. Temporal validation — `StablePostureGate`

A pose is "real" only when it holds for ≥ `MIN_FRAMES` consecutive frames and
every frame's classifier confidence is ≥ `MIN_CONFIDENCE`.

```kotlin
class StablePostureGate(
    private val minFrames: Int = 8,          // ≈ 267 ms at 30 fps
    private val minConfidence: Float = 0.75f,
) {
    private var candidate: Posture = Posture.UNKNOWN
    private var count = 0

    fun update(posture: Posture, confidence: Float): Posture {
        if (confidence < minConfidence) { reset(); return Posture.UNKNOWN }
        if (posture != candidate) { candidate = posture; count = 1; return Posture.UNKNOWN }
        count++
        return if (count >= minFrames) posture else Posture.UNKNOWN
    }
}
```

The classifier's "confidence" is the mean keypoint score of the torso
points it relied on, clamped to [0, 1].

## 9. FSM — `SalahStateMachine`

The state machine owns the whole semantic model. Posture detection feeds
it; it does not look at pose data itself.

### States

```
IDLE → QIYAM → RUKU → QAUMAH → SUJOOD1 → JALSA_BETWEEN → SUJOOD2 → JALSA_FINAL?
                                                                └─► QIYAM (next rak'ah)
                                                                └─► DONE
```

Where:

- `QAUMAH` is just "Qiyam after Ruku", distinguished from the initial Qiyam
  only by the predecessor state.
- `JALSA_BETWEEN` = sitting between the two Sujoods (short, <5 s typically).
- `JALSA_FINAL` = sitting after the 2nd Sujood of the *last* rak'ah of a
  Tashahhud sit. Which one it is depends on whether the user stands up again
  or ends the session.

### Transitions

| From             | On posture = | Next state         | Side effect                 |
|------------------|--------------|--------------------|-----------------------------|
| IDLE             | QIYAM        | QIYAM              | start rak'ah 1              |
| QIYAM            | RUKU         | RUKU               | ruku++                      |
| RUKU             | QIYAM        | QAUMAH             | —                           |
| QAUMAH           | SUJOOD       | SUJOOD1            | sujood++                    |
| SUJOOD1          | JALSA        | JALSA_BETWEEN      | —                           |
| JALSA_BETWEEN    | SUJOOD       | SUJOOD2            | sujood++, **rak'ah done**   |
| SUJOOD2          | QIYAM        | QIYAM              | reset sujood counter        |
| SUJOOD2          | JALSA        | JALSA_FINAL        | —                           |
| JALSA_FINAL      | QIYAM        | QIYAM              | reset sujood counter        |
| any              | UNKNOWN      | (keep)             | — (hold state through loss) |

Rak'ah completion fires on the `JALSA_BETWEEN → SUJOOD2` edge (the rak'ah
is anatomically complete by then, independent of what follows).

Target rak'ah count (2 / 3 / 4) is a session parameter, filled from the
chosen prayer + portion. The FSM emits `SESSION_COMPLETE` when the
in-progress rak'ah reaches the target.

### Timeouts and loss handling

- Unknown posture for > 30 s while the state is not IDLE → mark the session
  **paused**, show a toast, do not change the FSM.
- Session hard timeout 20 min (longer than any realistic Salah) → surface
  a "still praying?" prompt rather than auto-end.

## 10. Prayer context from existing code

`PrayerType` + `PrayerCategory` + `PrayerUnit` already model which rak'ahs
belong to which prayer's Fard / Sunnah / Witr / Nafl portion. The guided
session takes `(PrayerType, PrayerCategory)` as input and derives:

- Target rak'ah count — count of distinct `rakatNumber` values in
  `PrayerUnitCatalog.groupsFor(prayerType).filter { it.category == portion }`.
- On session completion, the list of `PrayerUnit.id` to mark as completed
  = the units matching the completed `(prayerType, category, rakatNumber)`
  tuples. Passed to the existing
  `PrayerTrackerViewModel.togglePrayerUnits(unitIds)`.

So the camera output lands in **the same database row** the manual tick
would have produced. No new storage schema for v1.

## 11. Dependencies to add

```toml
# gradle/libs.versions.toml
[versions]
cameraX = "1.3.4"
playServicesTflite = "16.4.0"
playServicesTfliteSupport = "16.3.0"

[libraries]
androidx-camera-core = { group = "androidx.camera", name = "camera-core", version.ref = "cameraX" }
androidx-camera-camera2 = { group = "androidx.camera", name = "camera-camera2", version.ref = "cameraX" }
androidx-camera-lifecycle = { group = "androidx.camera", name = "camera-lifecycle", version.ref = "cameraX" }
androidx-camera-view = { group = "androidx.camera", name = "camera-view", version.ref = "cameraX" }
play-services-tflite-java = { group = "com.google.android.gms", name = "play-services-tflite-java", version.ref = "playServicesTflite" }
play-services-tflite-support = { group = "com.google.android.gms", name = "play-services-tflite-support", version.ref = "playServicesTfliteSupport" }
```

Latest CameraX stable to confirm at implementation time.

APK size impact:
- No bundled TFLite runtime (Play Services path).
- MoveNet Lightning INT8 model asset ≈ 3 MB → the biggest single bump.
- CameraX core/camera2/lifecycle/view totals ≈ 3 MB after R8.

## 12. Permissions

```xml
<uses-permission android:name="android.permission.CAMERA" />
<uses-feature android:name="android.hardware.camera" android:required="false" />
```

- `CAMERA` runtime permission, requested from `GuidedPrayerScreen`
  via the existing accompanist-permissions pattern (same as location).
- Hardware feature flagged `required="false"` so devices without a back
  camera (rare, but tablets) still install the app.

## 13. Privacy

- No frames leave the device.
- No microphone access.
- Session log is persisted inside MiniDB like any other tracking record.
- Play Data safety form stays unchanged.

## 14. Testing

Pure-Kotlin unit tests, no camera required:

- `GeometryTest` — precomputed keypoint arrays, expected angles / gaps.
- `PostureClassifierTest` — hand-authored `PostureFeatures` samples per
  posture, including edge cases (bad torso visibility, intermediate
  transitions).
- `StablePostureGateTest` — same-posture-for-N-frames, confidence drop
  mid-stream, flicker rejection.
- `SalahStateMachineTest` — scripted posture sequences for 2 / 3 / 4-rak'ah
  prayers, including dropped frames and bogus postures. Assert the event
  log matches golden JSON.

Instrumented tests (no camera content required):
- `PoseEstimatorInstrumentedTest` — feed a static JPEG from assets, assert
  the output tensor shape and that known-position keypoints land in
  expected pixel ranges.

Manual / field checklist:
- Side-camera placement 1.5 m to the user's left or right, waist-high.
- Daylight + indoor lamp lighting conditions.
- Loose clothing / thobe doesn't break shoulder/hip detection.
- Phone propped against wall / on tripod.

## 15. Basic quality judgment (observational)

What we compute is a **posture report** — purely about what the camera saw.
Nothing here addresses religious validity, acceptance, or spiritual quality.
UI copy makes that explicit at the top of the summary sheet.

### 15.1 Per-posture metrics

Captured in the event log alongside the posture entry/exit times.

| Metric              | Definition                                                                                 | Unit   |
|---------------------|--------------------------------------------------------------------------------------------|--------|
| `duration`          | Exit time − entry time (temporal-gate-smoothed)                                             | s      |
| `jitter`            | Mean per-frame pixel displacement of the shoulder+hip midpoint over the posture             | 0..1   |
| `landmarkConfidence`| Mean score of the 10 lower-torso + upper-body keypoints during the posture                  | 0..1   |
| `transitionAbrupt`  | Peak angular velocity on the inbound transition (shoulder-mid trajectory, °/s)              | °/s    |

Each metric has sensible bounds (§15.3). A metric outside its band earns a
flag; metric in band earns full credit.

### 15.2 Per-posture recommended ranges

Bounds come from the three Hanafi / Shafi'i references already cited in
`PrayerTimeProvider` (Islam Q&A 9940, 306338, plus Hijri Guide) + published
Salah instructional material. They are deliberately generous — the goal is
to spot obvious outliers (a 0.4 s Sujood, a 90 s Ruku) not to police
practice.

| Posture  | Minimum | Typical  | Notes                                         |
|----------|---------|----------|-----------------------------------------------|
| QIYAM    | 3 s     | 10–60 s  | Dependent on surah length — no upper bound    |
| RUKU     | 1.5 s   | 3–10 s   | At least long enough for one tasbih           |
| QAUMAH   | 1 s     | 2–6 s    | Returning to upright                          |
| SUJOOD   | 1.5 s   | 3–10 s   | Same rationale as Ruku                        |
| JALSA    | 0.8 s   | 1.5–5 s  | Between two Sujoods; Tashahhud is longer      |

Below the minimum → `TOO_SHORT` flag. Above 90 s (any posture) →
`UNUSUALLY_LONG` flag, surfaced as a note not a deduction.

### 15.3 Scoring

Four sub-scores, each 0..100, averaged with equal weight for the overall
"session score" chip on the summary sheet:

- **Timing** — fraction of postures whose duration fell inside the
  typical band (minimum counts as pass).
- **Steadiness** — `1 − mean(jitter across all postures)`, clamped and
  rescaled to 0..100. Clothes flapping and mild sway do not drop this
  materially because the midpoint tracker is a low-pass of two keypoints.
- **Completion** — `rakahsCompleted / rakahsTarget`.
- **Detection confidence** — mean `landmarkConfidence` across the whole
  session, so a session where the camera couldn't see the body well is
  shown as "low confidence" rather than a quality score the user might
  mistake for a verdict.

### 15.4 Summary-sheet copy

The sheet opens with this exact line, verbatim:

> This is what the camera observed. It does not say whether your prayer was
> religiously accepted — that is between you and Allah.

Below it, for each posture we show: posture name · duration · `TOO_SHORT`
or `UNUSUALLY_LONG` flag if any. The four sub-scores come last, labeled
"Camera observations" to leave the religious framing alone.

### 15.5 What we never do

- Never say "your prayer was valid / invalid / accepted / rejected."
- Never deduct points for things the camera cannot see (recitation,
  intention, wudhu).
- Never label a session as "good" or "bad" Salah. The score is "camera
  observations" only.

## 16. Open questions

- **Front camera support** — much harder (torso angle distinguishes less
  between Ruku and Sujood). Treat as v2, don't block v1.
- **Direction of prayer / qibla vs camera** — a side camera must be left or
  right of the user (not in front). Offer a tiny setup helper that confirms
  the shoulder-to-shoulder vector is close to horizontal in the preview.
- **How much of the frame does the user need to fit in?** — Full body, head
  to ankles. The viewfinder draws a dashed guide overlay the user should
  fill with their standing silhouette.
- **Handling the first Qiyam of Takbir** — do we count as soon as the user
  stands, or wait for a Ruku to confirm? Likely wait for the first Ruku —
  until then, the session is "set up", not "started". Prevents a lost
  second from inflating counts.
- **Recovery from a brief standup that isn't really Qiyam** — the gate's
  8-frame requirement ought to catch this, but tune after field trials.

## 17. Milestones

1. **Camera + preview**. CameraX viewfinder on a new route behind a feature
   flag. No pose yet.
2. **Pose estimator wired, keypoints logged**. TFLite init via Play
   Services; output tensor dumped to logcat for visual inspection.
3. **Overlay**. Compose `Canvas` draws keypoints + edges on top of the
   preview, color-coded as in the TF Hub tutorial.
4. **Features + classifier**. Rule-based classifier reports a single
   posture label; shown as a floating chip over the preview.
5. **Temporal gate**. Flicker-free posture label.
6. **State machine + counters**. Rak'ah / Sujood / Ruku counters visible.
7. **Session summary**. End-of-session sheet with durations + "mark units
   completed" action that calls `togglePrayerUnits()`.
8. **Quality judgment surface** (§15). Per-posture timing / steadiness
   flags and the four observational sub-scores, with the explicit
   "not a verdict" disclaimer at the top of the sheet.

Lightning INT8 is the only model in v1; the `PoseEstimator` interface keeps
a future model-swap settings screen isolated from everything above.

Each milestone lands as its own mini-commit on `main`, scoped per the
`feedback-stage-explicit-files` convention. OOP: each module owns one
responsibility, `PoseEstimator` / `PostureClassifier` / `StablePostureGate`
/ `SalahStateMachine` are all behind interfaces so tests can stub each in
isolation. No release bump until every milestone lands and field testing
passes.

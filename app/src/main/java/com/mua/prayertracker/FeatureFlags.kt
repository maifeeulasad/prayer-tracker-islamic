package com.mua.prayertracker

/**
 * Build-time feature flags.
 *
 * Only const booleans belong here — the compiler folds references away at
 * their call sites, so unused code paths are dropped from the bytecode and
 * R8 can prune the whole guarded code path in release.
 *
 * Runtime-configurable settings live in `PrayerSettingsStorage`.
 */
object FeatureFlags {

    /**
     * Opens the camera-based guided-prayer tracker UI from the Namaz tab.
     *
     * Behind a flag while we build it out milestone by milestone (see
     * `docs/camera-salah-tracker.md`). Flip to `false` to hide the entry
     * point without touching the rest of the code.
     */
    const val GUIDED_PRAYER_CAMERA: Boolean = true
}

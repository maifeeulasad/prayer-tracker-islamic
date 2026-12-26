package com.mua.prayertracker.salah

/**
 * The postures the frame classifier can report.
 *
 * `QAUMAH` is intentionally **not** here — "standing after Ruku" is
 * indistinguishable from the opening `QIYAM` on a single frame, so the
 * [SalahStateMachine] (M6) decides that one from context.
 */
enum class Posture {
    UNKNOWN,
    QIYAM,
    RUKU,
    SUJOOD,
    JALSA;
}

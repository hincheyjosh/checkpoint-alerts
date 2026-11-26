package com.checkpointalerts.app.ui

/**
 * Pure decision logic for the two battery settings that can silently stop
 * the daily check and the warnings. Kept free of Android APIs so it is
 * unit-testable.
 *
 * There are two separate settings, and they live in different places:
 *  - "Allow background usage" — the toggle on the app's page in the
 *    phone's settings. When it is off, the phone treats the app as
 *    background-restricted and may stop its background work.
 *  - "Don't optimize" (battery optimization) — a per-app choice in
 *    Settings > Apps > Special app access > Battery optimization. When
 *    optimization is on, Doze may put the app to sleep.
 */

/** One status line for the "Allow background usage" toggle. */
fun backgroundUsageStatusLine(backgroundRestricted: Boolean): String =
    if (backgroundRestricted) {
        "Background usage is off for this app — the phone may stop " +
            "the daily check and warnings."
    } else {
        "Background usage is on for this app — the app can keep " +
            "checking in the background."
    }

/** One status line for battery optimization (Doze exemption). */
fun batteryOptimizationStatusLine(batteryOptimizationOn: Boolean): String =
    if (batteryOptimizationOn) {
        "Battery optimization is on for this app — the phone may put " +
            "it to sleep and stop the daily check and warnings."
    } else {
        "Battery optimization is off for this app — the daily check " +
            "and the checkpoint warnings will keep running."
    }

/**
 * The Home warning card body, or null when neither setting is holding the
 * app back. [batteryOptimizationOn] is true when the app is NOT exempt
 * from battery optimization.
 */
fun batteryWarningText(
    backgroundRestricted: Boolean,
    batteryOptimizationOn: Boolean
): String? {
    if (!backgroundRestricted && !batteryOptimizationOn) return null
    val parts = mutableListOf<String>()
    if (backgroundRestricted) {
        parts.add(
            "Background usage is off for this app — the phone may stop " +
                "the daily check and warnings."
        )
    }
    if (batteryOptimizationOn) {
        parts.add(
            "Battery optimization is on for this app — the phone may put " +
                "it to sleep and stop the daily check and warnings."
        )
    }
    return parts.joinToString(" ")
}

package com.workbox.app.automation

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.PackageManager

/**
 * Resolves an English app name ("youtube", "chrome", "settings") to an installed,
 * launchable app.
 *
 * Only apps that expose a launcher activity are considered; the manifest declares
 * a matching <queries> filter, so no broad package-visibility permission is needed.
 */
object AppCatalog {

    /** A launchable app with its user-visible label and package name. */
    data class App(val label: String, val packageName: String)

    /**
     * Finds the best match for [query] among the launcher apps, or null when
     * nothing matches. Exact label/package matches win, then contained matches.
     */
    fun find(service: AccessibilityService, query: String): App? {
        val wanted = normalize(query)
        if (wanted.isEmpty()) return null

        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val manager = service.packageManager
        var best: App? = null
        var bestScore = 0

        for (info in manager.queryIntentActivities(launcher, 0)) {
            val label = info.loadLabel(manager).toString()
            val pkg = info.activityInfo.packageName
            val score = scoreOf(wanted, normalize(label), normalize(pkg))
            if (score > bestScore) {
                bestScore = score
                best = App(label, pkg)
            }
        }
        return best
    }

    private fun scoreOf(wanted: String, label: String, pkg: String): Int = when {
        label == wanted || pkg == wanted -> 3
        label.contains(wanted) || wanted.contains(label) -> 2
        pkg.contains(wanted) -> 1
        else -> 0
    }

    /** Lower-case, trimmed, without a trailing "app" ("youtube app" matches YouTube). */
    private fun normalize(value: String): String =
        value.lowercase().trim().removeSuffix("app").trim()
}

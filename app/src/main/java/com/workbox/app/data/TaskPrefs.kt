package com.workbox.app.data

import android.content.Context

/** Remembers the last task text so the Work box is not empty after a restart. */
class TaskPrefs(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var lastTask: String
        get() = prefs.getString(KEY_TASK, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_TASK, value).apply()

    private companion object {
        const val PREFS_NAME = "workbox"
        const val KEY_TASK = "last_task"
    }
}

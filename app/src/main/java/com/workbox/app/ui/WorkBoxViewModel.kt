package com.workbox.app.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.workbox.app.automation.CommandParser
import com.workbox.app.automation.WorkBoxAccessibilityService
import com.workbox.app.data.TaskPrefs
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Holds the Work box text and mirrors the live status and log of the
 * accessibility service. The text survives rotation and app restarts.
 */
class WorkBoxViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = TaskPrefs(application)

    var taskText by mutableStateOf(prefs.lastTask)
        private set

    val status: StateFlow<WorkBoxAccessibilityService.Status> =
        WorkBoxAccessibilityService.status

    val log: StateFlow<List<WorkBoxAccessibilityService.LogEntry>> =
        WorkBoxAccessibilityService.log

    fun onTaskTextChanged(text: String) {
        taskText = text
        // Saving on every keystroke is fine at this size and keeps the logic simple.
        viewModelScope.launch { prefs.lastTask = text }
    }

    /** Parses the Work box and hands the steps to the service, if it is connected. */
    fun run() {
        val service = WorkBoxAccessibilityService.instance ?: return
        val steps = CommandParser.parse(taskText)
        if (steps.isNotEmpty()) service.runTask(steps)
    }

    fun stop() {
        WorkBoxAccessibilityService.instance?.stopTask()
    }
}

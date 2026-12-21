package com.workbox.app.automation

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The engine of the app. Android binds it when the user enables "WorkBox" under
 * Settings > Accessibility. Tasks typed in the Work box arrive through [runTask]
 * and are performed step by step on whatever app is on screen.
 *
 * The service acts only while a task from the app is running; it never reads,
 * stores or sends anything in the background.
 */
class WorkBoxAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var runningJob: Job? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        connected = this
        _status.value = Status.IDLE
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Nothing to observe: the service works on demand, not on events.
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        runningJob?.cancel()
        runningJob = null
        if (connected === this) {
            connected = null
            _status.value = Status.DISCONNECTED
        }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    /**
     * Runs the steps of one task in order. Unknown commands are skipped with a
     * warning and a failing step does not stop the rest, so one broken step can
     * never leave the rest of the task silently undone.
     */
    fun runTask(steps: List<Step>) {
        if (runningJob?.isActive == true) return
        if (steps.isEmpty()) return

        runningJob = scope.launch {
            _status.value = Status.RUNNING
            _log.value = listOf(LogEntry("Task started: ${steps.size} step${if (steps.size == 1) "" else "s"}"))

            var done = 0
            var failed = 0
            var skipped = 0
            val executor = StepExecutor(this@WorkBoxAccessibilityService)

            steps.forEachIndexed { index, step ->
                _log.value += LogEntry("[${index + 1}/${steps.size}] ${CommandParser.describe(step)}")

                val entry = if (step is Step.Unknown) {
                    skipped++
                    LogEntry("skipped: did not understand \"${step.raw}\" - see the README for supported commands", Level.WARN)
                } else {
                    val outcome = try {
                        executor.execute(step)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        StepExecutor.Outcome.failed(e.message ?: "unexpected error")
                    }
                    if (outcome.ok) done++ else failed++
                    LogEntry(outcome.message, if (outcome.ok) Level.INFO else Level.ERROR)
                }
                _log.value += entry

                delay(700) // let the screen settle before the next step
            }

            _log.value += LogEntry(
                "Task finished: $done ok, $failed failed, $skipped skipped",
                if (failed == 0) Level.INFO else Level.WARN,
            )
            _status.value = Status.IDLE
            runningJob = null
        }
    }

    /** Cancels the running task at the next step boundary. */
    fun stopTask() {
        runningJob?.cancel()
        runningJob = null
        _log.value += LogEntry("Task stopped", Level.WARN)
        _status.value = Status.IDLE
    }

    enum class Status { DISCONNECTED, IDLE, RUNNING }

    enum class Level { INFO, WARN, ERROR }

    data class LogEntry(val message: String, val level: Level = Level.INFO)

    companion object {
        private val _status = MutableStateFlow(Status.DISCONNECTED)

        /** Live connection state, observed by the UI. */
        val status: StateFlow<Status> = _status.asStateFlow()

        private val _log = MutableStateFlow<List<LogEntry>>(emptyList())

        /** Log of the last task, observed by the UI. */
        val log: StateFlow<List<LogEntry>> = _log.asStateFlow()

        @Volatile
        private var connected: WorkBoxAccessibilityService? = null

        /** The live service, or null while the user has not enabled it in settings. */
        val instance: WorkBoxAccessibilityService?
            get() = connected

        /** Clears the log, called from the UI. */
        fun clearLog() {
            _log.value = emptyList()
        }
    }
}

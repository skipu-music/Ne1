package com.workbox.app.automation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.PointF
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.delay

/**
 * Runs one [Step] on the device. Every command is retried for up to five seconds
 * while it waits for the screen to catch up (an app launching, a page loading),
 * and every failure produces a readable message instead of a crash.
 */
class StepExecutor(private val service: AccessibilityService) {

    /** Result of one executed step: whether it worked and what happened. */
    data class Outcome(val ok: Boolean, val message: String) {
        companion object {
            fun ok(message: String) = Outcome(true, message)
            fun failed(message: String) = Outcome(false, message)
        }
    }

    suspend fun execute(step: Step): Outcome = when (step) {
        is Step.OpenApp -> openApp(step.query)
        is Step.OpenUrl -> openUrl(step.url)
        is Step.Click -> click(step.text)
        is Step.TypeText -> typeText(step.text)
        is Step.Scroll -> scroll(step.direction)
        is Step.Swipe -> swipe(step.direction)
        is Step.Global -> global(step.action)
        Step.PressEnter -> pressEnter()
        is Step.Wait -> {
            delay(step.seconds * 1000L)
            Outcome.ok("waited ${step.seconds}s")
        }
        // The service skips unknown commands before they reach the executor;
        // this branch only exists so `when` stays exhaustive.
        is Step.Unknown -> Outcome.failed("unknown command")
    }

    // ---- Launching ---------------------------------------------------------------------

    private suspend fun openApp(query: String): Outcome {
        val app = AppCatalog.find(service, query)
            ?: return Outcome.failed("no installed app matches \"$query\"")
        val intent = service.packageManager.getLaunchIntentForPackage(app.packageName)
            ?: return Outcome.failed("${app.label} has no launchable screen")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            service.startActivity(intent)
            delay(1200) // let the new app draw its first screen
            Outcome.ok("opened ${app.label}")
        } catch (e: Exception) {
            Outcome.failed("cannot open ${app.label}: ${e.message ?: "unknown error"}")
        }
    }

    private suspend fun openUrl(url: String): Outcome =
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            service.startActivity(intent)
            delay(1200)
            Outcome.ok("opened $url")
        } catch (e: Exception) {
            Outcome.failed("cannot open $url: ${e.message ?: "no browser?"}")
        }

    // ---- Tapping -----------------------------------------------------------------------

    private suspend fun click(text: String): Outcome =
        attempt {
            val root = service.rootInActiveWindow ?: return@attempt null
            val node = findClickable(root, text) ?: return@attempt null
            if (node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                Outcome.ok("tapped \"$text\"")
            } else {
                Outcome.failed("\"$text\" is on screen but not tappable")
            }
        } ?: Outcome.failed("no tappable element containing \"$text\" appeared within 5s")

    /**
     * Depth-first search for a node whose text or content description contains
     * [text] and that can be clicked, either itself or through a clickable
     * ancestor (very common: a text label inside a clickable card).
     */
    private fun findClickable(root: AccessibilityNodeInfo, text: String): AccessibilityNodeInfo? {
        val wanted = text.trim()
        if (wanted.isEmpty()) return null
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val matches =
                node.text?.toString()?.contains(wanted, ignoreCase = true) == true ||
                    node.contentDescription?.toString()?.contains(wanted, ignoreCase = true) == true
            if (matches) {
                var candidate: AccessibilityNodeInfo? = node
                while (candidate != null) {
                    if (candidate.isClickable) return candidate
                    candidate = candidate.parent
                }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    // ---- Typing ------------------------------------------------------------------------

    private suspend fun typeText(text: String): Outcome =
        attempt {
            val field = service.rootInActiveWindow?.let { findEditable(it) }
                ?: return@attempt null
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
            if (field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
                Outcome.ok("typed \"${text.take(40)}\"")
            } else {
                // Some fields refuse SET_TEXT; pasting from the clipboard still works.
                val clipboard = service.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("WorkBox", text))
                if (field.performAction(AccessibilityNodeInfo.ACTION_PASTE)) {
                    Outcome.ok("pasted \"${text.take(40)}\"")
                } else {
                    Outcome.failed("text field found but cannot be filled")
                }
            }
        } ?: Outcome.failed("no text field appeared on screen within 5s")

    /**
     * The focused editable field if there is one, otherwise the first editable
     * field found anywhere in the active window.
     */
    private fun findEditable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var firstEditable: AccessibilityNodeInfo? = null
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (node.isEditable) {
                if (node.isFocused) return node
                if (firstEditable == null) firstEditable = node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return firstEditable
    }

    private fun pressEnter(): Outcome {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return Outcome.failed("press enter needs Android 11 or newer")
        }
        val field = service.rootInActiveWindow?.let { findEditable(it) }
            ?: return Outcome.failed("no text field is focused")
        return if (field.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)) {
            Outcome.ok("pressed enter")
        } else {
            Outcome.failed("this text field has no enter action")
        }
    }

    // ---- Gestures ----------------------------------------------------------------------

    private suspend fun scroll(direction: Direction): Outcome {
        // "scroll down" shows what is below, so the finger has to move up.
        val finger = when (direction) {
            Direction.DOWN -> Direction.UP
            Direction.UP -> Direction.DOWN
            else -> direction
        }
        return if (gesture(finger, fraction = 0.5f)) {
            Outcome.ok("scrolled ${direction.name.lowercase()}")
        } else {
            Outcome.failed("could not scroll")
        }
    }

    private suspend fun swipe(direction: Direction): Outcome =
        if (gesture(direction, fraction = 0.7f)) {
            Outcome.ok("swiped ${direction.name.lowercase()}")
        } else {
            Outcome.failed("could not swipe")
        }

    /** A straight finger swipe through the middle of the screen. */
    private suspend fun gesture(direction: Direction, fraction: Float): Boolean {
        val metrics = service.resources.displayMetrics
        val cx = metrics.widthPixels / 2f
        val cy = metrics.heightPixels / 2f
        val dx = metrics.widthPixels * fraction / 2f
        val dy = metrics.heightPixels * fraction / 2f
        val (start, end) = when (direction) {
            Direction.UP -> PointF(cx, cy + dy) to PointF(cx, cy - dy)
            Direction.DOWN -> PointF(cx, cy - dy) to PointF(cx, cy + dy)
            Direction.LEFT -> PointF(cx + dx, cy) to PointF(cx - dx, cy)
            Direction.RIGHT -> PointF(cx - dx, cy) to PointF(cx + dx, cy)
        }
        val path = Path().apply {
            moveTo(start.x, start.y)
            lineTo(end.x, end.y)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 350))
            .build()
        // Suspend until Android reports the gesture finished (or refused it).
        return suspendCoroutine { continuation ->
            val dispatched = service.dispatchGesture(
                gesture,
                object : AccessibilityService.GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        continuation.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        continuation.resume(false)
                    }
                },
                null,
            )
            if (!dispatched) continuation.resume(false)
        }
    }

    // ---- Global actions ----------------------------------------------------------------

    private fun global(action: GlobalAction): Outcome {
        val id = when (action) {
            GlobalAction.BACK -> AccessibilityService.GLOBAL_ACTION_BACK
            GlobalAction.HOME -> AccessibilityService.GLOBAL_ACTION_HOME
            GlobalAction.RECENTS -> AccessibilityService.GLOBAL_ACTION_RECENTS
            GlobalAction.NOTIFICATIONS -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
        }
        val what = when (action) {
            GlobalAction.BACK -> "went back"
            GlobalAction.HOME -> "pressed home"
            GlobalAction.RECENTS -> "opened recents"
            GlobalAction.NOTIFICATIONS -> "pulled down notifications"
        }
        return if (service.performGlobalAction(id)) {
            Outcome.ok(what)
        } else {
            Outcome.failed("$what: Android refused the action")
        }
    }

    // ---- Retry helper ------------------------------------------------------------------

    /**
     * Runs [block] until it returns an outcome or 5 seconds pass. Returning null
     * means "not ready yet, try again shortly" - typical while an app is still
     * loading and the wanted button is not on screen.
     */
    private suspend fun attempt(block: suspend () -> Outcome?): Outcome? {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            block()?.let { return it }
            delay(300)
        }
        return null
    }
}

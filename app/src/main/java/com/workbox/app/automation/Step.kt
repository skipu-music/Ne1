package com.workbox.app.automation

/** One direction, used by both scroll (where the content moves) and swipe (where the finger moves). */
enum class Direction { UP, DOWN, LEFT, RIGHT }

/** Global Android actions the accessibility service can trigger. */
enum class GlobalAction { BACK, HOME, RECENTS, NOTIFICATIONS }

/**
 * A single automation step produced by [CommandParser] from one English command.
 * The device-dependent side lives in [StepExecutor], which knows how to run each
 * of these on whatever app is currently on screen.
 */
sealed interface Step {
    /** Opens an installed app whose name or package matches [query], e.g. "open youtube". */
    data class OpenApp(val query: String) : Step

    /** Opens [url] in the default browser, e.g. "open example.com". */
    data class OpenUrl(val url: String) : Step

    /** Taps the first tappable element containing [text], e.g. "click Subscribe". */
    data class Click(val text: String) : Step

    /** Types [text] into the focused (or first found) text field, e.g. "type hello world". */
    data class TypeText(val text: String) : Step

    /** Scrolls the content so that more of it becomes visible, e.g. "scroll down". */
    data class Scroll(val direction: Direction) : Step

    /** Swipes with a finger gesture, e.g. "swipe right". */
    data class Swipe(val direction: Direction) : Step

    /** A global action such as back, home, recents or the notification shade. */
    data class Global(val action: GlobalAction) : Step

    /** Presses the keyboard's enter/action key on the focused text field (Android 11+). */
    data object PressEnter : Step

    /** Waits [seconds] before running the next step. */
    data class Wait(val seconds: Int) : Step

    /** A command the parser could not understand. It is skipped with a warning. */
    data class Unknown(val raw: String) : Step
}

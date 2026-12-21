package com.workbox.app.automation

/**
 * Turns plain English task text into [Step]s: one command per line, or several
 * commands separated by ";".
 *
 * The parser is pure Kotlin with no Android imports, so it is fully unit tested;
 * everything that needs a device lives in [StepExecutor].
 *
 * Supported commands (case-insensitive, one per line):
 *  - open youtube | open the WhatsApp app | open example.com
 *  - click Subscribe | tap on "Sign in"
 *  - type hello world | enter my note
 *  - search for funny cats          (types the text, then presses enter)
 *  - scroll down | scroll up | scroll left | scroll right
 *  - swipe up | swipe down | swipe left | swipe right
 *  - go back | press back
 *  - press home | go home
 *  - open notifications
 *  - open recents | recent apps
 *  - press enter
 *  - wait 3 seconds
 *
 * Anything else becomes [Step.Unknown] and is skipped with a warning when the
 * task runs, so one bad line never stops the rest of the task.
 */
object CommandParser {

    fun parse(input: String): List<Step> =
        input.lines()
            .flatMap { it.split(';') }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .flatMap(::parseOne)

    private val OPEN = Regex("^(open|launch|start)\\s+(the\\s+)?(.+?)(\\s+app)?$")
    private val CLICK = Regex("^(click|tap)(\\s+on)?\\s+(.+)$")
    private val TYPE = Regex("^(type|enter|write|input)\\s+(.+)$")
    private val SEARCH = Regex("^search(\\s+for)?\\s+(.+)$")
    private val SCROLL = Regex("^scroll(\\s+(up|down|left|right))?$")
    private val SWIPE = Regex("^swipe(\\s+(up|down|left|right))?$")
    private val WAIT = Regex("^wait(\\s+for)?\\s+(\\d+)\\s*(s|sec|secs|seconds)?$")
    private val NOTIFICATIONS = Regex("(open\\s+)?notifications")
    private val RECENTS = Regex("(open\\s+)?(recents|recent apps)")
    private val BACK = Regex("(press\\s+|go\\s+)?back")
    private val HOME = Regex("(press\\s+|go\\s+)?home")
    private val ENTER = Regex("(press\\s+)?enter")

    private fun parseOne(raw: String): List<Step> {
        // Matching happens on a lower-cased copy; arguments are cut from the
        // original by character range, so typed text keeps its case.
        val lower = raw.lowercase()

        SEARCH.find(lower)?.let { return listOf(Step.TypeText(text(raw, it, 2)), Step.PressEnter) }

        // Global actions are matched before the generic "open" so that
        // "open notifications" and "open recents" are not treated as apps.
        if (lower.matches(NOTIFICATIONS)) return listOf(Step.Global(GlobalAction.NOTIFICATIONS))
        if (lower.matches(RECENTS)) return listOf(Step.Global(GlobalAction.RECENTS))
        if (lower.matches(BACK)) return listOf(Step.Global(GlobalAction.BACK))
        if (lower.matches(HOME)) return listOf(Step.Global(GlobalAction.HOME))
        if (lower.matches(ENTER)) return listOf(Step.PressEnter)

        OPEN.find(lower)?.let { match ->
            val target = stripQuotes(text(raw, match, 3))
            return if (looksLikeUrl(target)) {
                listOf(Step.OpenUrl(withScheme(target)))
            } else {
                listOf(Step.OpenApp(target))
            }
        }

        CLICK.find(lower)?.let { return listOf(Step.Click(stripQuotes(text(raw, it, 3)))) }
        TYPE.find(lower)?.let { return listOf(Step.TypeText(stripQuotes(text(raw, it, 2)))) }
        SCROLL.find(lower)?.let { return listOf(Step.Scroll(direction(it, 2, Direction.DOWN))) }
        SWIPE.find(lower)?.let { return listOf(Step.Swipe(direction(it, 2, Direction.UP))) }
        WAIT.find(lower)?.let { return listOf(Step.Wait(it.groupValues[2].toInt())) }

        return listOf(Step.Unknown(raw))
    }

    /**
     * Cuts the same character range out of the original line that a regex group
     * matched in the lower-cased copy. Lowercasing does not move or remove any
     * characters in ordinary English text, so the ranges stay aligned.
     */
    private fun text(original: String, match: MatchResult, group: Int): String {
        val range = match.groups[group]?.range ?: return ""
        return original.substring(range.first, range.last + 1).trim()
    }

    private fun direction(match: MatchResult, group: Int, default: Direction): Direction =
        match.groups[group]?.value?.let { Direction.valueOf(it.uppercase()) } ?: default

    private val closingQuote = mapOf('"' to '"', '\'' to '\'', '\u201C' to '\u201D', '\u2018' to '\u2019')

    /** Removes a matching pair of surrounding quotes, e.g. `"Sign in"` becomes Sign in. */
    private fun stripQuotes(value: String): String {
        val trimmed = value.trim()
        val closing = closingQuote[trimmed.firstOrNull()] ?: return trimmed
        return if (trimmed.length >= 2 && trimmed.last() == closing) {
            trimmed.substring(1, trimmed.length - 1).trim()
        } else {
            trimmed
        }
    }

    private fun looksLikeUrl(value: String): Boolean =
        value.startsWith("http://") ||
            value.startsWith("https://") ||
            value.startsWith("www.") ||
            (value.contains('.') && !value.contains(' '))

    private fun withScheme(url: String): String = if (url.contains("://")) url else "https://$url"

    /** Short human-readable description of a step, shown in the UI and the log. */
    fun describe(step: Step): String = when (step) {
        is Step.OpenApp -> "Open app \"${step.query}\""
        is Step.OpenUrl -> "Open ${step.url}"
        is Step.Click -> "Tap \"${step.text}\""
        is Step.TypeText -> "Type \"${step.text}\""
        is Step.Scroll -> "Scroll ${step.direction.name.lowercase()}"
        is Step.Swipe -> "Swipe ${step.direction.name.lowercase()}"
        is Step.Global -> when (step.action) {
            GlobalAction.BACK -> "Go back"
            GlobalAction.HOME -> "Press home"
            GlobalAction.RECENTS -> "Open recents"
            GlobalAction.NOTIFICATIONS -> "Open notifications"
        }
        Step.PressEnter -> "Press enter"
        is Step.Wait -> "Wait ${step.seconds}s"
        is Step.Unknown -> "Unknown command"
    }
}

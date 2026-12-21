package com.workbox.app

import com.workbox.app.automation.CommandParser
import com.workbox.app.automation.Direction
import com.workbox.app.automation.GlobalAction
import com.workbox.app.automation.Step
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The parser is pure Kotlin, so every command shape is pinned down by a test.
 * The device-dependent executor is exercised manually and on a real device.
 */
class CommandParserTest {

    @Test
    fun `each line becomes one step`() {
        val steps = CommandParser.parse("open youtube\nclick Subscribe\nscroll down")
        assertEquals(
            listOf(
                Step.OpenApp("youtube"),
                Step.Click("Subscribe"),
                Step.Scroll(Direction.DOWN),
            ),
            steps,
        )
    }

    @Test
    fun `app names keep their case and filler words are dropped`() {
        assertEquals(listOf(Step.OpenApp("WhatsApp")), CommandParser.parse("open the WhatsApp app"))
    }

    @Test
    fun `urls go to the browser with a scheme`() {
        assertEquals(listOf(Step.OpenUrl("https://example.com")), CommandParser.parse("open example.com"))
        assertEquals(listOf(Step.OpenUrl("http://x.org")), CommandParser.parse("open http://x.org"))
    }

    @Test
    fun `click supports on and quotes`() {
        assertEquals(listOf(Step.Click("Sign in")), CommandParser.parse("tap on \"Sign in\""))
        assertEquals(listOf(Step.Click("Play")), CommandParser.parse("click Play"))
    }

    @Test
    fun `type keeps the original case`() {
        assertEquals(listOf(Step.TypeText("Hello World")), CommandParser.parse("type Hello World"))
    }

    @Test
    fun `search types the text and presses enter`() {
        assertEquals(
            listOf(Step.TypeText("weather today"), Step.PressEnter),
            CommandParser.parse("search for weather today"),
        )
    }

    @Test
    fun `global actions`() {
        assertEquals(listOf(Step.Global(GlobalAction.BACK)), CommandParser.parse("go back"))
        assertEquals(listOf(Step.Global(GlobalAction.BACK)), CommandParser.parse("press back"))
        assertEquals(listOf(Step.Global(GlobalAction.HOME)), CommandParser.parse("press home"))
        assertEquals(listOf(Step.Global(GlobalAction.NOTIFICATIONS)), CommandParser.parse("open notifications"))
        assertEquals(listOf(Step.Global(GlobalAction.RECENTS)), CommandParser.parse("open recents"))
        assertEquals(listOf(Step.Global(GlobalAction.RECENTS)), CommandParser.parse("recent apps"))
    }

    @Test
    fun `scroll and swipe directions with defaults`() {
        assertEquals(listOf(Step.Scroll(Direction.DOWN)), CommandParser.parse("scroll"))
        assertEquals(listOf(Step.Scroll(Direction.UP)), CommandParser.parse("scroll up"))
        assertEquals(listOf(Step.Swipe(Direction.UP)), CommandParser.parse("swipe"))
        assertEquals(listOf(Step.Swipe(Direction.LEFT)), CommandParser.parse("swipe left"))
    }

    @Test
    fun `wait accepts a unit and a for`() {
        assertEquals(listOf(Step.Wait(3)), CommandParser.parse("wait 3 seconds"))
        assertEquals(listOf(Step.Wait(5)), CommandParser.parse("wait for 5"))
        assertEquals(listOf(Step.Wait(2)), CommandParser.parse("wait 2s"))
    }

    @Test
    fun `press enter`() {
        assertEquals(listOf(Step.PressEnter), CommandParser.parse("press enter"))
        assertEquals(listOf(Step.PressEnter), CommandParser.parse("enter"))
    }

    @Test
    fun `unknown commands are kept as unknown steps`() {
        assertEquals(listOf(Step.Unknown("make coffee")), CommandParser.parse("make coffee"))
    }

    @Test
    fun `semicolons split commands on one line`() {
        val steps = CommandParser.parse("open youtube; scroll down")
        assertEquals(2, steps.size)
    }

    @Test
    fun `empty input produces no steps`() {
        assertEquals(emptyList<Step>(), CommandParser.parse("  \n\t\n"))
    }
}

# WorkBox

An Android app that performs tasks for you. Write what you want in plain
English in the **Work box**, press **Run**, and WorkBox carries the task out on
your device through its accessibility service.

```
open youtube
wait 3 seconds
scroll down
```

## How it works

1. Each line of the Work box is parsed into a step by a small, unit-tested
   English command parser (pure Kotlin, no device needed).
2. The steps are handed to an
   [accessibility service](app/src/main/java/com/workbox/app/automation/WorkBoxAccessibilityService.kt)
   that executes them on whatever app is on screen: finding nodes, tapping,
   typing, scrolling, dispatching gestures and global actions.
3. Every step reports back into the live log in the app, so you always see what
   happened and why. Unknown commands are skipped with a warning; a failing
   step never stops the rest of the task.

## Supported commands

One command per line (or separated by `;`). Everything is case-insensitive.

| Command | Example | What it does |
| --- | --- | --- |
| open an app | `open youtube`, `open the WhatsApp app` | Launches the best-matching installed app |
| open a website | `open example.com` | Opens the URL in the default browser |
| click / tap | `click Subscribe`, `tap on "Sign in"` | Taps the first tappable element containing that text |
| type / enter | `type Hello world` | Fills the focused (or first found) text field |
| search for | `search for weather today` | Types the text and presses enter |
| scroll | `scroll down`, `scroll up` | Scrolls the content |
| swipe | `swipe left`, `swipe right` | Finger swipe across the screen |
| go back | `go back` | Global back action |
| go home | `press home` | Global home action |
| notifications | `open notifications` | Pulls down the notification shade |
| recents | `open recents` | Opens the recent-apps screen |
| press enter | `press enter` | Presses the keyboard's enter key (Android 11+) |
| wait | `wait 3 seconds` | Pauses before the next step |

Fills happen with `SET_TEXT` first and fall back to clipboard paste, so most
fields work. Steps retry for up to 5 seconds while apps and pages load.

## Setup

**Requirements:** Android Studio (or Gradle 8.9+) and JDK 17. If you build from
the command line, generate the wrapper once with `gradle wrapper
--gradle-version 8.9`.

```bash
./gradlew :app:assembleDebug      # build
./gradlew :app:testDebugUnitTest  # run the parser tests
```

**Enable the service once:** open WorkBox, tap *Open accessibility settings*,
and switch on **WorkBox** under Android's accessibility settings. Android shows
its standard warning; the service only acts while a task from the app is
running and collects nothing.

## Privacy

- No `INTERNET` permission: the app cannot send anything anywhere.
- The accessibility service reads the screen only while a task runs.
- The only stored data is your last task text, kept on the device.

## Limits

An accessibility service can only act on what is on screen. Dynamic content,
native dialogs outside the active window, or apps that block accessibility
tools may need extra steps (a `wait`, or a `click` on a different element).

## Project layout

```
app/src/main/java/com/workbox.app/
  automation/   Step model, English parser, executor, app catalog, the service
  data/         Small preferences wrapper
  ui/           Compose UI: Work box, step preview, live log
  MainActivity.kt
app/src/test/   Unit tests for the parser
```

## License

[MIT](LICENSE)

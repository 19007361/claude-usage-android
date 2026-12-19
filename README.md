# Claude Usage for Android and Wear OS

An unofficial tracker for your Claude subscription limits: the **5-hour** window and the
**weekly** window. It shows them in a phone app, a home-screen widget and a Wear OS watch tile,
and sends notifications before you run out or before unused weekly usage expires.

> Not affiliated with or endorsed by Anthropic. It reads the same numbers as the
> *Settings > Usage* page on claude.ai, through endpoints that are undocumented and can change
> at any time.

## Features

- **Phone app:** both windows with percentage, time to reset and exact reset time.
- **Home-screen widget:** 2x1 (resizable to 1x1). Green = 5-hour, orange = week, red at 90% or
  more. A white tick on each bar shows the expected pace (how much of the window has passed).
  Tap it to open the app.
- **Notifications (on by default, all adjustable in Settings > Usage alerts):**
  - when a window reaches 90% used (choose 50-95%, and which windows);
  - 3 hours before the weekly reset if you still have weekly usage left (choose 1-24 hours).
    If that falls in quiet hours (default 22:00-07:00), it comes 2 hours before quiet hours
    start on the evening before instead (20:00 by default).
- **Setup guide:** shown when the app first opens, and any time from *How to set up* on the
  home screen.
- **Wear OS tile** (tested on Samsung Galaxy Watch): two rings with pace dots and the reset
  times. The phone does the fetching and sends only the numbers to the watch. Your login never
  leaves the phone.
- **Wear OS watch face** (optional, Wear OS 5 or newer), laid out like Samsung's info-board
  faces: the same two rings round the edge, the time with seconds, the day and date, both
  percentages with time to reset, and six complication slots you can change (long-press the
  face > Customise): two curved text slots (e.g. next event, now playing), three round slots
  (e.g. WhatsApp, battery, steps) and a wide one (e.g. weather). Built with Watch Face Format, so it works on Wear OS 6,
  which blocks older code-based watch faces. The watch app also offers "Claude 5-hour usage"
  and "Claude weekly usage" complications for any other watch face.

## Install (sideload)

### Phone

1. Download `claude-usage-phone.apk` from the [Releases](../../releases) page (or from the
   latest *Build APKs* run under *Actions*).
2. Open it on the phone and allow installing from that source when asked.
3. Open **Claude Usage**. A setup guide appears; after it, allow notifications and sign in.
4. Add the widget: long-press the home screen > Widgets > Claude Usage.

### Watch (optional)

The watch APK must come from the **same release or build run** as the phone APK, because both
need the same signing key to talk to each other.

1. On the watch: Settings > About watch > Software > tap *Software version* 7 times to enable
   Developer options.
2. Settings > Developer options: turn on **ADB debugging** and **Wireless debugging**. Note the
   IP address and port shown (pair first with *Pair new device* if asked).
3. On a computer with [platform-tools](https://developer.android.com/tools/releases/platform-tools):
   ```bash
   adb pair <watch-ip>:<pairing-port>      # only the first time, enter the code from the watch
   adb connect <watch-ip>:<port>
   adb -s <watch-ip>:<port> install claude-usage-watch.apk
   adb -s <watch-ip>:<port> install claude-usage-watchface.apk   # optional watch face
   ```
4. Tile: swipe to the end of the tiles > **+** > add **Claude usage**.
5. Watch face: long-press the current face, swipe to the end > **+** (Add watch face) > **Claude usage**.
   Install `claude-usage-watch.apk` first; the face gets its numbers from it.
6. Turn wireless debugging off again afterwards.

## Signing in

You need your claude.ai **session token** (the `sessionKey` cookie). The app has two ways:

1. **Sign in with claude.ai** opens claude.ai inside the app. Use the email login code
   (Google sign-in is blocked in embedded browsers). The app picks up the token by itself.
2. **Paste the token**, which the app explains step by step:
   1. On a computer, open claude.ai in Chrome, Edge, Brave or Firefox and log in.
   2. Press F12 (Mac: Cmd + Option + I).
   3. Chrome/Edge/Brave: *Application* tab. Firefox: *Storage* tab.
   4. Open *Cookies* > `https://claude.ai`.
   5. Copy the value of `sessionKey` (it starts with `sk-ant-sid`).
   6. Paste it into the app and tap *Use this cookie*.

**Treat the token like a password.** Anyone who has it can use your Claude account. The app
stores it encrypted (Android Keystore), sends it only to claude.ai, excludes it from backups and
deletes it when you sign out. Never put it in an issue, a commit or a chat.

## Build it yourself

Needs JDK 17 and the Android SDK (or Android Studio).

```bash
./gradlew testDebugUnitTest
./gradlew :app:assembleDebug :wear:assembleDebug :watchface:assembleDebug
```

Debug APKs from the same computer share that computer's debug key, so the phone and watch
builds work together.

For release builds with your own key, create `keystore.properties` in the project root (it is
git-ignored):

```properties
storeFile=/absolute/path/to/release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

then run `./gradlew :app:assembleRelease :wear:assembleRelease`. Without that file, release
builds fall back to the debug key.

### GitHub Actions

`.github/workflows/build.yml` runs the tests and builds both APKs on every push. Pushing a tag
like `v1.0.0` also attaches the APKs to a GitHub Release. To sign with a fixed key (so updates
install over older versions), add these repository secrets: `SIGNING_KEYSTORE_BASE64`
(`base64 -i release.jks`), `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`.

## How it works

| Piece | File |
|---|---|
| claude.ai calls (`/api/organizations`, `/api/organizations/{id}/usage`) | `app/.../data/UsageApi.kt` |
| Response parsing (change this if the format changes) | `app/.../data/Parser.kt` |
| Encrypted token storage, cached values, settings | `app/.../data/UsageRepository.kt` |
| Background refresh (WorkManager, every 15 min or more) | `app/.../data/Scheduler.kt` |
| Notifications and reminder timing | `app/.../data/Alerts.kt` |
| Sending numbers to the watch (Wear Data Layer) | `app/.../data/WearSync.kt` |
| App screens | `app/.../ui/Screens.kt` |
| Widget (Glance) | `app/.../widget/UsageWidget.kt` |
| Watch tile | `wear/.../UsageTileService.kt` |
| Usage complications (feed the watch face) | `wear/.../UsageComplications.kt` |
| Watch face (Watch Face Format XML, generated) | `watchface/src/main/res/raw/watchface.xml`, `watchface/tools/generate_watchface.py` |

## License

MIT. See [LICENSE](LICENSE).

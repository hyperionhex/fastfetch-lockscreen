# Fastfetch Lock Screen

Turns a crDroid lock screen clock into a small Linux terminal with a living eye and five pages you can swipe through. An LSPosed module for rooted phones.

> [!WARNING]
> **Tested on one phone only: a Poco F3 with crDroid 13.2 (Android 17).** It needs crDroid's own lock screen clocks, so it does nothing on other ROMs.
> It runs inside System UI, the app that draws your lock screen. A bug there could crash the lock screen.
> Back up first. Provided as is, with no warranty. You use it at your own risk.

![The five pages, and the green theme](preview.png)

(Drawn by the design preview with example data.)

| Page | Shows |
|---|---|
| `fastfetch` | Time, system info, battery, and a log of which apps have notifications |
| `htop` | Memory, storage, battery and a live power graph |
| `music` | The current song, album picture as dots, and back, pause and skip buttons |
| `cal` | This month, and how much of the day, week, month and year has passed |
| `cmatrix` | Matrix rain for 8 seconds |

**The eye** looks around, blinks, follows your swipes, looks at new notifications, glows while charging, and gets sleepy at 15% battery.

## Use

- **Swipe sideways** on the clock, or tap a tab name, to change page. Swiping up still unlocks.
- **Hold a finger still on the clock** for about half a second to switch between black and white and green.
- **Change the name in the prompt:** `adb shell settings put global termclock_prompt me@phone`, then turn the screen off and on.

## Install

1. Install [Zygisk Next](https://github.com/Dr-TSNG/ZygiskNext) (KernelSU) and [LSPosed](https://github.com/LSPosed/LSPosed), then restart.
2. Download the APK from [Releases](https://github.com/hyperionhex/fastfetch-lockscreen/releases), install it, and turn on **Terminal Clock** in LSPosed with only **System UI** ticked.
3. In crDroid's settings, choose lock screen clock **style 6**. The module replaces that one style only.
4. Restart.

To remove it, uninstall the app and restart. If the lock screen keeps crashing and USB debugging works, run `adb uninstall local.termclock` and restart.

## Privacy

- The app has **no internet permission**, and its code sends nothing anywhere.
- The log shows app names, counts and times. It never shows titles or messages.
- Anyone holding the locked phone can see the pages, including the song title.

## Risks

- **Not tested:** other phones, other ROMs, Magisk, APatch, tablets and long-term use.
- **ROM updates can break it.** Turn it off before updating.
- **Root has its own risks**, and banking apps may refuse to run.
- If drawing fails, the clock is designed to stop instead of crashing the lock screen. **This has never been tested with a real failure.**
- **Battery use has not been measured.** Animations stop when the screen is off.

## Build

See `src/build.sh`. The first run makes your own signing key. Keep it private.

## Credits

- Built with the help of AI (Claude).
- The eye is made from the [crDroid](https://crdroid.net) logo in its source code (Apache 2.0). This project is not made or approved by crDroid.
- Fonts: DejaVu Sans Mono ([licence](https://dejavu-fonts.github.io/License.html)).

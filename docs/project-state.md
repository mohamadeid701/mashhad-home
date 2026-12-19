# Project State - مشهد هوم

**Date**: 2026-12-19
**Version**: 0.3.0 on branch `trial/0.3.0`
**Not merged to main.** Main is still `431a84f` (0.1.0). `trial/0.2.0` stays at `6736964`.

## Done
- Prayer starts with a country, then a city when that country has more than one.
- Country, city, visible cards, and the chosen Max edition stay in SharedPreferences across reboot.
- `BootReceiver` opens مشهد هوم after boot. It cannot forcibly replace the ROM launcher.
- Settings includes "اجعلها الشاشة الرئيسية", which opens the system home picker when the box allows it.
- Clock is 64sp. App tiles are larger rounded cards.
- Downloader edition `com.mashhadmax.tv` is preferred when it is installed and the user has not chosen another installed edition.
- The download button opens only an `https://mashhadmax.com/...apk` link. Max is not bundled.

## Still needs Muhammad's box
Whether the Baumen ROM keeps مشهد هوم as the default home after a real power cycle, and whether the boot open is allowed on that Android version.
## Later
Quran card, extra themes, cleaner, azan screensaver.

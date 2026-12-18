# Project State - مشهد هوم

**Date**: 2026-12-19
**Version**: 0.2.0 trial on branch `trial/0.2.0` (not merged to main)

## Done
- Original launcher code is in this repo. Nothing was copied from Sukoon, Luncher, or Koolest.
- Package: `shop.mashhad.home`
- 0.1.0 looked for `shop.mashhad.tv` only. That is a different app, so مشهد ماكس looked missing.
- 0.2.0 discovers the three Mashhad Max ids from mashhad-tv `android-tv/max/build.gradle.kts`:
  - `com.mashhadmax.tv` (panel / site)
  - `com.mashhadmax.tv.play` (Google Play)
  - `com.mashhadmax.tv.lab` (trial)
- One installed edition opens. Several editions ask once and the choice is saved. None offers the official https://mashhadmax.com APK with the user's consent. The Max APK is not bundled.
- Prayer times use a city the user picks. No location permission.
- The user can hide the Max card and the prayer card. The choice is stored on device.
- Quran card and extra themes stay later.
- Trial APK 0.1.0: https://github.com/mohamadeid701/mashhad-home/releases/tag/v0.1.0-trial

## Still open
Prayer screensaver, cleaner tools, file transfer, lyrics, weather, Quran card, extra themes, and license choice.
The trial is signed with a debug key, so a later release key will not update over it without uninstalling.
Device checks (remote, back, launching Max, prefs after reboot) still need Muhammad's box. JVM tests do not replace that.

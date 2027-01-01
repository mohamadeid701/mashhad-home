# Project State - مشهد هوم

**Date**: 2026-12-27
**Version**: 0.9.0 on branch `trial/0.9.0` (0.8.2 stays on `trial/0.8.2`)
**Not merged to main.** Main is still `431a84f` (0.1.0). `trial/0.2.0` stays at `6736964`.

## Done
- Prayer starts with a country, then a city when that country has more than one.
- Country, city, visible cards, and the chosen Max edition stay in SharedPreferences across reboot.
- `BootReceiver` opens مشهد هوم after boot. It cannot forcibly replace the ROM launcher.
- Settings includes "اجعلها الشاشة الرئيسية", which opens the system home picker when the box allows it.
- Clock is 64sp. App tiles are larger rounded cards.
- Downloader edition `com.mashhadmax.tv` is preferred when it is installed and the user has not chosen another installed edition.
- The download button opens only an `https://mashhadmax.com/...apk` link. Max is not bundled.

## 0.3.2 (2026-12-25, branch `trial/0.4.0`, on top of `trial/0.3.0`)
- Opening an app that was removed or disabled shows a message and refreshes the row. It used to crash the launcher.
- The home screen is rebuilt only when apps, choices, or the prayer day changed. Returning from an app keeps the focus and does not reload icons.
- App row is RTL. Focus frames are no longer clipped on tiles, card buttons, or lists.
- Icon and TV banner are the words "مشهد هوم" (outlines of Cairo Bold, SIL Open Font License), following the wordmark-only rule.
- Gradle wrapper 8.11.1 is committed, which `docs/release-signing.md` on PR 1 needs.

## 0.4.0 (2026-12-25, same branch)
- Prayer times for every country: 4441 cities in a text file inside the app, and a calculation method per country (`PrayerMethod`).
- The method and the asr school can be changed in settings. Both reset to automatic when the country changes.
- Northern summers use the angle-based share of the night. 0.3.1 showed fajr and isha at the same minute in Berlin.
- Defaults for Syria, Lebanon, Iraq, Palestine, Oman, Yemen, and Bahrain still need a check against an official timetable. Details in TRIAL-0.4.0.md.

## 0.4.1 (2026-12-25, branch `trial/0.4.1`)
- Look taken from the Mashhad app: cinema backdrop, Cairo, glass panels, gold focus. Colours and shapes live in `Look.kt`.
- The approved Mashhad logo is shown on the Max card only, from its file. The launcher name stays text.
- Prayer card is a six-cell table that marks the next prayer and counts down to it. It updates with the clock, so it follows midnight without a rebuild.
- Western digits everywhere (clock, date, prayer times), also on a box set to Arabic.
- An open list blocks the remote from the screen behind it, and Back returns to the button that opened it.
- Apps with a TV banner show it in their tile. Not yet seen with a real app.
- Open question for the owner: the package id still contains `.shop`.

## 0.4.2 (2026-12-27, branch `trial/0.4.2`)
- The Max card and its settings row are hidden for now, not removed (`MAX_CARD` in `HomeActivity.kt`). Mashhad is one ordinary tile named «مشهد» in the app row.
- The prayer card alone sits on the left half and the right half shows the background (0.4.4). The clock follows the chosen city.
- 0.4.3: trial builds use the id `shop.mashhad.home.test`, install beside 0.4.1, and open on Makkah. Details in TRIAL-0.4.2.md.

## 0.5.0 (2026-12-27, branch `trial/0.5.0`)
- Ramadan look the owner chose on a trial stream (no viewer votes recorded, the vote may be repeated): dhikr arch, swinging lanterns, one of four palettes. Details in TRIAL-0.5.0.md.

## 0.5.1 (2026-12-27, branch `trial/0.5.1`)
- Settings choose the colour (purple, green, navy, wine) and whether the lanterns move. Both are saved. Details in TRIAL-0.5.1.md.

## 0.6.0 (2026-12-30, branch `trial/0.6.0`)
- Owner: Mashhad identity first, Ramadan as a theme. `Palette.MASHHAD` is the default look; the four Ramadan colours stay.
- Mashhad is the first tile and the first focus. Edition order: saved, Google Play, site, lab. Not installed: a tile with the approved logo opens the official download. The old Max card code is gone.
- New: Hijri date (Umm al-Qura, shift of a day in settings), day card (ayah and hadith), adhkar with a reader, settings with the real home screen as a live preview, 12/24 hour clock.
- Religious text is built by `scripts/build-daily.py` from source collections and never typed by hand. It still needs a human review and a licence check before any public release.
- The big clock is the box's own clock again.
- Signed with a throwaway key here, so the earlier trial has to be removed before installing.

## 0.6.1 (2026-12-30, branch `trial/0.6.1`)
- Prayer card: the current prayer time and the time left until the next one on top, all six times below, the current one in solid gold. The mark moved from the next prayer to the current one, by the owner's word.
- The card itself takes the remote; OK opens the place picker. The button inside it is gone.
- Owner's emulator photo of 0.6.0: real app banners show in the tiles.

## 0.6.2 (2026-12-30, branch `trial/0.6.2`)
- Owner, by voice: no app name on the home screen; adhkar and settings stay but small; weather in the freed place.
- Top line: clock, Gregorian and Hijri dates, weather, two small buttons. It is shorter, and the two cards are taller.
- Weather for the prayer city from open-meteo.com, hourly, with a switch in settings. Not yet seen with a live answer: the service refused this workspace for its daily limit. Source for a public release is the owner's decision.

## 0.6.3 (2026-12-30, branch `trial/0.6.3`)
- Seen on the owner's emulator with 0.6.2: live weather works (8°, light rain, Berlin).
- The system's "Default home app" screen is see-through and in English; the owner took its description line for an error. We now go dark behind it and show the steps in Arabic.

## 0.6.4 (2026-12-30, branch `trial/0.6.4`)
- Owner's video of 0.6.3: the emulator is Google TV and takes the home app choice back by itself. Not our bug.
- New setting «الفتح مع تشغيل البوكس»: the overlay permission, so `BootReceiver` may open the launcher six seconds after boot. Not yet seen on a device.
- The Home button still opens Google TV. An accessibility service would catch it; the owner has not decided.

## 0.6.5 (2026-12-30, branch `trial/0.6.5`)
- Settings row «نسخة مشهد», only when more than one edition is installed: it picks which edition the one Mashhad tile opens. The picker had been lost with the Max card in 0.6.0.

## 0.7.0 (2026-12-30, branch `trial/0.7.0`)
- minSdk 26 -> 21, with core library desugaring for java.time, fonts copied out of the APK on old Android, and an arithmetic Hijri fallback.
- «ابدأ على»: an app the box opens once after each start (a receiver's satellite channels). Off by default.
- Screens run without a crash against Android 5.0, 6.0, 7.1, 9 and 14 classes in Robolectric. Not yet on a real old device, and desugared java.time is unproven there.

## 0.7.1 (2026-12-30, branch `trial/0.7.1`)
- The app chat tested 0.6.5 on the owner's Google TV emulator: after a reboot the launcher opened itself and stayed. Its notes are applied here, each checked in code first.
- Boot: opens after one second, looks again at 6, 12 and 25 seconds, stops at the first key press.
- TV inputs through Android's TV framework, as a tile and in «ابدأ على». Unseen on a device with inputs.
- Open: power-off from the remote (untested), and an accessibility service for the Home button (owner decides).

## 0.7.2 (2026-12-31, branch `trial/0.7.2`)
- First run on the owner's real box (0.7.1 by Downloader from `mashhad.shop/download/home71.apk`).
- Cards are display only. The Arabic guide now comes before the system screen. The trial updates itself from `mashhad.shop/download/home.txt`.
- Open for the owner: move the update address to mashhadmax.com, where to keep the trial signing key, and no self-update in a Play edition.
- Self-install was never run on a device.

## 0.7.3 (2026-12-31, branch `trial/0.7.3`)
- Star-lattice backdrop for the Mashhad look (cinema kept as a choice), more see-through cards, a dressed day card, adhkar inside settings, smaller app tiles, width fixed at 960dp.
- First build meant to arrive by self-update.

## 0.7.4 (2026-12-31, branch `trial/0.7.4`)
- The owner's box forgets the home choice after a restart. Open-at-boot is now the main path, offered right after the home choice, and settings show a report of the last start.
- Long press on an app: move it or uninstall it.

## 0.7.5 (2026-12-31, branch `trial/0.7.5`)
- A sixth look, «المسجد», from the owner's reference picture.
- Still open: the launcher does not come back after a restart on the owner's box. Waiting for the report line at the bottom of settings, and for his word on an accessibility service.

## 0.7.6 (2026-12-31, branch `trial/0.7.6`)
- Owner's decision: build the accessibility service for the Home button, for the trial. Built as `HomeKeyService`, off by default, with an Arabic explanation before the system screen and a row into the box's settings.
- Never run on a device yet.

## 0.7.8 (2026-12-31, branch `trial/0.7.8`)
- Confirmed on the owner's box with 0.7.7: the service answers the Home button and survives a restart. It did not open the launcher at the start: two mistakes of ours, fixed here.

## 0.8.0 (2026-12-31, branch `trial/0.8.0`)
- Confirmed on the owner's box with 0.7.8: the launcher opens by itself after a restart, after a few seconds.
- Four looks redrawn as scenes, live weather in the sky, uniform app icons, one menu tile. Smoothness on his box not seen yet.

## 0.8.1 (2026-12-31, branch `trial/0.8.1`)
- Owner on his box: likes the looks. The clock showed 23:04 with Berlin chosen at 05:04. The box is set to American time and the clock followed the box. Clock and dates follow the chosen city now, which replaces the 0.6.0 line "the big clock is the box's own clock".

## 0.8.2 (2026-12-31, branch `trial/0.8.2`)
- Owner: the line and its light must keep moving by night too, from isha until it reaches fajr, with the light changing gradually. Done in all four looks. «شوف اليوم كامل» in the menu plays the day in 45 seconds.

## 0.9.0 (2027-01-01, branch `trial/0.9.0`)
- Fifth look «صور»: 14 free photographs, changing with the prayers or one chosen. Sources in docs/PHOTOS.md.
- Next, shown to the owner as pictures and waiting for his choice: four clock models, and two ways to show the adhan time and the prayer after it.

## Still needs Muhammad's box
Whether the Baumen ROM keeps مشهد هوم as the default home after a real power cycle, and whether the boot open is allowed on that Android version.
## Later
Quran card, extra themes, cleaner, azan screensaver.

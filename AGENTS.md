# AGENTS.md - مشهد هوم (Mashhad Home)

## Read first
1. [docs/PLAN.md](docs/PLAN.md) is the living plan. It can expand. Do not treat an open item as locked.
2. [docs/project-state.md](docs/project-state.md) records what was actually decided and what changed.
3. The owner is the sole decision maker. Explain choices briefly in Arabic.

## What this is
**مشهد هوم** is a separate, owned Android TV / Google TV launcher that carries the Mashhad identity and puts the Mashhad app first.
It is not a full Android ROM and it is not the Mashhad Max streaming app.

## Rules that stay unless the owner changes them
- Keep the launcher in this repository, separate from Mashhad Max.
- Do not invent logos or emblems. Wordmark text only unless the owner supplies a file. The approved Mashhad logo may appear only where it stands for the Mashhad app (its tile), from its file and unchanged.
- Performance on low-RAM TV boxes comes before extra features.
- Arabic-first, RTL-friendly. The default look is the Mashhad one (navy #020816, gold #E6BC6A); the Ramadan look is a theme beside it.
- Free app. Do not add a paywall unless asked.
- Ship small. One testable step at a time. New ideas go into PLAN.md as open or later, they are not built in the same step.
- Do not copy another project's source into this repo until the license is checked and the owner agrees to that base.
- The owner said they do not know design or programming. Choose the safest option and say why in one or two Arabic sentences.

## How to expand the idea
When the owner adds a feature, a name, or a change:
- Update PLAN.md first (move the item between ثابت / مفتوح / لاحقاً).
- Then change code only for the current phase.
- Never rewrite the whole app to fit a new idea if a small addition works.

## Current phase
Phase 1 trial is on branch `trial/0.9.0` (version 0.9.0), not merged to main. Read docs/TRIAL-0.6.0.md to TRIAL-0.9.0.md first.
`trial/0.8.2` remains the previous trial.
- Photographs live only in the «صور» look (`Photos.kt`). None goes in without its page, maker and licence in docs/PHOTOS.md, and a test stops the build otherwise. Historic places and nature only: no paid photos, no recognisable faces, no modern buildings with an owner's rights.
- In every look the light is always on its way from the prayer that came in to the next one, also through the night from isha back to fajr (owner, 2026-12-31). `SunPath` gives the way, `Scene.lamp`, `along` and `passed` the light. No jump at a prayer or at midnight, and no light in the east before fajr. A new look must do the same.
- Everything on the home screen keeps the time of the chosen city: clock, both dates, ayah of the day, prayers (`zoneOf`). The box's own zone is used only while no city is chosen, because many boxes come set to American time. Never call `LocalDate.now()` or a formatter without that zone.
- Looks are scenes since 0.8.0 (`Scene.kt`): «مشهد» a strip of film, «الأفق» the sky of this hour, «رمضان» a lantern for each prayer in four colours, «المسجد» an arcade. One home layout serves all of them. A new look is a new `Scene`, drawn from our own shapes on the 960 canvas, with one idea of its own and the current prayer clear from across the room. The older notes below about cards, `showMosqueHome`, `StarLattice` as a view and the top buttons describe earlier trials.
- Settings and adhkar are behind one tile, «القائمة», after Mashhad in the app row (owner, 2026-12-31). The remote stops on nothing above the app row. Every app icon is given the same rounded square by `AppIcon`, never redrawn or recoloured.
- `HomeKeyService` works on the owner's box (Home button confirmed 2026-12-31). It needs `CATEGORY_HOME` in `<queries>`: without it Android 11+ hides the box's home screen from us. Never remove that line.
- On the owner's box the Home button goes to Google's screen whatever is chosen. He approved an accessibility service for the trial on 2026-12-31: `HomeKeyService`, off until the user turns it on. It sees the Home button and the front app's package name, nothing else. Keep it out of any Google Play edition until Google approves it, and never widen what it reads.
- A sixth look, «المسجد» (`Palette.MOSQUE`), has its own layout in `showMosqueHome`: clock in the middle, prayer card with `MosqueArt`, apps in a glass bar. It came from a picture the owner sent as a layout reference.
- The owner's real box (Android TV) accepts the home choice and forgets it after a restart. «الفتح مع تشغيل البوكس» is the main path; the home-choice row is last. Settings end with a report of the last start.
- A long press on an app tile moves it along the row or opens Android's uninstall question. The order is saved in `HomeStore.appOrder`.
- The Mashhad look now sits on the star lattice (`StarLattice`); the cinema picture is a choice in settings. The top line keeps one button, settings; adhkar open from inside it (owner, 2026-12-31).
- The screen width is fixed at 960dp in `attachBaseContext`, so sizes match on 720p, Full HD and 4K. Draw every size for that canvas.
- The prayer card and the day card are display only: the remote does not stop on them (owner, 2026-12-31). Their choices live in settings.
- The trial updates itself from `mashhad.shop/download/home.txt` (`Updater.kt`). That address is for the trial only and must move to mashhadmax.com before a public release. A Google Play edition must be built without the updater.
- The app must run from Android 5.0 (minSdk 21) up, weak boxes and satellite receivers included (owner, 2026-12-30). Guard any call newer than API 21, load fonts through `Look.font`, and keep lint free of NewApi.
- Google TV refuses another home app (seen on the owner's emulator). The launcher opens itself after boot once the user grants "appear over other apps". Catching the Home button needs the accessibility service (built in 0.7.6, by the owner's decision).
- The owner does not read English. Any system screen we open in English gets an Arabic guide shown before it, never behind it: the system screen is see-through on his box.
- The home screen does not show the app's name (owner, 2026-12-30). The top line is clock, dates, weather, and one small button.
- Weather asks open-meteo.com directly, for the trial only. Do not ship it to the public before the owner decides the source (docs/TRIAL-0.6.2.md).
- Looks: the Mashhad look (navy, gold, cinema backdrop) is the default, and the Ramadan look in four colours is a choice in settings. Both live in `Palette.kt`, `Look.kt` and `Ramadan.kt`. Palette ids are saved on devices: never rename one.
- Mashhad is the first tile of the app row. Prefer the saved edition, then Google Play (`com.mashhadmax.tv.play`), then the site edition (`com.mashhadmax.tv`). The owner set this order on 2026-12-30.
- Religious text (ayat, hadith, adhkar) is never typed or edited by hand. Change `scripts/hadith-candidates.txt` or the ayah list in `scripts/build-daily.py` and rebuild the file. Quran text is copied verbatim, marks included.
- Currencies, football and recitation are the next phase and need the owner's choice of data source. Do not add them from a guess.
Read docs/TRIAL-0.4.0.md before changing prayer, and docs/TRIAL-0.3.0.md before changing boot.
City ids are saved on devices. Never rename one in `mashhad-cities.txt`; change `scripts/build-cities.py` and rebuild the file.

# AGENTS.md - مشهد هوم (Mashhad Home)

## Read first
1. [docs/PLAN.md](docs/PLAN.md) is the living plan. It can expand. Do not treat an open item as locked.
2. [docs/project-state.md](docs/project-state.md) records what was actually decided and what changed.
3. The owner is the sole decision maker. Explain choices briefly in Arabic.

## What this is
**مشهد هوم** is a separate, owned Android TV / Google TV launcher for the مشهد ماكس ecosystem.
It is not a full Android ROM and it is not the Mashhad Max streaming app.

## Rules that stay unless the owner changes them
- Keep the launcher in this repository, separate from Mashhad Max.
- Do not invent logos or emblems. Wordmark text only unless the owner supplies a file. The approved Mashhad logo may appear only where it stands for the Mashhad app (the Max card), from its file and unchanged.
- Performance on low-RAM TV boxes comes before extra features.
- Arabic-first, RTL-friendly, dark cinematic look (navy #020816, gold #E6BC6A) unless the owner changes the palette.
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
Phase 1 trial is on branch `trial/0.5.1` (version 0.5.1), not merged to main.
`trial/0.5.0` remains the previous trial. The look is the Ramadan one: read docs/TRIAL-0.5.0.md and docs/TRIAL-0.5.1.md before changing it. Palette ids are saved on devices: never rename one. The Max card is hidden on purpose: read docs/TRIAL-0.4.2.md. The look follows the Mashhad app and lives in `Look.kt`: read docs/TRIAL-0.4.1.md before changing it.
Read docs/TRIAL-0.4.0.md before changing prayer, and docs/TRIAL-0.3.0.md before changing boot or the Max card.
City ids are saved on devices. Never rename one in `mashhad-cities.txt`; change `scripts/build-cities.py` and rebuild the file.
Prefer the downloader package `com.mashhadmax.tv` when it is installed, unless the user already saved another installed edition.
Do not add the Quran card or extra themes until the owner approves a design.

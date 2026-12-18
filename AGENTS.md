# AGENTS.md - مشهد هوم (Mashhad Home)

## Project Overview
**مشهد هوم** is a clean, fast, ad-free Android TV / Google TV launcher.
It is designed as the home screen experience for the **مشهد ماكس** (Mashhad Max) ecosystem.

- **Name**: مشهد هوم / Mashhad Home
- **Purpose**: Replace bloated stock launchers with a calm, premium, Arabic-friendly home screen that prominently features Mashhad Max.
- **Base**: Inspired by and initially forked/adapted from [Sukoon TV](https://github.com/MultiX0/sukoon-tv).
- **Distribution**: Primarily via website (APK). Google Play attempt may have restrictions.
- **License**: To be decided (prefer MIT or GPL-3.0 compatible with base).

## Brand & Design Principles
- Dark cinematic style (navy #020816, gold #E6BC6A, ivory accents).
- Arabic-first, RTL-friendly.
- Family-oriented, calm, no ads, no tracking, no clutter.
- Netflix-inspired but cleaner and lighter.
- Prominent Mashhad Max card / continue watching section.
- Large clock, clean app dock, smooth remote navigation.
- Lightweight for budget TV Boxes (Baumen, etc.).

## Key Rules for Any AI Agent
1. **Keep it separate** from the main Mashhad Max streaming app. This is only the launcher.
2. **Do not invent logos or emblems**. Use wordmark text only unless the user provides assets.
3. **Performance first**: Must run smoothly on low-RAM (1-2GB) Android TV devices.
4. **Arabic support**: Proper fonts, RTL, Hijri date option, simple Levantine/Arabic UI text when needed.
5. **User is the sole decision maker**. Explain choices briefly in Arabic when proposing changes.
6. **User stated**: "I don't know design nor programming" — choose the safest, cleanest options and explain briefly.
7. Follow the existing Mashhad Max visual language (dark + gold, cinematic).
8. Prefer modifying existing solid open-source code over rewriting from scratch.

## Current Status (v0.1 - Initial Setup)
- Repository created.
- This AGENTS.md established.
- Next: Fork/adapt Sukoon TV structure, rebrand to Mashhad Home, add Mashhad Max featured section, prepare first test APK.

## Tech Stack (planned)
- Kotlin
- Android Views (Leanback-friendly, low overhead)
- minSdk suitable for Android TV 8+
- No heavy frameworks unless justified

## How to Continue
When working on this project:
- Read this file first.
- Preserve the calm, premium, Mashhad-branded experience.
- Keep changes focused and explainable in simple Arabic.
- Test on low-end Android TV when possible.

---
*This file is the source of truth for any AI agent continuing work on Mashhad Home.*

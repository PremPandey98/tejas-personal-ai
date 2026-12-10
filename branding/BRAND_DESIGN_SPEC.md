# TEJAS (तेजस) — Finalized Brand Identity & Design System Specification

> **Brand:** TEJAS (तेजस)  
> **Category:** Personal Intelligence System  
> **Official Slogan:** *"The Power to Know, The Power to Act."*  
> **Platform & Stack:** Android · Jetpack Compose · Material 3  

---

## 1. Official Brand Mark ("Futuristic Cyan Split-T Monogram")

- **Identity:** Symmetrical futuristic split-T geometric monogram with angular `45°` wing chevrons, a central vertical split gap, and stepped vertical speed cut-outs tapering to a pointed base.
- **Colors:** Electric Cyan (`#00D9FF` / highlight `#80F7FF`) transitioning smoothly to Electric Blue (`#168BFF`) over Deep Navy (`#080D1B`) with a subtle cyan outer glow.
- **Master Assets:** Located in `design/branding/tejas-logo/` and synced to `branding/logos/`, `branding/android-icons/`, and `branding/splash/`.

---

## 2. Color System (Material 3)

### Dark Theme (Default)
| Role | HEX | Usage |
|---|---|---|
| `background` | `#0B0E14` | Root canvas |
| `surface` | `#111622` | App bars, bottom navigation |
| `surfaceContainer` | `#171E2E` | Cards, grouped containers |
| `surfaceContainerHigh` | `#1E273B` | Dialogs, sheets, user chat bubbles |
| `outline` / `outlineVariant` | `#2A344A` / `#3B4866` | `1 dp` borders, focused strokes |
| `primary` / `onPrimary` | `#E5A93C` / `#1A1200` | Amber/Gold primary CTAs & brand mark |
| `primaryContainer` / `onPrimaryContainer` | `#3A2B0D` / `#F7DFAC` | Tonal buttons, active chips |
| `secondary` / `onSecondary` | `#6EA8FE` / `#091D3E` | Cobalt Blue analytical accents |
| `secondaryContainer` / `onSecondaryContainer` | `#183056` / `#CFE2FF` | Secondary pills & badges |
| `tertiary` | `#4FD1C5` | Executable action cues |
| `onBackground` / `onSurface` | `#F1F5F9` | Primary text |
| `onSurfaceVariant` | `#94A3B8` | Secondary metadata & subtitles |
| `textDisabled` | `#64748B` | Disabled controls |
| `success` / `successContainer` | `#34D399` / `#0F2E24` | Emerald success states |
| `warning` / `warningContainer` | `#FBBF24` / `#332609` | Warnings |
| `error` / `errorContainer` | `#F87171` / `#381619` | Errors |

### Light Theme
| Role | HEX | Usage |
|---|---|---|
| `background` | `#F7F8FA` | Root canvas |
| `surface` | `#FFFFFF` | App bars, cards, sheets |
| `surfaceContainer` | `#EFF2F7` | Grouped containers, input fills |
| `surfaceContainerHigh` | `#E4E9F2` | Dialogs, user chat bubbles |
| `outline` / `outlineVariant` | `#D5DCE8` / `#94A3B8` | Borders & dividers |
| `primary` / `onPrimary` | `#B87B14` / `#FFFFFF` | Burnished Amber primary |
| `primaryContainer` / `onPrimaryContainer` | `#FCEFD6` / `#3B2500` | Tonal buttons, selected chips |
| `secondary` / `onSecondary` | `#2563EB` / `#FFFFFF` | Deep Cobalt secondary |
| `secondaryContainer` / `onSecondaryContainer` | `#DBEAFE` / `#102A63` | Secondary pills |
| `tertiary` | `#0D9488` | Action teal |
| `onBackground` / `onSurface` | `#0F172A` | Primary text |
| `onSurfaceVariant` | `#475569` | Secondary text |
| `success` / `warning` / `error` | `#059669` / `#D97706` / `#DC2626` | Semantic states |

---

## 3. Typography

- **Display & Headlines:** `Plus Jakarta Sans`
- **Body, Titles & UI Labels:** `Inter`
- **Technical Metadata & Timestamps:** `JetBrains Mono`

| Role | Font | Size | Line Height | Weight | Tracking |
|---|---|---|---|---|---|
| `displayLarge` | Plus Jakarta Sans | `36 sp` | `44 sp` | `600` | `-0.5 sp` |
| `displayMedium` | Plus Jakarta Sans | `30 sp` | `38 sp` | `600` | `-0.25 sp` |
| `headlineLarge` | Plus Jakarta Sans | `24 sp` | `32 sp` | `600` | `-0.2 sp` |
| `headlineMedium` | Plus Jakarta Sans | `20 sp` | `28 sp` | `500` | `0 sp` |
| `titleLarge` | Inter | `18 sp` | `26 sp` | `600` | `0 sp` |
| `titleMedium` | Inter | `16 sp` | `24 sp` | `500` | `0.1 sp` |
| `bodyLarge` | Inter | `16 sp` | `24 sp` | `400` | `0.15 sp` |
| `bodyMedium` | Inter | `14 sp` | `20 sp` | `400` | `0.2 sp` |
| `labelLarge` | Inter | `14 sp` | `20 sp` | `600` | `0.1 sp` |
| `labelMedium` | Inter | `12 sp` | `16 sp` | `500` | `0.4 sp` |
| `labelSmall` | Inter | `11 sp` | `14 sp` | `500` | `0.5 sp` |

---

## 4. Material 3 Design Language & Core Screens

- **Radii:** `4 dp` (badges), `8 dp` (chips), `12 dp` (buttons/inputs), `16 dp` (cards), `24 dp` (sheets/composer), `Full` (avatars/pills).
- **Spacing:** `4 dp` base grid (`4, 8, 12, 16, 24, 32 dp`).
- **Elevation:** Dark mode uses tonal surface stepping + `1 dp` `#2A344A` border; light mode uses `0–1 dp` elevation + `#D5DCE8` border.
- **Core Screens:**
  1. **Home Dashboard:** Greeting + monogram top bar, "Today's Focus" hero card, 2-column quick-action tiles, bottom quick-ask trigger.
  2. **AI Assistant:** Editorial response stream on `background`, right-aligned `surfaceContainerHigh` user bubbles, `assistant_avatar_*` state indicator, `24 dp` pill composer.
  3. **Explore:** Search bar + horizontal category chips + 2-column capability cards using `feature-icons/*`.
  4. **Timeline:** Date-grouped chronological feed with left `2 dp` rail and `8 dp` status nodes (`#E5A93C` action, `#6EA8FE` insight, `#34D399` completed).
  5. **Settings:** Grouped `16 dp` preference cards with `1 dp` dividers and an "About TEJAS" footer displaying the monogram and *"The Power to Know, The Power to Act."*

---

## 5. Asset Inventory (`E:\My_Projects\Tejas_AI\Project\branding\`)

### Logos (`logos/`)
- `tejas_symbol_primary.svg` / `.png` (`512×512` transparent)
- `tejas_symbol_light.svg` / `.png` (`512×512` transparent)
- `tejas_symbol_monochrome.svg` / `.png` (`512×512` transparent)
- `tejas_logo_lockup_dark.svg`
- `tejas_logo_lockup_light.svg`

### Android Launcher & Notification (`android-icons/`)
- `ic_launcher_foreground.svg` / `.png` (`432×432` transparent, `108×108 dp` @ `xxxhdpi`)
- `ic_launcher_background.svg` / `.png` (`432×432` solid `#0B0E14`)
- `ic_launcher_monochrome.svg` (`108×108` Material You themed layer)
- `ic_launcher_preview.png` (`512×512` dark icon preview)
- `ic_notification.svg` / `.png` (`96×96` pure white on transparent, `24×24 dp` @ `xxxhdpi`)

### Splash Screen (`splash/`)
- `splash_logo.svg` / `.png` (`288×288` transparent, `72×72 dp` @ `xxxhdpi`)
- `splash_background_dark.svg` (`1080×2400` `#0B0E14`)
- `splash_background_light.svg` (`1080×2400` `#F7F8FA`)

### Assistant Avatar & Voice States (`assistant/`)
- `assistant_avatar_idle.svg` / `.png` (`128×128`)
- `assistant_voice_listening.svg` / `.png` (`128×128`)
- `assistant_voice_thinking.svg` / `.png` (`128×128`)
- `assistant_voice_acting.svg` / `.png` (`128×128`)

### Feature Icons (`feature-icons/`)
- `ic_feature_notes.svg`
- `ic_feature_tasks.svg`
- `ic_feature_calendar.svg`
- `ic_feature_finance.svg`
- `ic_feature_device_intelligence.svg`
- `ic_feature_documents.svg`
- `ic_feature_automation.svg`

### Illustrations (`illustrations/`)
- `illus_empty_timeline.svg`
- `illus_onboarding_know_act.svg`


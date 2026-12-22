# SaroMoto Launcher (v1.0.0)
Developer: **Prashant Latta** | Brand: **SAROTECH**

Lightweight native Kotlin + Android Views launcher built specifically for **Motorola Moto G31 (6GB/128GB, Android 12, Helio G85, 60Hz AMOLED)**.

## Key Highlights
- Minimal flat monochrome graphics with pure AMOLED `#000000` & Material 3 Light themes
- Bilkul normal native Android Settings list (with search + 4-icon live preview inside Icons & Labels)
- Global Icon Studio (3rd-party `appfilter.xml` packs, built-in minimal/mono/aura/glass/neomorph styles, shapes, corner radius, zoom, alpha, glow, unthemed backplate, dynamic calendar/clock)
- Per-App Editor synced across Home, Dock, Drawer & Folders (custom icon/label/shape/scale/alpha/glow/swipe-up shortcut/hide/lock)
- Multi-page Home Screen + Smart Dock + Moto Circular Ring Clock + At a Glance strip + Leftmost Offline Personal Shelf
- Bezel-less App Drawer (Vertical, Horizontal Paged, Compact List), Category Tabs, Offline Auto-Categorization, Local App Suggestions, Work Profile tab, A–Z Haptic Scroller
- Universal Search Engine (Fuzzy matching, inline math calculator, unit converter, web bangs `!g !y !d !m !p`, secret Hidden Vault keyword)
- Fingerprint-safe Double-Tap Lock via Accessibility Service, Unread Notification Badges (dot/count), Biometric Hidden Vault, Focus/Pause Apps, Gradient Wallpaper Generator, Battery Saver Auto-Profile (<20%), Crash Safe Mode, JSON Backup/Restore, Preset Share Code, English/Hindi UI

## How to Build APK via GitHub Actions (No Local Studio Needed)
1. Extract this ZIP and push all files to a new GitHub repository.
2. Go to the **Actions** tab → **Build SaroMoto Launcher APK** → **Run workflow** (or push to `main`).
3. Download **`SaroMoto-Launcher-Release-APK`** (shrunk ~2–4 MB, signed with debug key so it installs directly on Moto G31 Android 12!).

## Note for Moto G31 (Android 12 Non-Root)
- On non-root Android 12, Motorola's system `com.motorola.launcher3` controls `Quickstep` Recents. Inside SaroMoto Launcher every animation runs smoothly; if using 3-button navigation, switching apps is completely instant.
- Enable **Accessibility Service** under *Settings → Gestures & Actions* for fingerprint-safe Double-Tap Lock & Swipe-Down shade.
- Enable **Notification Access** under *Settings → Smart Features* for live Dot/Numeric unread badges.

# SocialBlock

An offline-first, privacy-respecting Android Focus Shield & distraction-free social media hub engineered with Jetpack Compose and an iOS-inspired Monochrome + `#8839EF` Liquid Glass design system.

## Key Features
- **Distraction-Free Social Apps**: Browse Instagram (multi-account slots, `Always On` + `Pro Settings`, Explore Search Mode, strict "You're all caught up" scroll wall, and DM Scroll-Lock), Facebook (full parity with Explore/Watch Search Mode, Favorites, Story Ad skipping, Hide Comments/Captions, Caught-Up wall, and Messenger Scroll-Lock), YouTube (dual-WebView background audio & PiP, no Shorts), TikTok, Snapchat (no Spotlight), X / Twitter, LinkedIn, and Reddit.
- **Native App, Anti-Bypass & Short-Form Shields**:
  - Whole-app Focus Sessions, strict Hard-Mode **Block Box**, Sleep Lock, Wind-Down & Morning Calm Lock (`AppBlockerService`) with Split-Screen, Pop-up/Freeform, Picture-in-Picture, and Recents anti-bypass enforcement.
  - Real-time native Reels / Shorts / Spotlight / For You auto-exit (`NativeReelsBlockerService`).
  - Notification redirector (`NotificationBlockerService`).
  - On-device local DNS Web Blocker VPN with 47,600+ adult/pornography domains, Gambling/Gaming/Sports Betting presets, custom domain blocking, and DoH bypass defense (`WebBlockerVpnService`).
- **Digital Wellbeing Home Screen Widgets**: Compact `4×1` **Focus Timer** (one-tap 25m / 45m / 90m sprints + live `Chronometer`), `4×2` **Screen Time** (goal progress + top 3 apps), and `4×2` **Digital Wellbeing** dashboard — natively supported on Android 12–16.
- **On-Device Screen-Time Analytics**: Combines Android `UsageStatsManager` (`UsageEvents` session reconstruction) with sanitized WebView usage for daily goals, interactive 14-day trends, per-app breakdowns, and 24-hour activity heatmaps.
- **Family & Parental Controls**: Local SHA-256 Parental PIN, Kid Mode profiles, and Hard Mode unlock friction challenges (Math Equations, 60-Second Hold, Intentionality Pledge, Parental PIN).
- **Adaptive Tablet & Foldable Support**: Responsive Liquid Glass Navigation Rail / Sidebar and 2-column dashboards for 10-inch tablets and unfolded foldables (`1:1`, `4:3`, `16:9`) with seamless fold/unfold continuity.
- **Full Multi-Language Support (8 Locales + RTL)**: Instant in-app language switching in **Profile → Settings → Language** (plus **System** default) across **English**, **Español**, **Français**, **Deutsch**, **العربية** (full RTL layout mirroring), **Português**, **Italiano**, and **日本語** — covering every screen, onboarding flow, rule sheet, dialog, award, notification, and home-screen widget, powered 100% offline.
- **Play Store Auto-Update Checker**: Built-in Google Play In-App Updates support with launch auto-check and on-demand verification.
- **100% On-Device Privacy**: Zero telemetry, zero ad/analytics SDKs, zero cloud dependencies. See [PRIVACY_POLICY.md](PRIVACY_POLICY.md).

## Supported Android Versions
- **Minimum**: **Android 12 (API 31)** and **Android 12L (API 32)**
- **Target / Compiled**: **Android 16 (API 36)**
- Fully compatible across **Android 12, 12L, 13, 14, 15, and 16**.

## Supported Languages (8 Locales)
Switch anytime under **Profile → Settings → Language** (defaults to **System**). Changes apply immediately offline across all screens, overlays, dialogs, notification channels, and home-screen widgets:
- **English** (`en`)
- **Español** (`es`)
- **Français** (`fr`)
- **Deutsch** (`de`)
- **العربية** (`ar`) — includes full RTL layout mirroring
- **Português** (`pt`)
- **Italiano** (`it`)
- **日本語** (`ja`)

---

## Android 12 (API 31–32) Setup & Compatibility Guide

SocialBlock works natively on Android 12 (`minSdk = 31`) with version-aware in-app setup guides, `RenderEffect` GPU frosted glass (gracefully skipping Android 13+ AGSL `RuntimeShader` lens refraction on API 31–32), Android 12 foreground-service safeguards, and full Android 12 AppWidget previews.

### Step-by-Step Setup on Android 12
1. **Install the APK**:
   - Install `app-debug.apk` or the signed release APK on any Android 12+ device. (If sideloading from a browser or file manager, allow **Install unknown apps** for that app when prompted.)
2. **Enable Both Accessibility Shields** *(Required)*:
   - Open **Settings → Accessibility → Downloaded apps** (Pixel / Stock Android 12 / Motorola) or **Installed apps** (Samsung One UI 4 / Xiaomi MIUI 13).
   - Enable **SocialBlock** (`App & Sleep Blocker`) → tap **Allow**.
   - Enable **SocialBlock Short-Form Shield** → tap **Allow**.
   - *Note for Android 12*: Unlike Android 13+, Android 12 does **not** enforce "Restricted settings" on sideloaded APKs, so you do **not** need to tap `⋮ → Allow restricted settings` in App Info.
3. **Display Over Other Apps** *(Required)*:
   - Open **Settings → Apps → Special app access → Display over other apps → SocialBlock → Allow display over other apps**.
4. **Usage Access** *(Recommended for Screen Time & Daily Budgets)*:
   - Open **Settings → Privacy** (or **Settings → Apps → Special app access**) **→ Usage access → SocialBlock → Permit usage access**.
5. **Alarms & Reminders (Exact Alarms on Android 12+)** *(Recommended for Sleep Lock)*:
   - Open **Settings → Apps → Special app access → Alarms & reminders → SocialBlock → Allow setting alarms and reminders** so bedtime, wind-down, and wake-up transitions fire on the exact minute.
6. **Unrestricted Battery & Disable App Hibernation** *(Recommended)*:
   - Open **SocialBlock App Info → Battery → Unrestricted** (or **No restrictions** on MIUI 13).
   - In **App Info**, turn **OFF** *"Pause app activity if unused"* (Android 12's unused-app hibernation feature) so Android never revokes permissions or pauses shields in the background.
7. **Notifications**:
   - On Android 12 (API 31–32), app notifications are granted automatically without Android 13's runtime `POST_NOTIFICATIONS` prompt.
8. **Local DNS Web Blocker**:
   - In the **Blocking** tab, enable **Local DNS Web Blocker** and tap **OK** on Android 12's VPN connection consent dialog.
9. **Home Screen Widgets**:
   - Long-press your Android 12 home screen → **Widgets → SocialBlock** to place **Focus Timer (`4×1`)**, **Screen Time (`4×2`)**, or **Digital Wellbeing (`4×2`)**.

### Android 12 Manufacturer-Specific Tips
- **Samsung (One UI 4 / Android 12)**: Go to **Settings → Battery and device care → Battery → Background usage limits → Never sleeping apps** and add **SocialBlock**. Accessibility services live under **Settings → Accessibility → Installed apps**.
- **Xiaomi / Redmi / POCO (MIUI 13 / Android 12)**: In **App Info**, enable **Autostart**, set **Battery saver** to **No restrictions**, and lock SocialBlock in Recents so MIUI does not stop the Accessibility services.
- **OnePlus (OxygenOS 12) / Realme UI 3 / OPPO (ColorOS 12)**: Go to **App Management → SocialBlock → Battery usage** and enable **Allow background activity** and **Allow auto-launch**.
- **Google Pixel / Stock Android 12**: Accessibility services live under **Settings → Accessibility → Downloaded apps**.

### Android 13–16 (API 33–36) Differences
- **Restricted Settings (sideloaded APKs)**: If Android 13+ blocks Accessibility with a *"Restricted setting"* dialog, open **SocialBlock App Info → tap `⋮` (top-right) → Allow restricted settings**, authenticate, then return to Accessibility to toggle the shield ON.
- **Notification Prompt**: Approve the Android 13+ notification permission dialog when prompted so Focus, Sleep, and Local DNS VPN status notifications can display.

---

## Open Source & Contributing
SocialBlock is completely open-source under the **[MIT License](LICENSE)**. Anyone is welcome to fork the repository, inspect the code, open issues, or submit pull requests on GitHub: https://github.com/nabil24024004/Social-Block

## Build Requirements
- Android Studio / JDK 17+
- Android SDK `compileSdk = 36`, `minSdk = 31` (Android 12+)
- Build & test:
  ```bash
  ./gradlew testDebugUnitTest lintDebug assembleDebug
  ```

## Built & Designed By
**NeosparkX** - Abrar Nabil
- Website: https://neosparkx.com
- Contact: abrar@neosparkx.com
- Repository: https://github.com/nabil24024004/Social-Block

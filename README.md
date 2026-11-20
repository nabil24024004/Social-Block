# SocialBlock

An offline-first, privacy-respecting Android Focus Shield & social distraction blocker engineered with Jetpack Compose and an iOS-inspired Monochrome + `#8839EF` Liquid Glass design system.

## Key Features
- **Sanitized Web Apps**: Browse Instagram (multi-account slots), YouTube (dual-WebView background audio & PiP), Facebook, TikTok, Snapchat, X / Twitter, LinkedIn, and Reddit with Reels, Shorts, Spotlight, ads, and algorithmic feeds stripped cleanly.
- **Native App & Short-Form Shields**:
  - Whole-app Focus Sessions, strict Hard-Mode **Block Box**, Sleep Lock, Wind-Down & Morning Calm Lock (`AppBlockerService`).
  - Real-time native Reels / Shorts / Spotlight / For You auto-exit (`NativeReelsBlockerService`).
  - Notification redirector (`NotificationBlockerService`).
  - On-device local DNS Web Blocker VPN with category presets and custom domain blocking (`WebBlockerVpnService`).
- **On-Device Screen-Time Analytics**: Combines Android `UsageStatsManager` (`UsageEvents` session reconstruction) with sanitized WebView usage for daily goals, interactive 14-day trends, per-app breakdowns, and 24-hour activity heatmaps.
- **Family & Parental Controls**: Local SHA-256 Parental PIN, Kid Mode profiles, and Hard Mode unlock friction challenges (Math Equations, 60-Second Hold, Intentionality Pledge, Parental PIN).
- **Adaptive Tablet & Foldable Support**: Responsive Liquid Glass Navigation Rail / Sidebar and 2-column dashboards for 10-inch tablets and unfolded foldables (`1:1`, `4:3`, `16:9`) with seamless fold/unfold continuity.
- **Play Store Auto-Update Checker**: Built-in Google Play In-App Updates support with launch auto-check and on-demand verification.
- **100% On-Device Privacy**: Zero telemetry, zero ad/analytics SDKs, zero cloud dependencies. See [PRIVACY_POLICY.md](PRIVACY_POLICY.md).

## Open Source & Contributing
SocialBlock is completely open-source under the **[MIT License](LICENSE)**. Anyone is welcome to fork the repository, inspect the code, open issues, or submit pull requests on GitHub: https://github.com/nabil24024004/Social-Block

## Build Requirements
- Android Studio / JDK 17+
- Android SDK `compileSdk = 36`, `minSdk = 32`
- Build & test:
  ```bash
  ./gradlew testDebugUnitTest lintDebug assembleDebug
  ```

## Built & Designed By
**NeosparkX** - Abrar Nabil
- Website: https://neosparkx.com
- Contact: abrar@neosparkx.com
- Repository: https://github.com/nabil24024004/Social-Block

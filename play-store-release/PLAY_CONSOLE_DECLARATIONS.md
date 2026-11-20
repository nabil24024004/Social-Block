# SocialBlock — Google Play Console Policy Declarations & Review Guide

Because SocialBlock uses powerful system-level digital wellbeing APIs (`AccessibilityService`, `VpnService`, `QUERY_ALL_PACKAGES`, Foreground Services), completing the Play Console **App content** forms accurately is the single most important step to pass review on the first try.

Copy-paste the exact answers below into **Play Console → Policy and programs → App content**.

---

## 1. Data Safety Form

- **Does your app collect or share any of the required user data types?** → **No**
  - *(SocialBlock has no backend server, no analytics SDK, no advertising SDK, no login, and stores all settings/usage stats/PIN hashes locally in Room + DataStore with `android:allowBackup="false"`. Note: Google Play's official `com.google.android.play:app-update` library handles Play Store update checks directly through the Play Store app, not your servers.)*
- **Is all of the user data collected by your app encrypted in transit?** → *(Not applicable when "No" is selected)*
- **Privacy Policy URL:** `https://github.com/nabil24024004/Social-Block/blob/main/PRIVACY_POLICY.md` (or `https://neosparkx.com/socialblock/privacy` once uploaded).

---

## 2. AccessibilityService API Declaration (CRITICAL)

Google Play strictly reviews apps declaring `BIND_ACCESSIBILITY_SERVICE`.

### A. In-App Prominent Disclosure (Already Built-In)
Before Android Accessibility Settings can be opened, SocialBlock displays `PermissionGuideSheet` with an explicit **Prominent Disclosure** banner explaining:
- That SocialBlock uses Android's **AccessibilityService API**
- Exactly what data is accessed on-device
- Why it is used
- That zero personal data, passwords, keystrokes, or screen content is collected, stored, or shared
- Requires an explicit user tap (`Open Accessibility Settings`) to proceed.

### B. Copy-Paste Core Functionality Justification
```text
SocialBlock is a digital wellbeing, focus, and parental-control application whose core user-facing purpose is preventing compulsive social media use and enforcing scheduled focus and sleep boundaries.

SocialBlock declares two opt-in Accessibility services that run strictly on-device:
1. AppBlockerService: Reads only TYPE_WINDOW_STATE_CHANGED foreground package names to determine when a user opens an app they explicitly chose to lock during an active Focus timer, Block Box session, Sleep Lock window, daily time budget, or Parental Control schedule, and displays a calm lock screen.
2. NativeReelsBlockerService: Scoped strictly via android:packageNames to 8 social apps (Instagram, YouTube, TikTok, Snapchat, X, Facebook, LinkedIn, Reddit). It inspects non-sensitive UI tab labels/view IDs strictly in memory to detect when the user enters short-form video feeds (Reels, Shorts, Spotlight, For You) and performs GLOBAL_ACTION_BACK so users can keep using DMs, search, and posts without getting pulled into infinite short-form video loops.

SocialBlock does not collect, log, store, or transmit any screen content, text input, passwords, messages, or personal data. Both services are completely disabled by default until the user reads our in-app Prominent Disclosure and manually enables them in Android Settings.
```

### C. Required Demo Video for Play Console (Unlisted YouTube Link)
Play Console asks for a short **unlisted YouTube video URL** (~30–60 seconds) recorded on your Galaxy S24 showing:
1. **0:00–0:10:** Launch SocialBlock → open the **Required Shields / Shield Permissions** card → tap **App & Sleep Blocker** and pause 3 seconds on the **Prominent Disclosure** bottom sheet so the reviewer can read it clearly.
2. **0:10–0:22:** Tap **Open Accessibility Settings** → enable **SocialBlock** and **SocialBlock Short-Form Shield** → return to SocialBlock showing them **Active**.
3. **0:22–0:35:** Tap **Blocking → Start 25m Sprint** (or **Lock Block Box**) → open Instagram → show the **SocialBlock Lock Screen** appearing immediately.
4. **0:35–0:50:** Unlock Focus → open Instagram/YouTube → tap the **Reels / Shorts** tab → show SocialBlock automatically backing out cleanly with the shield pill banner while Home/DMs remain usable.

---

## 3. VpnService Declaration (CRITICAL)

> **Policy Warning:** Google Play allows `VpnService` for **parental controls / digital wellbeing content filtering / distraction domain blocking**, and forbids advertising a `VpnService` as a system-wide ad blocker for third-party apps. Keep the declaration strictly focused on **distraction & parental web domain blocking**.

### Copy-Paste Justification
```text
SocialBlock uses Android's VpnService strictly as an optional, user-initiated on-device local DNS filter (WebBlockerVpnService) to enforce distraction and parental web domain blocking across browsers during Focus sessions, Sleep schedules, or Kid Mode.

Technical details:
- SocialBlock creates a local loopback TUN interface (10.215.173.1 / DNS 10.215.173.2) routing ONLY DNS lookup packets — zero application traffic is routed through any remote VPN server.
- Queried hostnames are matched strictly on-device against user-selected distraction/safety categories (Social Media, Adult Content, Gambling, Gaming, News/Clickbait) and user-added custom domains.
- Blocked domains receive an immediate local 0.0.0.0 / NXDOMAIN response; allowed DNS queries are forwarded via VpnService.protect() directly to public DNS (8.8.8.8:53).
- SocialBlock never logs, collects, monetizes, or transmits DNS queries or browsing history, and never modifies ads or traffic of other apps.
```

---

## 4. QUERY_ALL_PACKAGES Declaration

### Copy-Paste Justification
```text
SocialBlock is a digital wellbeing, focus timer, and parental-control app blocker. Its core functionality requires users to choose any distracting installed application on their device to block during Focus sessions, Block Box locks, Sleep schedules, or daily screen-time limits, and to display accurate app names and icons in the local 14-day screen-time breakdown.

The installed package list is queried strictly on-device via PackageManager to populate the app-blocking picker and screen-time UI. It is never exported, transmitted, shared, or used for profiling or advertising.
```

---

## 5. Foreground Services Declaration

SocialBlock declares two foreground service types:

1. **`specialUse` (`WebBlockerVpnService`)**
   - **Declared `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`:** `Local DNS filtering VPN for distraction and parental web blocking`
   - **Justification:** Keeps the user-enabled local DNS domain-blocking VPN interface alive with a persistent notification (including a one-tap Stop action) so distraction and parental web blocks are not killed by the OS in the background.
   - **Why standard types don't apply:** Android does not provide a dedicated `vpn` foreground service type; Google's official Android 14+ documentation specifies `specialUse` for `VpnService` foreground services.

2. **`mediaPlayback` (`YouTubePlaybackService`)**
   - **Justification:** Supports user-initiated background audio playback and lock-screen media controls (`MediaSession`) when playing videos inside SocialBlock's built-in YouTube clean player.

---

## 6. Additional Sensitive Permissions Reference (If Prompted by Reviewers)

| Permission | Declared Purpose |
|---|---|
| `PACKAGE_USAGE_STATS` | Optional; powers local 14-day screen-time charts, 24-hour heatmap, and daily social app budget tracking. |
| `SYSTEM_ALERT_WINDOW` | Displays the calm lock screen overlay when a blocked app opens and the brief shield toast pill when Reels/Shorts are blocked. |
| `BIND_DEVICE_ADMIN` | Optional Uninstall Protection (`UninstallProtectionReceiver`) using zero wipe/lock policies — prevents impulsive removal during Hard Mode / Parental Lock. |
| `BIND_NOTIFICATION_LISTENER_SERVICE` | Optional Notification Redirect Shield — redirects selected social app alerts into SocialBlock's clean WebViews locally. |
| `SCHEDULE_EXACT_ALARM` | Schedules user-configured Sleep Shield bedtime, wind-down, and wake-up transitions cleanly (with graceful inexact fallback if denied). |
| `CAMERA` / `RECORD_AUDIO` | Optional runtime permissions (`required="false"`) used strictly when a user opens camera/voice inside a sanitized WebView (e.g., Snapchat Web / IG Stories). |

*(Note: Restricted permissions `USE_EXACT_ALARM`, `USE_FULL_SCREEN_INTENT`, and `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` have been intentionally removed from `AndroidManifest.xml` to ensure clean Google Play Policy compliance.)*

---

## 7. Remaining App Content Forms (Quick Checklist)

| Play Console Section | Recommended Selection |
|---|---|
| **Ads** | **No**, my app does not contain ads. |
| **App access** | **All functionality in my app is available without any access restrictions.** *(Note for reviewer: No login is required. To test full app blocking and Reels/Shorts shielding, enable the two SocialBlock Accessibility services when prompted via the guided setup sheet.)* |
| **Content rating (IARC)** | Complete questionnaire honestly: No violence, no sexual content, no profanity, no drugs, no gambling, no user-to-user chat/UGC owned by your app → Expected rating: **Everyone (ESRB) / PEGI 3**. *(Note: Because the app includes built-in WebViews for web platforms, answer "Does the app allow users to interact or browse the web?" carefully if prompted — selecting browser/web access appropriately keeps the rating accurate.)* |
| **Target audience and content** | **13–15, 16–17, and 18 and over** *(Recommended: Do NOT select under-13 as a primary target audience unless you plan to undergo the full Google Play Families Policy audit; SocialBlock is a general digital wellbeing & parental tool aimed at teens & adults).* |
| **News app** | **No** |
| **COVID-19 contact tracing / status** | **No** |
| **Health apps** | **My app does not have any health features** *(Digital wellbeing / screen-time productivity apps do not collect medical/health data).* |
| **Government apps** | **No** |
| **Financial features** | **My app doesn't provide any financial features** |
| **Advertising ID** | **No** (SocialBlock does not use Android Advertising ID). |

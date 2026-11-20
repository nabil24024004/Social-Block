# Privacy Policy — SocialBlock

**Effective Date:** November 20, 2026  
**Developer:** NeosparkX (Sheikh Azwad Abrar Nabil)  
**Application ID:** `com.neosparkx.socialblock`  
**Website:** https://neosparkx.com  
**Contact Email:** abrar@neosparkx.com  
**Source Code:** https://github.com/nabil24024004/Social-Block

---

## 1. Summary: 100% On-Device Privacy

SocialBlock is designed from the ground up as an **offline-first, privacy-respecting digital wellbeing and focus application**.

- **No accounts or sign-in required.**
- **Zero personal data collected, transmitted, sold, or shared.**
- **Zero analytics, advertising SDKs, telemetry, or crash-tracking servers.**
- All rules, schedules, screen-time history, blocked-event counters, and Parental PIN hashes stay **exclusively on your device**.

---

## 2. Permissions & Sensitive API Disclosures

SocialBlock requests sensitive Android permissions solely to deliver its core user-initiated blocking, focus, sleep, and screen-time features. Every permission is processed locally on your device.

### A. Android AccessibilityService API
SocialBlock includes two opt-in Accessibility services, each protected by an in-app prominent disclosure before you enable them in Android Settings:

1. **SocialBlock (`AppBlockerService`)**:
   - **What it accesses:** The package name of the currently active foreground app.
   - **Why it is used:** To enforce user-configured Focus timers, Block Box sessions, Sleep Lock schedules, daily app time budgets, and Parental Mode app locks by displaying the SocialBlock lock screen when a blocked app is opened.
   - **Data handling:** Processed instantaneously in memory on your device. No keystrokes, passwords, text inputs, messages, or screen contents are ever read, stored, or transmitted.

2. **SocialBlock Short-Form Shield (`NativeReelsBlockerService`)**:
   - **What it accesses:** View identifiers, content descriptions, and layout bounds strictly inside the specific social media apps listed in the service configuration (Instagram, YouTube, TikTok, Snapchat, X, Facebook, LinkedIn, Reddit).
   - **Why it is used:** To detect when a user enters addictive short-form video surfaces (such as Reels, Shorts, Spotlight, or For You feeds) and navigate back cleanly while keeping DMs, posts, and stories accessible.
   - **Data handling:** Runs strictly on-device in real time. No screenshots, videos, messages, or personal content are ever captured, logged, or sent off your device.

### B. Android VpnService (`WebBlockerVpnService` — Local DNS Shield)
- **What it does:** Creates an **on-device loopback VPN interface** that intercepts only DNS lookup packets on your phone.
- **Why it is used:** To block distracting, adult, gambling, gaming, news, or user-specified custom domains system-wide during Focus, Sleep, or Parental protection.
- **Data handling:** SocialBlock does **not** route your internet traffic through any remote VPN server. Blocked domains are rejected locally (`0.0.0.0` / `NXDOMAIN`); allowed DNS queries are forwarded directly from your device to standard public DNS (`8.8.8.8`). SocialBlock never logs or transmits your browsing history.

### C. Query All Packages (`QUERY_ALL_PACKAGES`)
- **Why it is used:** Allows you to browse and choose which installed apps on your device to block during Focus sessions, Block Box locks, Sleep schedules, or daily limits, and lets SocialBlock resolve app names and icons for your local screen-time breakdown.
- **Data handling:** Your installed app list never leaves your device.

### D. Usage Access (`PACKAGE_USAGE_STATS`) — Optional
- **Why it is used:** Reads Android's local system usage statistics to display your 14-day screen-time trend, daily app breakdown, 24-hour activity heatmap, and enforce daily social app budgets.
- **Data handling:** Aggregated locally and stored only in your device's local Room database.

### E. Display Over Other Apps (`SYSTEM_ALERT_WINDOW`)
- **Why it is used:** Displays the SocialBlock lock overlay when a blocked app is launched and shows a brief non-intrusive shield banner when a short-form feed is blocked.

### F. Notification Access (`NotificationListenerService`) — Optional
- **Why it is used:** Intercepts notifications only from social media apps you choose so SocialBlock can redirect them safely into sanitized WebViews instead of pulling you into native feeds.
- **Data handling:** Notification metadata is processed transiently on-device and never stored or transmitted.

### G. Device Administrator (`BIND_DEVICE_ADMIN`) — Optional
- **Why it is used:** Powers optional Uninstall Protection so SocialBlock cannot be impulsively uninstalled during active Hard Mode Focus sessions, Sleep Locks, or Parental Controls.
- **Policies requested:** Zero destructive policies (no wipe, no password reset, no screen lock control). You can deactivate it at any time in Android Settings → Security → Device Admin Apps.

### H. Camera & Microphone (`CAMERA`, `RECORD_AUDIO`) — Optional
- **Why it is used:** Only requested at runtime if you actively choose to use camera or audio features inside an in-app sanitized social WebView (such as Snapchat web or Instagram Stories). SocialBlock never accesses your camera or microphone in the background.

---

## 3. Third-Party Websites & Google Play Services

- **Sanitized WebViews:** When you sign in to third-party platforms (such as Instagram, YouTube, TikTok, Snapchat, X, Facebook, LinkedIn, or Reddit) inside SocialBlock's built-in WebViews, your connection goes directly from your device to those platforms. Those websites are governed by their own privacy policies. SocialBlock does not inspect, intercept, or store your login credentials.
- **Google Play In-App Updates:** SocialBlock uses the official Google Play In-App Updates library (`com.google.android.play:app-update`) to check Google Play for newer versions of the app (which you can disable anytime in **Profile → About & Developer → Auto-Check Updates**). Update checks are handled directly by Google Play under Google's Privacy Policy.

---

## 4. Local Data Storage & Deletion

All settings, schedules, awards, screen-time totals, and SHA-256 Parental PIN hashes are stored exclusively in Android's private app storage (`DataStore` and `Room` SQLite database) with `android:allowBackup="false"`.

You can permanently delete all data stored by SocialBlock at any time by:
1. Opening Android **Settings → Apps → SocialBlock → Storage → Clear data**, or
2. Uninstalling SocialBlock (after disabling optional Uninstall Protection if enabled).

---

## 5. Children's Privacy & Parental Controls

SocialBlock includes optional **Parent Mode** and **Kid Mode** protected by a locally stored SHA-256 PIN so parents can configure focus limits and sleep schedules directly on a device. Because SocialBlock collects zero personal information and has no backend servers, no data from children or adults is ever collected, transmitted, or shared.

---

## 6. Changes to This Policy

If we update this Privacy Policy, we will post the revised version at this URL and update the Effective Date above.

---

## 7. Contact Us

If you have any questions about this Privacy Policy or SocialBlock's permissions, contact:

- **Developer:** Sheikh Azwad Abrar Nabil — NeosparkX  
- **Email:** abrar@neosparkx.com  
- **Website:** https://neosparkx.com  
- **GitHub:** https://github.com/nabil24024004/Social-Block

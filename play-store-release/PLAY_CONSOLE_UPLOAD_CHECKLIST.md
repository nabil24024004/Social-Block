# SocialBlock — Google Play Console Upload Checklist

Everything you need to upload and publish **SocialBlock (`com.neosparkx.socialblock`, v3.0.1-offline, Build 1)** is staged inside `D:\SocialLite\play-store-release\`.

---

## Folder Inventory

| File / Folder | Purpose | Upload Where in Play Console |
|---|---|---|
| `SocialBlock-v3.0.1-build1-release.aab` | Signed, R8-minified, 16 KB-aligned Release App Bundle (21.18 MB) | **Test and release → Production (or Closed testing) → Create new release** |
| `mapping.txt` | R8 deobfuscation map *(also auto-bundled inside `.aab`)* | Automatically imported from AAB (keep as backup) |
| `graphics/app-icon-512x512.png` | 512×512 full-bleed App Icon (PNG) | **Store presence → Main store listing → App icon** |
| `graphics/feature-graphic-1024x500.png` | 1024×500 Feature Graphic (24-bit RGB PNG) | **Store presence → Main store listing → Feature graphic** |
| `graphics/screenshots/01..06_*.png` | 6 framed 1080×1920 marketing phone screenshots | **Store presence → Main store listing → Phone screenshots** |
| `graphics/screenshots_raw/` | Unframed raw Galaxy S24 captures (backup) | Optional |
| `PLAY_STORE_LISTING.md` | App Name, Short Description, Full Description, Release Notes, Category & Tags | **Store presence → Main store listing & Store settings** |
| `PLAY_CONSOLE_DECLARATIONS.md` | Exact answers for Data Safety, AccessibilityService, VpnService, QUERY_ALL_PACKAGES, Foreground Services, IARC & App Content | **Policy and programs → App content** |
| `privacy-policy.html` | Styled standalone HTML Privacy Policy | Upload to `https://neosparkx.com/socialblock/privacy` (or use the live GitHub `PRIVACY_POLICY.md` URL right now!) |
| `keystore-info.txt` *(gitignored!)* | Upload Keystore path, alias, password, SHA-1 & SHA-256 | **DO NOT SHARE OR COMMIT** — back up `D:\SocialLite\keystore\socialblock-upload.jks` & `keystore.properties` in a password manager! |

---

## Step-by-Step Publishing Order

1. **Create App in Play Console**
   - App name: `SocialBlock: Focus & No Reels` (or `SocialBlock`)
   - Default language: English (United States)
   - App / Free → accept Developer Program Policies & US export laws.

2. **Complete App Content Declarations (`PLAY_CONSOLE_DECLARATIONS.md`)**
   - **Privacy Policy:** `https://github.com/nabil24024004/Social-Block/blob/main/PRIVACY_POLICY.md` (already live on GitHub!) or `https://neosparkx.com/socialblock/privacy` once you upload `privacy-policy.html`.
   - **App access:** All functionality available without restrictions.
   - **Ads:** No.
   - **Content rating (IARC):** Complete questionnaire → expected **Everyone / PEGI 3**.
   - **Target audience:** 13–15, 16–17, 18+.
   - **Data safety:** No user data collected or shared.
   - **AccessibilityService API:** Paste justification from `PLAY_CONSOLE_DECLARATIONS.md` + attach a 45-second unlisted YouTube demo video showing the prominent disclosure & live Reels/App blocking (shot list included in `PLAY_CONSOLE_DECLARATIONS.md`).
   - **VpnService / QUERY_ALL_PACKAGES / Foreground Services:** Paste exact justifications from `PLAY_CONSOLE_DECLARATIONS.md`.

3. **Fill Main Store Listing & Store Settings (`PLAY_STORE_LISTING.md`)**
   - Paste App Name, Short Description, Full Description.
   - Upload `app-icon-512x512.png`, `feature-graphic-1024x500.png`, and `screenshots/01..06_*.png`.
   - Category: **Productivity**, Tags: `Productivity`, `Digital wellbeing`, `Focus`, `Screen time`, `App blocker`.
   - Contact email: `abrar@neosparkx.com`, Website: `https://neosparkx.com`.

4. **Upload the Signed `.aab` Bundle**
   - Go to **Testing → Closed testing** (required first for newer personal Google Play Developer accounts: 12 testers opted in for 14 days) or **Production** (for organization accounts).
   - Keep **Google Play App Signing** enabled (default).
   - Drag and drop `D:\SocialLite\play-store-release\SocialBlock-v3.0.1-build1-release.aab`.
   - Paste the **Release Notes** from `PLAY_STORE_LISTING.md` and submit for review!

5. **Back Up Your Upload Keystore Immediately!**
   - Copy `D:\SocialLite\keystore\socialblock-upload.jks` and `D:\SocialLite\keystore.properties` (and `keystore-info.txt`) to your encrypted password manager / secure offline backup. Every future update must be signed with this same upload key (with `versionCode` incremented to `2`, `3`, etc. in `app/build.gradle.kts`).

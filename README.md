<div align="center">

<img src="docs/banner.svg" alt="Sahl Calendar · تقويم سهل" width="100%"/>

<br/><br/>

[![Latest Release](https://img.shields.io/github/v/release/AliSherif1309/SahlCalendar?label=Latest%20Release&color=0B5D4B&style=for-the-badge)](https://github.com/AliSherif1309/SahlCalendar/releases/latest)
![License](https://img.shields.io/badge/License-MIT-1E8A70?style=for-the-badge)
![Android API](https://img.shields.io/badge/Android-API%2026%E2%80%9335-073D32?style=for-the-badge)
![Kotlin](https://img.shields.io/badge/Kotlin-1.9.24-D4AF37?style=for-the-badge&labelColor=073D32)
![Zero Ads](https://img.shields.io/badge/Privacy-Zero%20Ads-0B5D4B?style=for-the-badge)

</div>

---

**Sahl Calendar (`تقويم سهل`)** is a dual **Gregorian + Hijri (Umm al-Qura)** calendar for Android (`com.sahl.calendar`) built in the **Sahl** Dark Emerald & Gold design language with direct `CalendarContract` sync and zero third-party runtime dependencies.

> **تقويم سهل:** تقويم ميلادي وهجري (أم القرى) مزدوج يعمل بلا إنترنت وبدون إعلانات — يتزامن مباشرة مع تقويمات الجهاز (`CalendarContract`) ويعرض المناسبات الإسلامية، مع ويدجت للشاشة الرئيسية ودعم كامل للعربية والإنجليزية (RTL/LTR) وخط ثمانية المدمج.

---

## ✨ Highlights · أبرز المميزات

| Feature | What it gives you |
|---|---|
| 🗓️ **Dual Gregorian + Hijri Grid** | Umm al-Qura Hijri conversion with toggleable prominence and `±2` day offset adjustment matching **Sahl Adhan**. |
| 👁️ **Month / Week / Agenda Views** | Fast switching, configurable week start (Saturday / Sunday / Monday), and 1-tap **Today** jump. |
| 🌙 **Islamic Occasion Highlights** | Subtle highlights for Ramadan, Eid al-Fitr, Eid al-Adha, Day of Arafah, Ashura, Islamic New Year, and White Days (13–15). |
| 🔄 **Direct `CalendarContract` Sync** | Read, create, edit, and delete events directly from existing Google, Exchange, Outlook, and local device calendars — zero cloud setup required. |
| 🔔 **Filter, Search & Reminders** | Toggle individual device calendars, search events live, and receive clean `SahlNotif` event reminder notifications. |
| 🪟 **Home Screen Agenda Widget** | Dark-emerald & gold widget displaying today's Hijri + Gregorian date and upcoming events. |
| ⚡ **Pure Platform Craft** | 100% pure platform Kotlin + Java 17 + Android Views/JDK (`minSdk = 26`, `targetSdk = 35`), offline **Thmanyah Sans**, `com.sahl.action.UNION_APP` integration, full EN/AR + RTL parity, and Numeral Style (`١٢٣` / `123`). |

---

## 📲 Install & Update

### 1. SahlHub (Recommended)
Install and keep **Sahl Calendar** automatically verified and updated via **[Sahl Hub](https://github.com/AliSherif1309/SahlHub/releases/latest)**.

### 2. GitHub Releases
1. Tap **[Latest Release](https://github.com/AliSherif1309/SahlCalendar/releases/latest)** above and download `SahlCalendar-v*.apk`.
2. Verify the APK SHA-256 checksum against `SHA256SUMS.txt` attached to the release.
3. Open the downloaded `.apk` on your Android device (Android 8.0+ / API 26+) to install.

### 3. Obtainium
Track signed releases automatically in **[Obtainium](https://github.com/ImranR98/Obtainium)**:
- **App Source URL:** `https://github.com/AliSherif1309/SahlCalendar`
- **APK Asset Pattern:** `SahlCalendar-v.*\.apk`

### Signing Key Transparency
- **Package ID:** `com.sahl.calendar`
- **Release Signer:** `CN=Sahl Apps`
- **SHA-256 Fingerprint:** `29:74:9F:66:4C:0B:22:34:98:14:F7:10:F6:D8:56:FB:3D:85:7B:15:B9:E8:A2:17:CB:FA:4B:74:E6:6C:79:BE`

---

## 🛠️ Build & Test

Requires JDK 17 and Android SDK 35 (`minSdk = 26`, `targetSdk = 35`):

```bash
./gradlew testDebugUnitTest assembleDebug assembleRelease
```

---

## 🌿 The Sahl Apps Family · عائلة تطبيقات سهل

A calm, ad-free, bilingual (**Arabic & English**) suite of everyday Android apps crafted in **Dark Emerald & Gold**:

| App | Purpose |
|---|---|
| [Sahl Hub](https://github.com/AliSherif1309/SahlHub) | Verified catalog & updater for the Sahl suite |
| [Sahl Adhan](https://github.com/AliSherif1309/SahlAdhan) | Offline prayer times, adhan alerts & widgets |
| [Sahl Qibla](https://github.com/AliSherif1309/SahlQibla) | Qibla compass & orientation |
| [Sahl Clock](https://github.com/AliSherif1309/SahlClock) | Alarms, Fajr prayer-linked alarms, world clock, timer & stopwatch |
| [Sahl Calendar](https://github.com/AliSherif1309/SahlCalendar) | Dual Gregorian & Hijri (Umm al-Qura) calendar |
| [Sahl Weather](https://github.com/AliSherif1309/SahlWeather) | Weather, Gulf dust & air quality via Open-Meteo |
| [Sahl Calc](https://github.com/AliSherif1309/SahlCalc) | Zero-permission scientific calculator & unit converter |
| [Sahl Recorder](https://github.com/AliSherif1309/SahlRecorder) | Offline AAC/M4A voice recorder with waveform & bookmarks |
| [Sahl Tasks](https://github.com/AliSherif1309/SahlTasks) | Offline task, habit & focus manager |
| [Sahl Notes](https://github.com/AliSherif1309/SahlNotes) | Offline-first dark-emerald notes & checklists |
| [Sahl Bookmarks](https://github.com/AliSherif1309/SahlBookmarks) | Lightweight Share-to-Save inbox |

Also in the family: [Sahl Theme](https://github.com/AliSherif1309/SahlHome) · [Sahl Phone](https://github.com/AliSherif1309/SahlPhone) · [Sahl Contacts](https://github.com/AliSherif1309/SahlContacts) · [Sahl Messages](https://github.com/AliSherif1309/SahlMessages) · [Sahl Voice](https://github.com/AliSherif1309/SahlVoice) · [Sahl Camera](https://github.com/AliSherif1309/SahlCamera) · [Sahl Gallery](https://github.com/AliSherif1309/SahlGallery) · [Sahl Files](https://github.com/AliSherif1309/SahlFiles) · [Sahl PDF](https://github.com/AliSherif1309/SahlPDF) · [Sahl Maps](https://github.com/AliSherif1309/SahlMaps) · [Sahl Tools](https://github.com/AliSherif1309/SahlTools) · [Sahl Sync](https://github.com/AliSherif1309/SahlSync) · [Sahl Kids](https://github.com/AliSherif1309/SahlKids) · [Sahl TV](https://github.com/AliSherif1309/SahlTV-Launcher)

---

## 📄 License

Licensed under the MIT License.

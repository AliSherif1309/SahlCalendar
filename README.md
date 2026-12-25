# Sahl Calendar (`com.sahl.calendar`)

Dual **Gregorian + Hijri (Umm al-Qura)** calendar for Android built in the **Sahl** visual language — dark emerald (`#091E18` / `#0E2A22`) & Sahl Gold (`#E5BC54`), offline **Thmanyah** Arabic typography, and **zero third-party runtime dependencies**.

## Features
- **Dual Gregorian + Hijri Month Grid**: Toggleable Hijri prominence and `±2` day Umm al-Qura offset adjustment matching `SahlAdhan`.
- **Month / Week / Agenda Views**: Fast switching, configurable week start (Saturday / Sunday / Monday), and 1-tap **Today** jump.
- **Islamic Occasion Highlights**: Subtle highlights for Ramadan, Eid al-Fitr, Eid al-Adha, Day of Arafah, Ashura, Islamic New Year, and White Days (13–15).
- **Direct Android `CalendarContract` Sync**: Read, create, edit, and delete events directly from existing Google, Exchange, Outlook, and local device calendars — zero cloud setup required.
- **Calendar Visibility Filter, Search & Reminders**: Toggle individual device calendars, search events live, and receive clean `SahlNotif` event reminder notifications.
- **Home Screen Agenda Widget**: Dark-emerald & gold widget displaying today's Hijri + Gregorian date and upcoming events.
- **Full EN/AR + RTL Parity**: Complete English/Arabic localization with Numeral Style (`١٢٣` / `123`) toggle.

## Build & Test
```bash
./gradlew testDebugUnitTest assembleDebug assembleRelease
```

## Architecture
- Pure platform Kotlin + Java 17 + Android Views / JDK (`minSdk = 26`, `targetSdk = 35`).
- Zero third-party runtime libraries.
- `com.sahl.action.UNION_APP` intent filter for Sahl Suite integration.
- Built-in release update checker (`Updater.kt`).

## License
MIT

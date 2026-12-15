# Reisemester – iPhone-app

En familievennlig reisespill-app for iPhone (SwiftUI, iOS 18+). Spill, quiz,
oppdrag, skiltjakt, fotojakt og pauseaktiviteter for hele familien på tur i
Europa. Appen virker helt uten nett: all framgang lagres lokalt på telefonen.

Språk: norsk og engelsk (velges på appens startside).

## Bygg og kjør

1. Åpne `Reisemester.xcodeproj` i Xcode.
2. Velg ditt eget utviklerteam under Signing & Capabilities om nødvendig.
3. Bygg og kjør på simulator eller iPhone (`Cmd+R`).

Ingen konto, nøkler eller backend trengs.

## Innhold

- Reisebingo, quiz, oppdrag, landfakta med GPS-innsjekk og kart
- Skiltjakt (bil) / foto-basert finn-liste for tog, fly, buss, båt og til fots
- Familieprofiler med poengtavle, merker og diplom
- Belønninger med valgfri foreldre-PIN, «Smak landet», fotojakt og fotodagbok
- Pauseaktiviteter for stopp underveis

Innholdsdata ligger i `Reisemester/Resources/*.json` (norsk) og
`*_en.json` (engelsk).

## Android

Android-versjonen ligger i `android/` (Kotlin + Jetpack Compose) og bruker de
samme innholdsfilene i `Reisemester/Resources/` som iPhone-appen.

1. Installer Android Studio og åpne mappa `android/`, eller bygg fra terminalen:
   `cd android && ./gradlew assembleDebug`
2. APK-filen havner i `android/app/build/outputs/apk/debug/app-debug.apk`.
3. Enhetstester for poeng og stjerner: `./gradlew testDebugUnitTest`

## Holde iPhone og Android like

- `docs/feature-spec.md` beskriver hvordan funksjonene skal virke. Beskriv nye funksjoner der først, og lag dem så i begge appene.
- Innhold (quiz, bingo, oppdrag, maler for reiseoppsummeringen) ligger bare i `Reisemester/Resources/` og brukes av begge appene.
- All skjermtekst skrives som `t("norsk", "english")`. Sjekk at appene har like tekster:

  ```bash
  python3 tools/check_parity.py
  ```

- GitHub Actions (`.github/workflows/ci.yml`) kjører tekstsjekken, Android-testene og iPhone-testene ved hver push.

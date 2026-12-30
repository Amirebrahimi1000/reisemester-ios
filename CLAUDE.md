# Reisemester – iPhone og Android

Reisespill for familier: spill, quiz, oppdrag og poengtavle, helt uten nett og uten konto.
Svar brukeren på norsk.

- iPhone: SwiftUI, iOS 18+, i `Reisemester/`
- Android: Kotlin + Jetpack Compose, i `android/`
- Webversjonen er et eget repo: https://github.com/Amirebrahimi1000/reisemester

## Bygg og test

```bash
python3 tools/check_parity.py
cd android && ./gradlew :app:testDebugUnitTest :app:assembleDebug
xcodebuild test -project Reisemester.xcodeproj -scheme Reisemester -destination "platform=iOS Simulator,name=iPhone 17 Pro" -only-testing:ReisemesterTests -parallel-testing-enabled NO CODE_SIGNING_ALLOWED=NO
```

Android trenger JDK; den som følger med Android Studio virker
(`export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`).

## Regler

- **Begge appene skal være like.** Beskriv nye funksjoner i `docs/feature-spec.md` først, og lag dem så i begge.
- **Innhold ligger bare ett sted:** `Reisemester/Resources/`. Android leser de samme filene.
- **All skjermtekst** skrives som `t("norsk", "english")`, eller `Lang.tr(...)` på iPhone. Kjør tekstsjekken etter endringer.
- **Poeng og stjerner** skal ha tester på begge plattformer.
- **Personvern:** ingen konto, server eller sporing. Bilder og posisjon blir på telefonen.
- **Profilbilder** deles aldri i QR-koden eller reiseoppsummeringen; der vises emojien.
- **Lagring av bilder:** skriv ny fil ferdig, oppdater spilleren, og slett gammel fil til slutt.
- App-ID-en `no.reisemester.app` er lik på begge. Å endre den gir en ny app uten gamle data.
- Spør brukeren før commit og push.

## Status per 30.12.2026

Ferdig i begge appene: norsk og engelsk, startside, profiler med ekte bilde, rettferdig poengberegning,
lydquiz, deling av poengtavla med QR og reiseoppsummering.
Ved siste endring besto 45 iPhone-tester og 71 Android-tester lokalt.

**Ikke testet:**
- Kameraet på en ekte telefon, og om bilder tatt med telefonen snudd vises riktig vei
- Profilbilde på poengtavla og foreldresiden, sjekket på skjerm

## Neste steg

1. **Nytt navn.** «Reisemester» fungerer dårlig på engelsk. Navnet er ikke bestemt; spør brukeren.
   Sjekk varemerker før det tas i bruk. Navnet står blant annet i:
   - iPhone: `ReisemesterApp.swift`, `Home.swift`, `MoreViews.swift`, `RemoteBoard.swift` og `project.pbxproj` (også tillatelsestekstene)
   - Android: `AndroidManifest.xml`, `MainActivity.kt`, `Home.kt`, `More.kt`, `TripSummary.kt`, `ShareLeaderboard.kt`, `GameStore.kt`
   - Felles: `summary_template*` i `Reisemester/Resources/`, og `tools/check_parity.py`
   - «Reisemester» er også navnet på et nivå og en diplomtittel. Avklar om de skal beholdes.
2. **Rett CI for Android.** Jobben stopper i steget `android-actions/setup-android@v3`, før testene kjører.
3. **Maskot.** Reven Rasmus bruker 🦊, som også er standard profilbilde. Vurder en egen tegnet figur.
4. **Butikkene.** Utviklerkontoer, signering (`DEVELOPMENT_TEAM` er tom) og butikktekster gjenstår.

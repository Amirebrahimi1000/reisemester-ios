# Reisemester – felles funksjonsspesifikasjon (iPhone + Android)

Begge appene skal oppføre seg likt. Ny funksjonalitet beskrives her først, og
implementeres så i både `Reisemester/` (SwiftUI) og `android/` (Kotlin/Compose).
All skjermtekst skrives som `t("norsk", "english")` med **identisk** tekst på
begge plattformer – `tools/check_parity.py` sjekker dette.

Innhold (JSON, maler) ligger bare ett sted: `Reisemester/Resources/`, og leses
av begge apper. `*_en.*` brukes når engelsk er valgt.

---

## 0. Startside (første oppstart)

Vises når det ikke finnes noen spiller ennå (`playerName` er tomt). Én side med, i rekkefølge:
stort valgt profilbilde, «Reisemester», slagord, språkvelger, `t("Hva heter du?", "What's your name?")`,
`t("Velg profilbilde", "Choose your profile picture")` (rutenett med 5 kolonner av `avatarChoices`),
`t("Hvor gammel er du?", "How old are you?")` med alder 3–99 og forklaring, knappen `t("Start reisen! 🎉", "Start the journey! 🎉")`
(inaktiv uten navn) og `t("Ingen konto. Alt lagres på denne telefonen.", "No account needed. Everything is saved on this phone.")`.

- Utkastet (navn, bilde, alder) ligger over språkbyttet i visningstreet, så det overlever bytte av språk.
- `completeOnboarding(name, avatar, age)` trimmer navnet, avviser tomt navn, bruker første avatar hvis den ukjent, begrenser alder til 3–99, lager første spiller og setter `playerName` og `hasSeenWelcome`.
- Deretter vises «Lag tur» som før.

## 0b. Ekte bilde som profilbilde

Hver spiller har alltid en emoji (`avatar`) og kan i tillegg ha et ekte bilde.

- Modell: `FamilyMember.photo: String?` = filnavn i appens egen mappe `profiles/` (f.eks. `<memberId>-<tilfeldig>.jpg`). Feltet er valgfritt, så gamle data leses uendret.
- Lagring: bildet beskjæres til kvadrat i midten, skaleres til 512 × 512 px og lagres som JPEG kvalitet 0,8.
  Ny fil skrives ferdig **før** spilleren oppdateres; gammel fil slettes **etter**. Feiler skrivingen, endres ingenting.
  Hver nye fil får nytt navn (ingen overskriving av en fil som vises).
- Store-API (likt på begge): `setMemberPhoto(memberId, imageBytes) -> Bool`, `removeMemberPhoto(memberId)`, `photoFile(member) -> fil/URL?`.
  `deleteMember` sletter også bildefilen. `completeOnboarding(name, avatar, age, photo: bytes?)` lagrer bildet for første spiller.
- Visning: `AvatarBubble` tar spilleren (eller emoji + valgfri bildefil) og viser bildet rundt beskåret, ellers emojien. Brukes overalt der spilleren vises (startside, hjem-pillen, spillervelger, familie, poengtavle, belønninger).
- Hvor bildet IKKE brukes: QR-deling (bare emoji, for at koden skal være liten nok), tekst i toasts, delt tekst og utskrift av reiseoppsummering.
  Fjernspillere fra en annen telefon vises alltid med emoji.
- Velge bilde: under profilbilde-rutenettet knappene `t("Ta bilde", "Take photo")` og `t("Velg fra bilder", "Choose from photos")`,
  og når et bilde er valgt `t("Fjern bilde", "Remove photo")`. Emoji-rutenettet står igjen og velger emojien (brukes som reserve og i QR).
  Hint: `t("Bildet blir bare på denne telefonen. Deler dere poengtavla med QR, vises emojien.", "The photo stays on this phone. If you share the leaderboard by QR, the emoji is shown.")`.
  Samme valg finnes når man redigerer en spiller (Familie / foreldremodus).
  iOS: `PhotosPicker` og kamera via `UIImagePickerController` (kamera-tekst finnes). Android: Photo Picker (`PickVisualMedia`, ingen tillatelse) og kamera som i fotojakten.
- Startsiden: valgt bilde vises i den store sirkelen øverst; utkastet (bildebytes) overlever språkbytte som resten av utkastet.

## 1. Poeng (eksisterer)

- `starItems(progress)` er den eneste definisjonen av hvordan stjerner telles.
- Hver stjerne krediteres den aktive spilleren (`credits[tripId][itemKey]`).
- Rå poeng = egne kreditter + gammel `ledger` (før oppgradering).
- Rettferdige poeng = rå × alder-faktor (1,6 under 7 · 1,3 for 7–9 · 1,1 for 10–12 · 1,0 ellers), avrundet.

## 2. Lydquiz (uten skjerm, mot bilsyke)

Inngang: øverst i spill-lista. Tittel `t("Lydquiz", "Audio quiz")`,
undertekst `t("Spørsmål leses høyt – ingen trenger å se på skjermen", "Questions are read aloud – nobody needs to look at the screen")`.

- Spørsmål: de samme rute-filtrerte quizspørsmålene som quiz-fanen, stokket, 10 per runde.
- For hvert spørsmål, i rekkefølge, hver del startes først når forrige utsagn er ferdig lest (callback, ikke faste pauser):
  1. `"<Spørsmål|Question> N. <spørsmål>"`
  2. Alternativene: `"A: …. B: …. C: …. D: …."`
  3. Tenketid 8 sekunder (stille; skjermen viser nedtelling).
  4. `"<Svaret er|The answer is> <bokstav>: <alternativ>."` etterfulgt av `fact`.
  5. 2 sekunders pause, så neste spørsmål.
- Etter siste spørsmål: `t("Det var siste spørsmål. Godt jobbet!", "That was the last question. Well done!")` og knappen `t("Ny runde", "New round")`.
- Pause stopper talen; Fortsett leser gjeldende del på nytt. Quizen pauses når skjermen skjules og stoppes når den forlates.
- Kontroller: stor Start/Pause-knapp, `t("Neste", "Next")` (hopp over), `t("Gjenta", "Repeat")` (les nåværende spørsmål på nytt).
- Skjermen: mørk (marineblå), viser bare «Spørsmål N av 10» og nedtelling. Bryter `t("Vis teksten", "Show the text")` (av som standard) viser spørsmål og alternativer.
- Stemme: `nb-NO` eller `en-GB` etter valgt språk, litt roligere enn standard tempo. Mangler stemmen, brukes standardstemmen og det vises et lite hint.
- Ingen stjerner: svarene er muntlige og kan ikke krediteres rettferdig. Vis `t("Lydquizen gir ingen stjerner – bare moro!", "The audio quiz gives no stars – just for fun!")`.
- Skjermen holdes våken mens quizen går. Alt tale stoppes når skjermen forlates.
- **Ingen race conditions:** hver start/pause/neste/gjenta øker en generasjonsteller; callbacks og tidtakere fra en eldre generasjon ignoreres. Android-callbacks (UtteranceProgressListener) kommer på en annen tråd og skal postes til hovedtråden før tilstand endres. Bruk en egen tale-instans, ikke den som brukes til hilsener i Land.

## 3. Del poengtavla mellom telefoner (QR, uten nett)

Inngang: knapp `t("Del", "Share")` i verktøylinja på Poengtavla → ark `t("Slå sammen poengtavla", "Combine leaderboards")`.

Arket viser telefonens egen QR-kode (stor), knappen `t("Skann den andre telefonens kode", "Scan the other phone's code")`,
hint `t("Skann hverandres koder, så ser begge telefonene hele familien.", "Scan each other's codes so both phones show the whole family.")`,
og lista over tilkoblede telefoner med `t("Oppdatert", "Updated")` HH:mm og knappen `t("Fjern", "Remove")`.

### Format (versjon 1)

QR-teksten er `RM1:` etterfulgt av kompakt JSON (UTF-8):

```json
{"v":1,"d":"<deviceId>","n":"<navn på første spiller>","t":<unix-sekunder>,"day":"yyyy-MM-dd",
 "m":[{"i":"<memberId>","n":"Ida","a":"🦊","g":6,"td":<rå poeng i dag>,"tt":<rå poeng totalt>}]}
```

- `deviceId`: tilfeldig UUID, laget én gang og lagret under nøkkelen `deviceId`.
- Bare telefonens egne spillere eksporteres (aldri importerte).
- `day` er telefonens `dayKey()` da koden ble laget.

### Import

- Avvis (med vennlig feilmelding `t("Fant ingen gyldig Reisemester-kode", "No valid Reisemester code found")`) hvis: prefiks mangler, JSON er ugyldig, `v != 1`,
  `d` er tom eller lik egen `deviceId` (`t("Dette er din egen kode", "This is your own code")`), mer enn 12 spillere,
  navn tomt eller over 30 tegn (etter trimming), avatar over 8 tegn, alder utenfor 0–120, poeng utenfor 0–100 000,
  tom eller duplisert spiller-id, negativ `t`, eller enhetsnavn `n` som bryter navneregelen.
- Tegn telles som synlige tegn (Swift `String.count`, grafemer på Android), så 🦊 er ett tegn.
- Eksport rydder egen kode før den lages (maks 12 spillere, trimmede navn, poeng og alder innenfor grensene), slik at den andre telefonen aldri avviser den.
- Lagres i `remoteDevices: deviceId → snapshot` (nøkkel `remoteDevices`). Nyeste vinner: et snapshot erstattes bare hvis ny `t` ≥ lagret `t`. Å skanne samme kode flere ganger endrer ingenting.
- Hele importen er én tilstandsendring (ingen halvveis lagret tilstand).

### Bruk

- Poengtavla (`standings`) og lag-snitt inkluderer fjernspillere, merket med `📱 <enhetsnavn>`.
- Fjernspillerens «i dag» = `td` bare hvis `day` == dagens `dayKey()`, ellers 0. «Totalt» = `tt`.
- Rettferdige poeng bruker samme alder-faktor.
- Fjernspillere vises aldri i spillervelgeren, kan ikke løse inn belønninger og påvirker ikke `balance`.
- QR-generering: iOS CoreImage `CIQRCodeGenerator` (korreksjon M). Android `com.google.zxing:core`.
- Skanning: iOS VisionKit `DataScannerViewController` (sjekk `isSupported`/`isAvailable`, ellers melding). Android Google Code Scanner (`play-services-code-scanner`, trenger ingen kameratillatelse); feiler den, vis melding.

## 4. Reiseoppsummering

Inngang: øverst i Mer-lista. Tittel `t("Reisen vår", "Our journey")`, undertekst `t("Oppsummering til å skrive ut eller dele", "A summary to print or share")`.

Skjermen viser det samme som malen: tur, fra → til, avstand (haversine, avrundet km), stjerner og nivå,
besøkte land (flagg), quiz riktige/besvarte, bingoruter, bilskilt, oppdrag, pauser, poengtavla (totalt), bilder og dagbok.

Knapper:
- `t("Skriv ut / lagre PDF", "Print / save PDF")`: fyll `summary_template[_en].html` og åpne systemets utskrift (der kan man også lagre som PDF). iOS: WKWebView + `viewPrintFormatter()` i `UIPrintInteractionController`. Android: WebView + `createPrintDocumentAdapter` i `PrintManager`.
- `t("Del", "Share")`: fyll `summary_template[_en].txt` og del som ren tekst.

### Plassholdere

Alle `{{NAVN}}` i malene skal erstattes i én omgang (ukjente plassholdere blir tomme, innsatt brukertekst skannes aldri på nytt); ingen `{{` skal bli igjen. **All brukertekst HTML-escapes** (`& < > " '`) før den settes inn i HTML.

| Plassholder | Innhold |
|---|---|
| `TRIP_EMOJI`, `TRIP_NAME`, `FROM`, `TO` | fra aktiv tur |
| `DISTANCE_KM` | haversine fra → til, heltall |
| `DATE` | dagens dato, samme format som dagboka |
| `STARS`, `LEVEL_NUMBER`, `LEVEL_NAME` | `stars`, `level` |
| `COUNTRY_FLAGS`, `COUNTRIES_COUNT` | flagg for `progress.countries` i rutens rekkefølge, adskilt med mellomrom |
| `QUIZ_CORRECT`, `QUIZ_ANSWERED` | antall `true` / antall i `progress.quiz` |
| `BINGO_FOUND` | sum av markerte ruter |
| `PLATES_FOUND`, `MISSIONS_DONE`, `PAUSES_DONE`, `PHOTOS_COUNT`, `JOURNAL_COUNT` | antall |
| `STANDINGS_ROWS` | per spiller (totalt, sortert som poengtavla): `<tr><td>{rang}</td><td>{avatar} {navn}</td><td class="num">{rå}</td><td class="num">{rettferdig}</td></tr>` |
| `STANDINGS_TEXT` | per spiller: `{rang}. {avatar} {navn} – {rettferdig} ⭐` + linjeskift |
| `PHOTOS_HTML` | maks 12 nyeste: `<figure><img src="data:image/jpeg;base64,{…}" alt=""><figcaption>{bildetekst}</figcaption></figure>`, bildet nedskalert til maks 800 px, JPEG-kvalitet 0,7 |
| `JOURNAL_HTML` | alle, nyeste først: `<article><h3>{humør} {dato} · {land}</h3><p>{tekst}</p></article>` |

Tom liste → tom streng (malen viser selv «Ingenting her ennå»).

## 5. App Store / Google Play

- iOS bundle-ID `no.reisemester.app`, samme som Android `applicationId`.
- `Reisemester/PrivacyInfo.xcprivacy`: ingen sporing, ingen innsamlede data, UserDefaults (CA92.1).
- Tillatelsestekster er tospråklige og sier at bilder og posisjon blir på telefonen.

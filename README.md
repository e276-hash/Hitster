# SONGLINE – Das Musik-Zeitstrahlspiel (Android)

Kotlin · Jetzt Jetpack Compose · Material 3 · Room · DataStore · CameraX + ML Kit · Spotify Web API (PKCE)

Eigenständiges Musik-Partyspiel mit **eigenem Branding** und einem vollständig anpassbaren **Design-Studio**.
Es unterstützt eigene Karten (eigene QR-Codes) und das Einlesen originaler Spielkarten über deren QR-Code.
Es ist ein unabhängiges Projekt und nicht mit HITSTER, Jumbo oder Spotify verbunden.

## APK bauen (GitHub Actions)
1. Projekt in ein GitHub-Repository pushen (Branch `main`).
2. Tab **Actions → Android Debug APK** läuft automatisch (oder „Run workflow“).
3. Nach dem Lauf unter **Artifacts → `songline-debug-apk`** die APK herunterladen und installieren.
Schlägt der Build fehl, liegt das Log als Artifact `build-log` bei – bitte die letzten Fehlzeilen weitergeben.

Lokal: Android Studio (Koala+) öffnen, JDK 17, `./gradlew assembleDebug`.

## Spotify einrichten (einmalig, nötig für Original-Karten und Wiedergabe)
1. https://developer.spotify.com/dashboard → *Create app*.
2. **Redirect URI**: `songline://callback` (Spotify-Regeln für Redirect-URIs ändern sich – bei Fehlermeldung dort prüfen).
3. In der App: *Einstellungen → Streaming-Dienst* → Client-ID einfügen → *Mit Spotify verbinden*.
Es wird nur das Client-ID-Verfahren mit PKCE genutzt (kein Secret, kein Passwort in der App). Tokens liegen verschlüsselt (Android Keystore).
Direkte Wiedergabe über die Web-API braucht **Spotify Premium** und die geöffnete Spotify-App auf dem Gerät. Ohne Premium bietet die App „In Spotify öffnen“.
Hinweis: Spotify hat 2024/25 mehrfach API-Regeln für Entwickler-Apps geändert (z. B. Nutzerlimits im Development-Modus). Bitte im Dashboard prüfen.

## Original-Karten – was technisch möglich ist
Die öffentliche Datei `gameset_database.json` enthält pro Edition nur **Kartennummer → Spotify-Track-ID** (kein Titel, kein Jahr).
Die App lädt sie (ohne Umgehung von Zugriffsschutz), erkennt QR-Links wie `…/de/00232` und holt Titel, Interpret und **Albumjahr** über die Spotify-API.
Grenzen:
- Das Albumjahr ist nicht immer das Originaljahr (Compilations/Neuauflagen). Im Spiel gibt es **„Jahr korrigieren“**, die Korrektur wird gespeichert.
- Kartennummern sind **nicht edition-eindeutig**. Die App wählt per SKU im QR (falls vorhanden), sonst nach Spracheinstellung/Heuristik. Wähle bei Bedarf unter *Einstellungen → Original-Edition* die richtige Box.
- Welche Editionen enthalten sind, bestimmt die Datei; Aktualisierung über *Kartendatenbank aktualisieren*.

## Eigene Karten
Kartenverwaltung → Set anlegen → Karten (Suche über Spotify oder manuell), CSV-Import/-Export (`title;artist;year;spotify;cover`), QR je Karte (teilen) und **Druckbogen-PDF** (Vorder-/Rückseiten, duplextauglich). Max. 500 Karten je Set. Eigene und Original-Karten laufen im selben Spiel.

### Songs oder ganze Playlists per Link importieren
Kartenverwaltung → Set öffnen → **Link importieren** (oder auf der Startseite der Kartenverwaltung **Set aus Spotify-Link**). Song-Link = 1 Karte, Playlist-Link = alle Songs (max. 500, Duplikate werden übersprungen). Titel, Interpret, Cover und Jahr kommen von Spotify; das Jahr ist das Albumjahr und sollte geprüft werden. Von Spotify erstellte oder private Playlists sind über die API oft nicht lesbar – dann die Songs in eine eigene öffentliche Playlist kopieren.

### Drucken / PDF
Im Set auf **Drucken / PDF**: direkt drucken (Android-Druckdialog), PDF teilen oder speichern. Layout: A4, 3×4 Karten (6×6 cm), Vorder- und Rückseiten abwechselnd.

### Edition der Originalkarten
Dieselbe Kartennummer kommt in mehreren Editionen (Boxen) mit unterschiedlichen Songs vor. Die App fragt deshalb einmalig nach der Edition: Beim ersten mehrdeutigen Scan (oder unter *Einstellungen → Edition per Karte bestimmen*) erscheint eine Liste mit Edition und Song je Nummer, du tippst die Zeile an, die zu deiner Karte passt. Bei einem falschen Song hilft „Falscher Song? Edition wählen“.

### Nur abspielen
*Jetzt spielen → Spielart → Nur Songs abspielen*: Karte scannen, Song läuft, nichts wird angezeigt (optional „Auflösen“). Kein Zeitstrahl, keine Punkte.

## Spielablauf
Spieler/Namen/Modus wählen → jeder erhält eine Startkarte → Karte scannen (oder Nummer eingeben / Zufallskarte aus eigenen Sets) → Song hören → im Zeitstrahl platzieren → prüfen → nächster Spieler. Modi: Klassisch, Sprint, Experte. Token: Überspringen (1), Karte kaufen (3), Bonus für Titel & Interpret.

## Architektur
`theme/` zentrales Theme-System (alle Farben/Effekte in `ThemeSpec`, keine Farben in Screens) · `data/db` Room · `data/settings` DataStore · `data/spotify` Auth/API/Wiedergabe · `data/hitster` Kartendatenbank · `data/cards` QR/CSV/PDF · `game/` Spiellogik · `ui/` Compose-Screens · Mehrsprachigkeit über `values/` (DE) und `values-en/` (EN).

## Ehrlicher Status
- Die Code-Basis wurde statisch geprüft (Syntax, Ressourcen, interne Imports), aber **nicht in dieser Umgebung kompiliert** (Android-Maven nicht erreichbar). Der erste CI-Lauf ist der echte Test.
- Nicht umgesetzt: weitere Streaming-Dienste (nur Spotify), Spotify-App-Remote-SDK, Vorschau-Clips über `preview_url` (von Spotify weitgehend abgeschaltet – „Vorschau“ nutzt stattdessen einen Ausschnitt per Seek + Pause).

## Updates installieren (ohne Deinstallation)
Alle Builds werden mit demselben, im Projekt abgelegten Schlüssel (`app/songline-debug.keystore`) signiert und die Versionsnummer steigt mit jedem GitHub-Lauf. Dadurch lässt sich eine neue APK über die installierte App installieren. Nur für die **erste** APK mit diesem Schlüssel muss die alte App einmal deinstalliert werden. Vorher unter *Einstellungen → Datensicherung* ein Backup exportieren und danach wieder importieren. Der Schlüssel ist nur für private Debug-Builds gedacht, nicht für den Play Store.

## Karten-Designer (Druckkarten)
*Einstellungen → Karten-Designer* (oder im Set unter *Drucken / PDF → Kartendesign anpassen*). Gestaltet Vorder- und Rückseite der selbst gedruckten Karten: Größe (50/55/60 mm), Farben, Rahmen, Ecken, Dekoration, QR-Größe und beliebig viele Texte mit Variablen `{title} {artist} {year} {decade} {set} {no} {id} {date}`, jeweils mit Position, Größe, Schrift, Farbe und Ausrichtung. Vorschau und PDF nutzen denselben Zeichencode. Vorlagen: Klassisch, Retro, Minimal, Plakativ. Das Layout wird gespeichert und im Backup mitgesichert.

## Doppelte Songs vermeiden
Beim Import (Link, Playlist, CSV) und beim manuellen Hinzufügen prüft die App, ob ein Song schon in einem **anderen** Kartenset liegt (gleiche Spotify-ID oder gleicher Titel + Interpret). Doppelte werden übersprungen und in der Meldung mit dem Set-Namen genannt. Beim manuellen Hinzufügen gibt es eine Warnung; erneutes Speichern fügt die Karte trotzdem hinzu. Abschaltbar unter *Einstellungen → Doppelte Songs vermeiden* oder direkt im Import-Dialog. Beim digitalen Kartenziehen wird derselbe Song nie zweimal gespielt.

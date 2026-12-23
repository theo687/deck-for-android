# Releases bauen und signieren

Ein Release entsteht, wenn du ein Tag wie `v0.2.0` pushst (Workflow `release.yml`); Tags mit Bindestrich wie `v0.1.0-beta.1` werden automatisch als Pre-release markiert. Ohne Signatur-Secrets
bricht der Lauf mit einer Fehlermeldung ab, weil eine unsignierte APK nicht installierbar ist. Für ein installierbares Release brauchst du einmalig einen Keystore.

## 1. Keystore erzeugen (Windows)

Android Studio: **Build → Generate Signed Bundle / APK → APK → Create new…**
oder per PowerShell (`keytool` liegt im JDK von Android Studio und ist nicht im PATH, daher voller Pfad mit `&`):

```powershell
New-Item -ItemType Directory "$HOME\deck-keystore" -Force
& "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -genkeypair -v -keystore "$HOME\deck-keystore\deck.jks" -alias deck -keyalg RSA -keysize 4096 -validity 10000
```

Bewahre `deck.jks` und die Passwörter sicher auf (z. B. Passwortmanager). Ohne sie sind spätere Updates nicht mehr möglich. Die Datei gehört nicht ins Repo (`*.jks` steht in der `.gitignore`).

## 2. Secrets in GitHub setzen

Repo → Settings → Secrets and variables → Actions:

| Secret | Inhalt |
| --- | --- |
| `DECK_KEYSTORE_BASE64` | Keystore als Base64, PowerShell: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\deck-keystore\deck.jks")) \| Set-Clipboard` |
| `DECK_KEYSTORE_PASSWORD` | Keystore-Passwort |
| `DECK_KEY_ALIAS` | `deck` |
| `DECK_KEY_PASSWORD` | Schlüssel-Passwort |

## 3. Release auslösen

```
git tag v0.1.0-beta.1   # Pre-release; für ein normales Release z. B. v0.2.0
git push origin v0.1.0-beta.1
```

Die signierte APK hängt danach am GitHub-Release und lässt sich auf dem Handy installieren.

## iOS: IPA und SideStore-Quelle

Derselbe Tag baut nach der APK auch eine unsignierte `deck-<tag>.ipa`, hängt sie ans Release und aktualisiert die SideStore-Quelle. Secrets braucht das nicht. GitHub teilt macOS-Runner manchmal nicht zu; dann im Lauf **Re-run failed jobs** klicken.

Einmalig auf dem iPhone: in SideStore unter **Sources → +** diese Adresse hinzufügen:

```
https://raw.githubusercontent.com/theo687/deck-client/sidestore/apps.json
```

Danach erscheint Deck in der Quelle, neue Releases (auch Betas) bietet SideStore als Update an. Die Quelle entsteht beim ersten Release mit IPA.

### Widget

Beim Installieren fragt SideStore nach den App-Erweiterungen: **behalten**, sonst fehlt das Widget. Mit einer kostenlosen Apple-ID zählt das Widget als zweite App-ID (höchstens 10 in 7 Tagen). Danach die App einmal öffnen und das Widget „Aufgaben“ zum Homescreen hinzufügen.

## Lokal signiert bauen

Dieselben Werte als Umgebungsvariablen (`DECK_KEYSTORE_FILE`, `DECK_KEYSTORE_PASSWORD`, `DECK_KEY_ALIAS`, `DECK_KEY_PASSWORD`) setzen und `gradlew.bat assembleRelease` ausführen.

Hinweis: Die Application-ID `de.theo687.deck` bitte vor dem ersten verteilten Release endgültig festlegen, sie lässt sich danach nicht mehr ändern.

## Automatisches Update in der App

Die App sucht beim Start (höchstens alle 12 Stunden) und unter Einstellungen → App-Update nach einem neueren GitHub-Release mit APK. Version und `versionCode` setzt der Release-Workflow aus dem Tag (`v0.2.0` → 0.2.0), daher immer mit einem neuen, höheren Tag veröffentlichen und denselben Keystore verwenden, sonst lehnt Android das Update ab. Beim ersten Mal fragt Android nach der Erlaubnis „Unbekannte Apps installieren“; die Installation selbst bestätigst du immer. Debug-Builds sind ausgenommen. Betas werden nur angeboten, wenn bereits eine Beta installiert ist.

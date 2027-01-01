# Veröffentlichung auf F-Droid (reproduzierbarer Build)

F-Droid baut die App selbst aus dem getaggten Quelltext, vergleicht das Ergebnis mit der APK aus dem
GitHub-Release und liefert bei Übereinstimmung **unsere** signierte APK aus.

## Einmalig: Signaturschlüssel

Der Schlüssel darf nie ins Repo und darf nicht verloren gehen (Backup!). Ohne ihn gibt es keine
Updates mehr.

```bash
keytool -genkeypair -v -keystore merlin-release.jks -alias merlin -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 merlin-release.jks   # Ausgabe für das Secret MERLIN_KEYSTORE_BASE64
keytool -list -v -keystore merlin-release.jks -alias merlin | grep SHA256
```

Unter *Settings → Secrets and variables → Actions* anlegen: `MERLIN_KEYSTORE_BASE64`,
`MERLIN_KEYSTORE_PASSWORD`, `MERLIN_KEY_ALIAS` (`merlin`), `MERLIN_KEY_PASSWORD`.

Soll die App auch über Google Play laufen und man zwischen beiden Quellen ohne Neuinstallation
wechseln können, muss derselbe Schlüssel bei Play App Signing als eigener App-Signaturschlüssel
hochgeladen werden.

## Jedes Release

1. `versionCode` und `versionName` in `app/build.gradle.kts` erhöhen. Der Tag muss `v<versionName>` heißen,
   sonst bricht der Workflow ab.
2. `fastlane/metadata/android/{de-DE,en-US}/changelogs/<versionCode>.txt` anlegen (max. 500 Zeichen).
3. Auf `main` taggen und pushen: `git tag v<versionName> && git push origin v<versionName>`.
   Der Workflow `release.yml` hängt `merlin-<versionName>.apk` an das Release.

F-Droid erkennt neue Tags danach selbst.

## Update-Prüfung in der App

Die App kann neue Releases selbst von GitHub laden (`update/AppUpdater.kt`). Der Schalter unter
*Einstellungen → Über* ist derzeit **ab Werk an**.

**Vor dem Antrag bei F-Droid ausschalten:** F-Droid erlaubt Selbst-Updates nur nach ausdrücklicher
Zustimmung. Dazu den Default in `data/PreferencesStore.kt` (`updateChecksEnabled`) und den
`initial`-Wert in `SettingsScreen.kt` auf `false` setzen, `PRIVACY.md` anpassen und die Funktion im
Antrag erwähnen.

Google Play verbietet Selbst-Updates. Das App-Bundle dafür mit `./gradlew bundlePlay` bauen, nicht
mit `bundleRelease`: Der Build-Typ `play` hat weder die Funktion noch die Berechtigung
`REQUEST_INSTALL_PACKAGES`.

## Einmalig: Antrag bei F-Droid

1. https://gitlab.com/fdroid/fdroiddata forken, Branch `merlin.android` anlegen.
2. Die Datei unten als `metadata/merlin.android.yml` speichern. `commit` ist der volle Hash des Tags
   (`git rev-parse v1.0^{commit}`), `AllowedAPKSigningKeys` der SHA-256-Fingerabdruck oben in
   Kleinbuchstaben ohne Doppelpunkte.
3. Die Pipeline im Fork abwarten, dann Merge-Request mit dem Template „App inclusion“ öffnen.

```yaml
Categories:
  - Internet
  - Reading
License: AGPL-3.0-or-later
AuthorName: Dexxes
SourceCode: https://github.com/Dexxes/merlin-android
IssueTracker: https://github.com/Dexxes/merlin-android/issues
Changelog: https://github.com/Dexxes/merlin-android/blob/HEAD/CHANGELOG.md

AutoName: Merlin

RepoType: git
Repo: https://github.com/Dexxes/merlin-android.git
Binaries: https://github.com/Dexxes/merlin-android/releases/download/v%v/merlin-%v.apk

Builds:
  - versionName: '1.0'
    versionCode: 1
    commit: <voller Commit-Hash von v1.0>
    subdir: app
    gradle:
      - yes

AllowedAPKSigningKeys: <sha256-fingerabdruck>

AutoUpdateMode: Version
UpdateCheckMode: Tags ^v[0-9.]+$
CurrentVersion: '1.0'
CurrentVersionCode: 1
```

## Was den Build reproduzierbar hält

- Baseline-Profile und PNG-Crunching sind im Release-Build abgeschaltet.
- Kein Dependency-Metadaten-Block in der APK.
- Der Release-Workflow baut mit JDK 21 wie der F-Droid-Buildserver.
- Immer aus einem sauberen Git-Checkout des Tags bauen: Der Commit-Hash steht in der APK.

<p align="center"><img src="docs/icon.png" alt="App-Symbol von Outline Splitter" width="120"></p>

<h1 align="center">Outline Splitter</h1>

<p align="center"><b>PDF-Dateien nach ihrer Gliederung (Lesezeichen) aufteilen – auf Android</b><br>
komplett offline · keine Internetberechtigung · Oberfläche in 11 Sprachen</p>

<p align="center">
<a href="LICENSE"><img alt="Lizenz" src="https://img.shields.io/badge/Lizenz-Apache--2.0-blue"></a>
<img alt="Android" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
<a href="../../releases/latest"><img alt="Version" src="https://img.shields.io/badge/Version-4.0-brightgreen"></a>
<img alt="Offline" src="https://img.shields.io/badge/Internet-nicht%20n%C3%B6tig-lightgrey">
</p>

<p align="center"><a href="README.md">English</a> · <b>Deutsch</b> · <a href="README.fr.md">Français</a> · <a href="README.ru.md">Русский</a> · <a href="README.zh.md">中文</a> · <a href="README.hi.md">हिन्दी</a></p>

---

Outline Splitter schneidet ein PDF entlang seiner Gliederung in mehrere PDFs – also entlang der Lesezeichen, die ein
PDF-Reader im Inhaltsverzeichnis anzeigt. Du bekommst eine Datei je Kapitel, je Abschnitt oder nur für die Punkte, die
du auswählst. Alles läuft auf deinem Handy; die App hat keine Internetberechtigung und sendet nichts irgendwohin.

Besonders ist, dass **nichts verloren geht**. Anmerkungen (auch eigene Daten anderer Apps), Formularfelder, die
Gliederung selbst, Links, Anhänge, Ebenen, Metadaten, Sprache und Seitenbeschriftungen werden in jeden Teil übernommen.
Links, die in ein anderes Kapitel zeigen, verweisen auf die passende Teildatei, und Verweise auf Seiten, die nicht in
einer Datei enthalten sind, werden entfernt – deshalb sind die Teile zusammen kaum größer als das Original.

<table align="center">
<tr>
<td align="center"><img src="docs/screenshots/de/1_language.png" width="230"><br><sub>Erster Start: Sprache wählen</sub></td>
<td align="center"><img src="docs/screenshots/de/2_start.png" width="230"><br><sub>Ganzes PDF nach Ebene aufteilen</sub></td>
<td align="center"><img src="docs/screenshots/de/3_select.png" width="230"><br><sub>Punkte aus der Gliederung wählen</sub></td>
</tr>
<tr>
<td align="center"><img src="docs/screenshots/de/4_running.png" width="230"><br><sub>Fortschritt, vergangene und restliche Zeit</sub></td>
<td align="center"><img src="docs/screenshots/de/5_finished.png" width="230"><br><sub>Ergebnis</sub></td>
<td align="center"><img src="docs/screenshots/de/6_settings.png" width="230"><br><sub>Einstellungen: Sprachliste</sub></td>
</tr>
</table>

## Installation

1. Lade `Outline-Splitter-4.0.apk` aus dem [neuesten Release](../../releases/latest) herunter.
2. Öffne die Datei auf deinem Handy. Beim ersten Mal fragt Android, ob du Apps aus deinem Browser oder Dateimanager
   installieren darfst.
3. Optional – Download prüfen: Die APK ist mit einem selbst erzeugten Schlüssel signiert. Der SHA-256-Fingerabdruck
   seines Zertifikats lautet

   ```
   472a034d882ed494b3a5081a9159f8f5443c66e5a0c8816157fb7b5c3b8dc27b
   ```

   (`apksigner verify --print-certs Outline-Splitter-4.0.apk`). Die Prüfsumme der Datei steht in `SHA256SUMS.txt`.

Voraussetzung: Android 8.0 oder neuer. App-Kennung: `io.github.outlinesplitter`.

## So geht es

1. **PDFs wählen** – „Datei“, „Mehrere“ oder „Ordner“. Jede weitere Auswahl ergänzt die Liste.
2. **Wählen, was passieren soll** –
   * „Ganzes PDF aufteilen“: eine Gliederungsebene wählen. Ebene 1 teilt an den obersten Punkten (z. B. Kapitel),
     Ebene 2 teilt zusätzlich in deren Unterpunkte auf usw.
   * „Punkte auswählen“: Die Gliederung des PDFs wird vollständig aufgeklappt angezeigt. Hake einen oder mehrere Punkte
     an; jeder wird samt Unterpunkten exportiert – als eine Datei je Punkt oder alle in einer Datei („In eine Datei
     zusammenfassen“).
3. **Optional: Ausgabe festlegen** – einen dauerhaften Standard-Ausgabeordner festlegen oder leer lassen; dann landen
   die Teile neben der jeweiligen Quelldatei. „Unterordner je PDF“ legt für die Teile jedes PDFs einen eigenen Ordner an.
4. **„Jetzt aufteilen“** tippen. Seiten vor dem ersten Gliederungspunkt werden als „000 Vorspann“ gespeichert.
   Vorhandene Dateien werden nie überschrieben – stattdessen wird „ (2)“ angehängt.

## Funktionen

* **Nach Ebene aufteilen** oder **Punkte auswählen** – siehe oben.
* **Eingabe** – einzelne Datei, Mehrfachauswahl oder ein ganzer Ordner.
* **Ausgabe** – Standard-Ausgabeordner oder der Ordner der jeweiligen Eingabedatei, auf Wunsch ein Unterordner je PDF.
* **Fortschritt** – Prozent, vergangene Zeit und geschätzte Restzeit, in der App und in der Benachrichtigung.
* **Hintergrundbetrieb** – läuft in einem Vordergrunddienst mit Benachrichtigung und Abbrechen-Knopf (innerhalb von
  Androids 6-Stunden-Grenze für diesen Diensttyp).
* Knöpfe **Zurücksetzen** und **Beenden**.
* **11 Sprachen** – Englisch (Standard), Deutsch, Mandarin (vereinfacht), Hindi, Spanisch, Französisch, Hocharabisch,
  Bengalisch, Portugiesisch, Russisch und Urdu. Beim ersten Start erscheint ein Sprachbildschirm; später lässt sich die
  Sprache unter ⋮ → „Einstellungen …“ ändern (die Liste ist standardmäßig eingeklappt). Arabisch und Urdu werden von
  rechts nach links angezeigt.
* **Debug-Protokoll** – ein ausführliches .txt-Protokoll je Nutzung, auf Englisch. In den ersten 24 Stunden nach der
  Installation aktiv, danach nur in der ersten Minute nach jedem Start (einstellbar von 0 Minuten bis „dauerhaft“); lässt
  sich sofort einschalten. Ansehen, Teilen oder Speichern über das ⋮-Menü. Das Protokoll enthält Dateinamen, Schritte,
  Zeiten, Gerätemodell und Fehler – keine PDF-Inhalte – und verlässt das Gerät nur, wenn du es teilst.

## Berechtigungen

* **Benachrichtigungen** (Android 13+): Fortschritt bei der Arbeit im Hintergrund – die Verarbeitung funktioniert auch
  ohne.
* **Zugriff auf alle Dateien**: nur nötig, wenn kein Standard-Ausgabeordner festgelegt ist und Dateien über „Datei“ oder
  „Mehrere“ gewählt werden.
* Es gibt **keine Internetberechtigung**.

## Selbst bauen

Voraussetzungen: JDK 17+ (getestet mit 21), Android SDK Platform 35 und Build-Tools 35.0.0.

```bash
echo "sdk.dir=/pfad/zum/android-sdk" > local.properties
./gradlew assembleRelease                                   # unsignierte Release-APK
./gradlew assembleRelease -PsigningDir=/pfad/zu/den/schluesseln   # mit eigenem Schlüssel signiert
```

Der Signaturordner enthält eine Datei `signing.properties`:

```properties
storeFile=release.p12
storePassword=…
keyAlias=…
keyPassword=…
```

Schlüssel und Passwörter sind nicht Teil dieses Repositorys.

## Tests

```bash
./gradlew testDebugUnitTest
```

Enthalten sind Tests der Aufteilung (Ebenen, Auswahl, Links zwischen den Teilen, Formularfelder, Name des Vorspanns je
Sprache), ein kompletter Durchlauf der Steuerung und Bildschirmfotos aller Ansichten in allen 11 Sprachen
(`app/build/screens/<Sprache>/`; die Bilder in `docs/` stammen von dort). Das Test-PDF ist synthetisch und lässt sich mit
`python3 tools/make_test_pdf.py` neu erzeugen (benötigt `reportlab`). Wenn Maven Central den Robolectric-Download
drosselt, setze `ROBOLECTRIC_REPO=https://maven-central.storage-download.googleapis.com/maven2`.

## Übersetzungen

Alle Texte stehen in `tools/strings/*.py` – ein Eintrag je Text mit allen 11 Sprachen nebeneinander. Nach dem Bearbeiten

```bash
python3 tools/gen_strings.py app/src/main/res
```

ausführen; das schreibt alle `values*/strings.xml` neu und prüft, dass alle Sprachen dieselben Platzhalter verwenden.

## Projektstruktur

```
variant.properties        Einstellungen der Ausgabe: App-Kennung, Name, Standardsprache, Sprachbildschirm beim ersten Start
app/src/main/java/io/github/outlinesplitter/
  Outline.kt              Gliederung lesen (alle Ebenen), Seitenbereiche, Aufteilungsplan
  PartWriter.kt           einen Teil schreiben: Seiten behalten, Verweise bereinigen, verlustfrei verkleinern
  PdfOutlineSplitter.kt   Verarbeitung eines PDFs (Plan, Dateinamen, Fortschritt)
  SplitController.kt      Zustand, Modus, Auswahl, Restzeit, Durchlauf über alle Eingaben
  SplitService.kt         Vordergrunddienst, Benachrichtigungen
  Storage.kt              Datei-/Ordnerauswahl, Ausgabeziele
  DebugLog.kt             Debug-Protokoll (Zeitfenster, manueller Modus, Absturzberichte)
  AppLanguage.kt, Txt.kt  Sprache der Oberfläche, übersetzte Texte außerhalb der Oberfläche
  ui/                     Bildschirme, Einstellungen, Sprachauswahl
tools/                    Texte und Generator, Generator für das Test-PDF
app/src/test/             Tests
```

## Software von Dritten

[PDFBox-Android](https://github.com/TomRoush/PdfBox-Android) (Apache License 2.0), AndroidX / Jetpack Compose
(Apache License 2.0).

## Lizenz

[Apache License 2.0](LICENSE)

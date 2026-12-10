<p align="center"><img src="docs/icon.png" alt="Outline Splitter app icon" width="120"></p>

<h1 align="center">Outline Splitter</h1>

<p align="center"><b>Split PDF files by their outline (bookmarks) on Android</b><br>
fully offline · no internet permission · 11 interface languages</p>

<p align="center">
<a href="LICENSE"><img alt="License" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
<img alt="Android" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
<a href="../../releases/latest"><img alt="Version" src="https://img.shields.io/badge/Version-4.0-brightgreen"></a>
<img alt="Offline" src="https://img.shields.io/badge/Internet-not%20needed-lightgrey">
</p>

<p align="center"><b>English</b> · <a href="README.de.md">Deutsch</a> · <a href="README.fr.md">Français</a> · <a href="README.ru.md">Русский</a> · <a href="README.zh.md">中文</a> · <a href="README.hi.md">हिन्दी</a></p>

---

Outline Splitter cuts a PDF into several PDFs along its outline – the bookmarks you see in the table of contents of a
PDF reader. You get one file per chapter, per section, or only for the entries you pick. Everything happens on your
phone; the app has no internet permission and never sends anything anywhere.

What makes it different is that **nothing gets lost**. Annotations (including custom data written by other apps), form
fields, the outline itself, links, attachments, layers, metadata, language and page labels are carried over into every
part. Links that point into another chapter are redirected to the matching part file, and references to pages that are
not part of a file are cut – so the parts together are hardly larger than the original.

<table align="center">
<tr>
<td align="center"><img src="docs/screenshots/en/1_language.png" width="230"><br><sub>First start: choose the language</sub></td>
<td align="center"><img src="docs/screenshots/en/2_start.png" width="230"><br><sub>Split a whole PDF by level</sub></td>
<td align="center"><img src="docs/screenshots/en/3_select.png" width="230"><br><sub>Pick entries from the outline</sub></td>
</tr>
<tr>
<td align="center"><img src="docs/screenshots/en/4_running.png" width="230"><br><sub>Progress, elapsed and remaining time</sub></td>
<td align="center"><img src="docs/screenshots/en/5_finished.png" width="230"><br><sub>Result</sub></td>
<td align="center"><img src="docs/screenshots/en/6_settings.png" width="230"><br><sub>Settings: language list</sub></td>
</tr>
</table>

## Install

1. Download `Outline-Splitter-4.0.apk` from the [latest release](../../releases/latest).
2. Open the file on your phone. The first time, Android asks you to allow installing apps from your browser or file
   manager.
3. Optional – verify the download: the APK is signed with a self-made key. The SHA-256 fingerprint of its certificate is

   ```
   472a034d882ed494b3a5081a9159f8f5443c66e5a0c8816157fb7b5c3b8dc27b
   ```

   (`apksigner verify --print-certs Outline-Splitter-4.0.apk`). The file checksum is in `SHA256SUMS.txt`.

Requires Android 8.0 or newer. Application ID: `io.github.outlinesplitter`.

## How to use

1. **Choose the PDFs** – “File”, “Several” or “Folder”. Every further selection adds to the list.
2. **Choose what should happen** –
   * “Split whole PDF”: pick an outline level. Level 1 splits at the top entries (e.g. chapters), level 2 also splits
     them into their sub-entries, and so on.
   * “Select entries”: the outline of the PDF is shown fully expanded. Tick one or more entries; each is exported
     together with its sub-entries – as one file per entry, or all in one file (“Combine into one file”).
3. **Optional: choose the output** – set a permanent default output folder, or leave it unset and the parts are saved
   next to each source file. “Subfolder per PDF” puts each PDF’s parts into a folder of its own.
4. Tap **“Split now”**. Pages before the first outline entry are saved as “000 Front matter”. Existing files are never
   overwritten – “ (2)” is appended instead.

## Features

* **Split by level** or **select entries** – see above.
* **Input** – single file, multiple selection or a whole folder.
* **Output** – default output folder or the folder of each input file, optionally one subfolder per PDF.
* **Progress** – percentage, elapsed time and estimated remaining time, in the app and in the notification.
* **Background work** – runs in a foreground service with a notification and a cancel button (within Android’s
  6-hour limit for this service type).
* **Reset** and **Exit** buttons.
* **11 languages** – English (default), German, Mandarin Chinese (simplified), Hindi, Spanish, French, Modern Standard
  Arabic, Bengali, Portuguese, Russian and Urdu. A language screen appears on first start; later the language can be
  changed under ⋮ → “Settings …” (the list is collapsed by default). Arabic and Urdu are shown right-to-left.
* **Debug log** – a detailed .txt log per use, in English. Active for the first 24 hours after installation, afterwards
  only during the first minute after each start (adjustable from 0 minutes to “always”); can be enabled instantly.
  View, share or save it via the ⋮ menu. The log contains file names, steps, timings, device model and errors – no PDF
  content – and never leaves the device unless you share it.

## Permissions

* **Notifications** (Android 13+): progress while working in the background – processing also works without.
* **All files access**: only needed when no default output folder is set and files are picked via “File” or “Several”.
* There is **no internet permission**.

## Building

Requirements: JDK 17+ (tested with 21), Android SDK Platform 35 and Build-Tools 35.0.0.

```bash
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew assembleRelease                                   # unsigned release APK
./gradlew assembleRelease -PsigningDir=/path/to/keys        # signed with your own key
```

The signing folder contains a `signing.properties` file:

```properties
storeFile=release.p12
storePassword=…
keyAlias=…
keyPassword=…
```

Keys and passwords are not part of this repository.

## Tests

```bash
./gradlew testDebugUnitTest
```

Engine tests (levels, selection, links between parts, form fields, front-matter name per language), a full run of the
controller, and screenshots of all screens in all 11 languages (`app/build/screens/<language>/`; the images in `docs/`
come from there). The test PDF is synthetic and can be regenerated with `python3 tools/make_test_pdf.py` (requires
`reportlab`). If Maven Central throttles the Robolectric download, set
`ROBOLECTRIC_REPO=https://maven-central.storage-download.googleapis.com/maven2`.

## Translations

All texts live in `tools/strings/*.py` – one entry per text with all 11 languages side by side. After editing run

```bash
python3 tools/gen_strings.py app/src/main/res
```

which rewrites every `values*/strings.xml` and checks that all languages use the same placeholders.

## Project structure

```
variant.properties        edition settings: application ID, name, default language, language screen on first start
app/src/main/java/io/github/outlinesplitter/
  Outline.kt              read the outline (all levels), page ranges, split plan
  PartWriter.kt           write one part: keep its pages, clean up references, shrink losslessly
  PdfOutlineSplitter.kt   processing of one PDF (plan, file names, progress)
  SplitController.kt      state, mode, selection, remaining time, run over all inputs
  SplitService.kt         foreground service, notifications
  Storage.kt              file/folder selection, output targets
  DebugLog.kt             debug log (time windows, manual mode, crash reports)
  AppLanguage.kt, Txt.kt  UI language, translated texts outside the UI
  ui/                     screens, settings, language picker
tools/                    texts and generator, test PDF generator
app/src/test/             tests
```

## Third-party software

[PDFBox-Android](https://github.com/TomRoush/PdfBox-Android) (Apache License 2.0), AndroidX / Jetpack Compose
(Apache License 2.0).

## License

[Apache License 2.0](LICENSE)

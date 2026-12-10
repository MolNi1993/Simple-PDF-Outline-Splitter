<p align="center"><img src="docs/icon.png" alt="Icône de l’application Outline Splitter" width="120"></p>

<h1 align="center">Outline Splitter</h1>

<p align="center"><b>Diviser des fichiers PDF selon leurs signets (plan du document) sur Android</b><br>
entièrement hors ligne · aucune autorisation Internet · interface en 11 langues</p>

<p align="center">
<a href="LICENSE"><img alt="Licence" src="https://img.shields.io/badge/Licence-Apache--2.0-blue"></a>
<img alt="Android" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
<a href="../../releases/latest"><img alt="Version" src="https://img.shields.io/badge/Version-4.0-brightgreen"></a>
<img alt="Hors ligne" src="https://img.shields.io/badge/Internet-inutile-lightgrey">
</p>

<p align="center"><a href="README.md">English</a> · <a href="README.de.md">Deutsch</a> · <b>Français</b> · <a href="README.ru.md">Русский</a> · <a href="README.zh.md">中文</a> · <a href="README.hi.md">हिन्दी</a></p>

---

Outline Splitter découpe un PDF en plusieurs PDF le long de ses signets – ceux que l’on voit dans la table des matières
d’un lecteur PDF. Vous obtenez un fichier par chapitre, par section, ou seulement pour les entrées que vous choisissez.
Tout se passe sur votre téléphone : l’application n’a aucune autorisation Internet et n’envoie rien nulle part.

Sa particularité : **rien ne se perd**. Les annotations (y compris les données propres à d’autres applications), les
champs de formulaire, les signets eux-mêmes, les liens, les pièces jointes, les calques, les métadonnées, la langue et
les étiquettes de pages sont repris dans chaque partie. Les liens qui mènent vers un autre chapitre pointent vers le
fichier de partie correspondant, et les références à des pages absentes d’un fichier sont supprimées – ainsi, les
parties réunies sont à peine plus volumineuses que l’original.

<table align="center">
<tr>
<td align="center"><img src="docs/screenshots/fr/1_language.png" width="230"><br><sub>Premier démarrage : choix de la langue</sub></td>
<td align="center"><img src="docs/screenshots/fr/2_start.png" width="230"><br><sub>Diviser tout le PDF par niveau</sub></td>
<td align="center"><img src="docs/screenshots/fr/3_select.png" width="230"><br><sub>Choisir des entrées dans les signets</sub></td>
</tr>
<tr>
<td align="center"><img src="docs/screenshots/fr/4_running.png" width="230"><br><sub>Progression, temps écoulé et restant</sub></td>
<td align="center"><img src="docs/screenshots/fr/5_finished.png" width="230"><br><sub>Résultat</sub></td>
<td align="center"><img src="docs/screenshots/fr/6_settings.png" width="230"><br><sub>Paramètres : liste des langues</sub></td>
</tr>
</table>

## Installation

1. Téléchargez `Outline-Splitter-4.0.apk` depuis la [dernière version publiée](../../releases/latest).
2. Ouvrez le fichier sur votre téléphone. La première fois, Android vous demande d’autoriser l’installation
   d’applications depuis votre navigateur ou votre gestionnaire de fichiers.
3. Facultatif – vérifier le téléchargement : l’APK est signé avec une clé créée par l’auteur. L’empreinte SHA-256 de son
   certificat est

   ```
   472a034d882ed494b3a5081a9159f8f5443c66e5a0c8816157fb7b5c3b8dc27b
   ```

   (`apksigner verify --print-certs Outline-Splitter-4.0.apk`). La somme de contrôle du fichier figure dans
   `SHA256SUMS.txt`.

Nécessite Android 8.0 ou plus récent. Identifiant de l’application : `io.github.outlinesplitter`.

## Utilisation

1. **Choisir les PDF** – « Fichier », « Plusieurs » ou « Dossier ». Chaque nouvelle sélection s’ajoute à la liste.
2. **Choisir ce qui doit se passer** –
   * « Diviser tout le PDF » : choisissez un niveau de signets. Le niveau 1 divise aux entrées principales (p. ex. les
     chapitres), le niveau 2 divise en plus selon leurs sous-entrées, etc.
   * « Choisir des entrées » : les signets du PDF s’affichent entièrement dépliés. Cochez une ou plusieurs entrées ;
     chacune est exportée avec ses sous-entrées – un fichier par entrée, ou tout dans un seul fichier (« Regrouper dans
     un fichier »).
3. **Facultatif : choisir la sortie** – définissez un dossier de sortie par défaut permanent, ou laissez-le vide : les
   parties sont alors enregistrées à côté de chaque fichier source. « Sous-dossier par PDF » place les parties de chaque
   PDF dans un dossier à part.
4. Appuyez sur **« Diviser maintenant »**. Les pages situées avant la première entrée sont enregistrées sous
   « 000 Pages liminaires ». Les fichiers existants ne sont jamais écrasés – « (2) » est ajouté à la place.

## Fonctions

* **Diviser par niveau** ou **choisir des entrées** – voir ci-dessus.
* **Entrée** – un fichier, une sélection multiple ou un dossier entier.
* **Sortie** – dossier de sortie par défaut ou dossier de chaque fichier d’entrée, avec au choix un sous-dossier par PDF.
* **Progression** – pourcentage, temps écoulé et temps restant estimé, dans l’application et dans la notification.
* **Travail en arrière-plan** – s’exécute dans un service au premier plan, avec notification et bouton d’annulation (dans
  la limite de 6 heures d’Android pour ce type de service).
* Boutons **Réinitialiser** et **Quitter**.
* **11 langues** – anglais (par défaut), allemand, mandarin (simplifié), hindi, espagnol, français, arabe standard
  moderne, bengali, portugais, russe et ourdou. Un écran de choix de la langue s’affiche au premier démarrage ; plus
  tard, la langue se change sous ⋮ → « Paramètres … » (la liste est repliée par défaut). L’arabe et l’ourdou
  s’affichent de droite à gauche.
* **Journal de débogage** – un journal .txt détaillé par utilisation, en anglais. Actif pendant les 24 premières heures
  après l’installation, ensuite seulement pendant la première minute après chaque démarrage (réglable de 0 minute à
  « toujours ») ; peut être activé immédiatement. À consulter, partager ou enregistrer via le menu ⋮. Le journal contient
  des noms de fichiers, des étapes, des durées, le modèle de l’appareil et des erreurs – aucun contenu de PDF – et ne
  quitte l’appareil que si vous le partagez.

## Autorisations

* **Notifications** (Android 13+) : progression pendant le travail en arrière-plan – le traitement fonctionne aussi sans.
* **Accès à tous les fichiers** : nécessaire seulement si aucun dossier de sortie par défaut n’est défini et que les
  fichiers sont choisis via « Fichier » ou « Plusieurs ».
* Il n’y a **aucune autorisation Internet**.

## Compiler soi-même

Prérequis : JDK 17+ (testé avec 21), Android SDK Platform 35 et Build-Tools 35.0.0.

```bash
echo "sdk.dir=/chemin/vers/android-sdk" > local.properties
./gradlew assembleRelease                                   # APK de release non signé
./gradlew assembleRelease -PsigningDir=/chemin/vers/les/cles   # signé avec votre propre clé
```

Le dossier de signature contient un fichier `signing.properties` :

```properties
storeFile=release.p12
storePassword=…
keyAlias=…
keyPassword=…
```

Les clés et mots de passe ne font pas partie de ce dépôt.

## Tests

```bash
./gradlew testDebugUnitTest
```

Les tests couvrent la division (niveaux, sélection, liens entre les parties, champs de formulaire, nom des pages
liminaires selon la langue), un déroulement complet du contrôleur et des captures d’écran de toutes les vues dans les
11 langues (`app/build/screens/<langue>/` ; les images de `docs/` en proviennent). Le PDF de test est synthétique et se
régénère avec `python3 tools/make_test_pdf.py` (nécessite `reportlab`). Si Maven Central limite le téléchargement de
Robolectric, définissez `ROBOLECTRIC_REPO=https://maven-central.storage-download.googleapis.com/maven2`.

## Traductions

Tous les textes se trouvent dans `tools/strings/*.py` – une entrée par texte, avec les 11 langues côte à côte. Après
modification, exécutez

```bash
python3 tools/gen_strings.py app/src/main/res
```

ce qui réécrit tous les `values*/strings.xml` et vérifie que toutes les langues utilisent les mêmes marqueurs.

## Structure du projet

```
variant.properties        réglages de l’édition : identifiant, nom, langue par défaut, écran de langue au premier démarrage
app/src/main/java/io/github/outlinesplitter/
  Outline.kt              lecture des signets (tous les niveaux), plages de pages, plan de division
  PartWriter.kt           écriture d’une partie : conserver ses pages, nettoyer les références, réduire sans perte
  PdfOutlineSplitter.kt   traitement d’un PDF (plan, noms de fichiers, progression)
  SplitController.kt      état, mode, sélection, temps restant, exécution sur toutes les entrées
  SplitService.kt         service au premier plan, notifications
  Storage.kt              choix de fichiers/dossiers, destinations de sortie
  DebugLog.kt             journal de débogage (fenêtres de temps, mode manuel, rapports de plantage)
  AppLanguage.kt, Txt.kt  langue de l’interface, textes traduits hors de l’interface
  ui/                     écrans, paramètres, choix de la langue
tools/                    textes et générateur, générateur du PDF de test
app/src/test/             tests
```

## Logiciels tiers

[PDFBox-Android](https://github.com/TomRoush/PdfBox-Android) (Apache License 2.0), AndroidX / Jetpack Compose
(Apache License 2.0).

## Licence

[Apache License 2.0](LICENSE)

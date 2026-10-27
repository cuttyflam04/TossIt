# TossIt : passage de relais (27 octobre 2026)

À coller ou à faire lire au début d'une nouvelle discussion :
« Lis `docs/handoff.md` et `docs/roadmap-de-build.md` avant de commencer. »

## Où on en est

- **Version publiée : 1.3.3** (versionCode 11), en ligne et taguée `v1.3.3`. Commit `a5fb157` sur `main`.
- Testée sur le téléphone de l'utilisateur : « Tout marche ».
- 73 tests unitaires OK, 0 problème dex, signature correcte (empreinte `a22eb340…`).
- Rien n'est en attente de publication.
- RymWithIt est en 0.16 (versionCode 21) sur le même site. C'est un projet à part, avec sa propre discussion.

## Ce que l'app contient (Kotlin/Compose, package `app.tossit`, minSdk 31, cible 37)

- **Random** : un média à la fois. Swipe gauche/droite pour naviguer, haut pour la corbeille, bas pour déplacer (inversable). Annulation par message qu'on peut écarter d'un glissement.
- **Favoris** : grille zoomable et visionneur plein écran. L'ordre se règle : plus récents, plus anciens, au hasard.
- **Slideshow** : diaporama avec transitions (recette partagée dans `slideshow/SlideRecipe.kt`). L'**atelier vidéo** (`export/`) fabrique une MP4 1080×1920 en arrière-plan (service au premier plan) :
  - musique au choix : aucune, composée par l'app (`MusicComposer`), ou un morceau du téléphone avec le passage choisi ;
  - à la fin, une notification soignée et la fenêtre « Ta vidéo est prête ! ».
- **Gestes vidéo** (`media/MediaView.kt`) :
  - double toucher à gauche ou à droite : recul/avance de 5, 10 ou 15 s ;
  - double toucher au centre : favori ;
  - appui long : vitesse ×1,5, ×2 ou ×3, verrouillée en glissant vers le haut (toucher la pastille pour déverrouiller).
- **GIF animés** : décodeur `coil-gif` (`AnimatedImageDecoder`). Pas dans les exports de l'atelier.
- **Vibrations** : dans `SwipeableMedia` (tous les slides) et au favori. Désactivables.
- **Paramètres** (`settings/SettingsScreen.kt`) : 6 sections en cartes (Apparence, Tri et gestes, Vidéos, Favoris et widgets, Mises à jour, À propos). Titres courts. Une description seulement quand c'est indispensable : l'utilisateur trouve vite qu'il y a « trop d'écriture ».
- **Préférences** : `data/Settings.kt` (DataStore). Les réglages de lecture passent à tous les écrans par `LocalUiPrefs` (fourni dans `MainActivity`).
- **Widgets** : photo au hasard et favori au hasard, voilés par un flou. Le voile revient après 5, 10 ou 30 s (alarme exacte).
- **Mise à jour intégrée** (`update/`) : vérification tous les 3 jours, plus un bouton « Vérifier ». Elle télécharge l'APK, vérifie le SHA-256 et l'installe avec PackageInstaller.

## Méthode de travail (à respecter)

- Parler en **français simple**, comme à un débutant, avec des listes à cocher pour les vérifications.
- **Valider sur le téléphone avant de publier.** Ne rien publier (site, GitHub…) sans accord.
- Garder l'app **légère** : pas de bibliothèque si on peut s'en passer (exemple : emojis plutôt qu'une lib d'icônes).
- Skills : ponytail (le plus simple), chrisbanes pour Compose, superpowers pour les nouvelles fonctions.
- Ne jamais faire de capture d'écran des photos perso de l'utilisateur. Ne jamais tester une action destructive sur ses vraies photos.
- Pseudo **SS Monarch**, label **Aracho Dommum**.

## Outils et pièges

- **Build** : skill gradle-run (`create`, puis `run --workflow <id> --scope targeted --question "..." -- gradlew.bat -p <projet> <tâches>`).
  - Lancer `:app:assembleRelease` et `:app:testDebugUnitTest` **séparément**. Ensemble, le PC manque de mémoire et le processus de test meurt (« Unable to connect to the child process »).
  - Un build complet prend 4 à 12 minutes.
- **Modifier les fichiers** : petits scripts Python dans `E:\FDM\AI Projects\Claude\outils\`, lancés avec `C:\Program Files\Python314\python.exe`.
  - Jamais `Set-Content` de PowerShell (accents cassés, BOM ajouté).
  - Le hook « garde-disque-c » bloque les commandes Bash qui mentionnent C: : utiliser Read, ou PowerShell.
- **Apostrophes dans strings.xml** : les échapper (`\'`), sinon le build casse.
- **Installer sur le téléphone** (Galaxy A15, `R58X60WQ0RN`) : adb est dans `E:\Softwares\android-sdk\platform-tools\adb.exe`. Lancer chaque étape séparément :
  1. `adb push -Z app-release.apk /data/local/tmp/t.apk` (en Bash, préfixer `MSYS_NO_PATHCONV=1`) ;
  2. `adb shell pm install -r /data/local/tmp/t.apk` ;
  3. `adb shell cmd package compile -m speed -f app.tossit`.

  Jamais `adb install`. Si le téléphone n'est pas branché : envoyer l'APK directement. Les appareils `192.168.197.x` sont des machines virtuelles : ne rien y installer.
- **Vérifier une version avant publication** :
  - `aapt2 dump badging` (version) ;
  - `apksigner verify --print-certs` (empreinte `a22eb340…`) ;
  - `python -I "E:\FDM\AI Projects\Claude\Projects\RymWithIt\tools\check_dex_access.py" app.apk` (doit donner 0 problème) ;
  - nombre de tests, lu dans les XML de `app/build/test-results`.
- **Signature** : coffre `E:\FDM\AI Projects\Claude\signing\aracho-dommum.jks`, alias `tossit`. Le mot de passe est dans `signing.properties` : ne jamais l'afficher, le copier ou le committer.

## Publier une version

1. Monter `versionCode` et `versionName` dans `app/build.gradle.kts`.
2. Construire, vérifier, puis faire valider sur le téléphone.
3. Copier l'APK dans `E:\FDM\AI Projects\Claude\fdroid\repo\app.tossit_<versionCode>.apk`.
4. Écrire les nouveautés FR/EN dans `fdroid\tossit-notes.json`. Elles s'affichent dans la mise à jour intégrée.
5. Mettre la version dans le pied de page de `site/tossit/index.html`.
6. Commit, puis lancer `fdroid\publier.ps1 -Deployer` (Cloudflare Pages, projet `aracho-dommum`, limite de 25 Mo par fichier).
7. Supprimer `.wrangler` et `wrangler.jsonc` s'ils apparaissent.
8. Vérifier `https://aracho-dommum.pages.dev/tossit-version.json`, puis tagger `vX.Y.Z`.

## Pistes pour la suite (rien n'est décidé)

- L'utilisateur trouvait encore les Paramètres trop bavards. Ils ont été allégés en 1.3.3 : lui demander si c'est assez.
- Fichier non suivi `.impeccable/review/` à la racine : à regarder ou à ignorer.
- Le détail de tout le parcours est dans `docs/roadmap-de-build.md`.

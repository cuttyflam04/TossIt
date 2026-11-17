# TossIt : passage de relais (17 novembre 2026)

À coller ou à faire lire au début d'une nouvelle discussion :
« Lis `docs/handoff.md` et `docs/roadmap-de-build.md` avant de commencer. »

## Où on en est

- **Version publiée : 1.3.3** (versionCode 11), taguée `v1.3.3`.
- **1.4 en cours, rien de publié** ; tout est commité en local sur `main` (rien n'est poussé).
  Plan des lots : `docs/superpowers/plans/2026-11-16-tossit-1.4-lots.md`.
  - Lots A+B (gestes vidéo) : faits, validés sur le téléphone.
  - Lot C (rognage façon Samsung qui remplace l'original, Annuler) : fait, validé, revue indépendante corrigée.
  - Lot D (détection automatique de zones) : **abandonné** après étude chiffrée (`docs/etude-detection-zones-2026-11-17.md`).
  - Lot E (onglet **Galerie**) : E1 Photos, E2 Albums + Récents, E3 sélection multiple, E3b Corbeille, E4 recherche.
    E1 à E3b validés sur le téléphone ; E4 (recherche) et les corrections de la revue finale **à faire essayer**
    (APK construit et vérifié, pas encore installé : téléphone déconnecté).
- 133 tests unitaires OK, contrôle R8 (`check_dex_access.py`) = 0 problème, signature `a22eb340…`.

## Reste à faire pour la 1.4
1. Installer et faire essayer : recherche (loupe à côté de Photos | Albums) et corrections de la revue
   (Retour en sélection, visionneur qui ne saute plus, sélection « Tout » rapide, déplacer une sélection = une seule
   autorisation).
2. Monter versionCode/versionName (1.4.0), notes FR/EN, publier (voir « Publier une version »), tag `v1.4.0`.
3. Petits défauts reportés (revues) : message « original resté à la corbeille » ; GPS non recopié dans un JPEG
   rogné ; OutOfMemory possible sur photos géantes au rognage ; bouton ↺ parfois visible ; date perdue au rognage
   sans « accès à tous les fichiers » ; miniatures système : pas d'annulation, clé de cache sans date de
   modification, un peu floues à 2 colonnes ; « Aujourd'hui » figé après minuit tant que la liste ne change pas ;
   sélection perdue à la rotation ; pas de route TalkBack vers la sélection ; nom `.trashed-…` lu par TalkBack.

## Consignes de l'utilisateur (à respecter)

- Parler en **français simple**, comme à un débutant, avec des listes à cocher pour les vérifications.
- **UI jolie et cohérente, toujours** : icônes dessinées `TossItIcons` (grille 24, trait 2 arrondi), jamais d'emoji
  sur les écrans de médias, mêmes composants partout (ZoomableGrid, MediaThumbnail, ActionsBar, SwipeableSnackbar),
  peu de texte (il trouve vite qu'il y a « trop d'écriture »).
- **Valider sur le téléphone avant de publier.** Ne rien publier (site, GitHub…) sans accord.
- Garder l'app **légère** : pas de bibliothèque si on peut s'en passer.
- Skills : ponytail (le plus simple), chrisbanes pour Compose, superpowers pour les nouvelles fonctions.
- Ne jamais faire de capture d'écran de ses photos perso ; ne jamais tester une action destructive sur ses vraies
  photos : images de test dans `Pictures/TossItTest` et `Download/TossItTest` (fabriquées par
  `E:\FDM\AI Projects\Claude\outils\tossit_crop_images.py`).
- Ne pas piloter le téléphone « à l'aveugle » : un glissement mal placé peut jeter une vraie photo.
- Pseudo **SS Monarch**, label **Aracho Dommum**.

## Ce que l'app contient (Kotlin/Compose, package `app.tossit`, minSdk 31, cible 37)

- **Galerie** (`gallery/`, onglet en premier) : Photos (tout par jour/mois, 2 à 8 colonnes), Albums (Récents =
  ajoutés récemment, Corbeille Android, dossiers masquables/épinglables), visionneur façon Random, sélection
  multiple (appui long + glisser), recherche (nom, dossier, date ; sans accents ; mois FR/EN).
  Miniatures des grilles = miniatures système (`ContentResolver.loadThumbnail`, `media/MediaRequest.kt`).
- **Random**, **Favoris**, **Slideshow** + atelier vidéo, **widgets**, **mise à jour intégrée** : voir l'historique.
- **Gestes vidéo** (`media/VideoGestures.kt`, machine à états testée) : appui long ×2 + cercle de verrou,
  double toucher ±5 s cumulés, tenu = ±1 s en continu, centre = pause, barre fine en immersif.
- **Rognage** (`crop/`) : éditeur façon Samsung ; l'original part à la corbeille, la version rognée prend son nom,
  son format et sa date ; Annuler.

## Outils et pièges

- **Disque C: plein et protégé** (hook « garde-disque-c ») : rien n'écrit sur C:, même la mémoire de Claude.
  Outils et fichiers temporaires dans `E:\FDM\AI Projects\Claude\outils\`. Ne pas mettre de chemin `C:` dans un
  fichier écrit (le hook le bloque) : le reconstruire depuis l'environnement.
- **Build** : skill gradle-run ; `:app:testDebugUnitTest` et `:app:assembleRelease` **séparément** (mémoire).
- **Téléphone** (Galaxy A15, débogage **sans fil**) : `adb pair <ip>:<port jumelage> <code>`, puis
  `adb connect <ip>:<port>` avec le port affiché **en haut de l'écran « Débogage sans fil »** (la découverte mDNS ne
  marche pas sur ce PC ; un balayage de ports trouve un mauvais port). Le demander à l'utilisateur.
  Installation : `push -Z`, `pm install -r`, `rm`, `cmd package compile -m speed -f app.tossit`. Jamais `adb install`.
  Si « not enough space » : le stockage du téléphone est plein, lui demander de faire de la place.
- **Vérifier une version** : `aapt2 dump badging`, `apksigner verify --print-certs` (`a22eb340…`),
  `python -I "E:\FDM\AI Projects\Claude\Projects\RymWithIt\tools\check_dex_access.py" app.apk` (0 problème).
- **Signature** : coffre `E:\FDM\AI Projects\Claude\signing\aracho-dommum.jks`, alias `tossit` ; mot de passe dans
  `signing.properties`, jamais affiché ni commité.
- **Apostrophes dans strings.xml** : échapper (`\'`). Vérifier les doublons de noms avant d'ajouter une chaîne.

## Publier une version

1. Monter `versionCode` et `versionName` dans `app/build.gradle.kts`.
2. Construire, vérifier, puis faire valider sur le téléphone.
3. Copier l'APK dans `E:\FDM\AI Projects\Claude\fdroid\repo\app.tossit_<versionCode>.apk`.
4. Écrire les nouveautés FR/EN dans `fdroid\tossit-notes.json`.
5. Mettre la version dans le pied de page de `site/tossit/index.html`.
6. Commit, puis `fdroid\publier.ps1 -Deployer` (Cloudflare Pages, projet `aracho-dommum`, 25 Mo max par fichier).
7. Supprimer `.wrangler` et `wrangler.jsonc` s'ils apparaissent.
8. Vérifier `https://aracho-dommum.pages.dev/tossit-version.json`, puis tagger `vX.Y.Z`.

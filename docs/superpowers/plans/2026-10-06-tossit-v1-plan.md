# TossIt V1 : plan de développement

> **Pour les agents :** SOUS-SKILL REQUIS : utiliser superpowers:subagent-driven-development ou superpowers:executing-plans pour exécuter ce plan tâche par tâche. Les étapes utilisent des cases à cocher (`- [ ]`). Ponytail est actif sur tout le code (niveau full).

**Objectif :** construire la V1 de TossIt, une galerie Android qui permet de trier ses médias par swipes au hasard et de les redécouvrir (favoris, diaporama), avec rognage des photos.

**Architecture :**
- une seule activité Compose ;
- deux modules de logique : `MediaRepository`, seul à parler à MediaStore, et `ShuffleDeck`, en Kotlin pur et testé ;
- des écrans avec chacun un ViewModel ;
- les opérations protégées de MediaStore (déplacer, corbeille, favori) passent par des `PendingIntent` lancés via un unique `MediaRequestLauncher`. Grâce à `MANAGE_MEDIA`, ils s'exécutent sans fenêtre.

**Pile technique :** Kotlin, Jetpack Compose (Material 3), Coil 3 (+ coil-video), Media3 ExoPlayer, DataStore Preferences, JUnit 4.

**Spec :** `docs/2026-10-06-tossit-design.md`. La lire avant chaque tâche.

## Contraintes globales

- Racine du projet : `E:\FDM\AI Projects\Claude\Projects\TossIt\`. **Rien sur C:**. `GRADLE_USER_HOME` doit pointer vers `E:\FDM\AI Projects\Claude\outils\gradle-home`.
- Package : `app.tossit`. Un seul module Gradle : `app`.
- `minSdk = 31`, `targetSdk = 37`, `compileSdk = 37` (valeurs du projet Android Studio ; le téléphone est sous Android 16).
- Dépendances autorisées : **uniquement** Compose/Material 3 (BOM), `activity-compose`, `lifecycle-viewmodel-compose`, Coil 3 (`coil-compose`, `coil-video`), Media3 (`media3-exoplayer`, `media3-ui`), `datastore-preferences` et JUnit 4. Toujours la dernière version stable, déclarée dans `gradle/libs.versions.toml`. **Interdits** : Hilt, Room, Retrofit, toute bibliothèque de rognage ou de navigation.
- Permissions : `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO` et `MANAGE_MEDIA`. **Jamais** `MANAGE_EXTERNAL_STORAGE`.
- Thème clair : fond `#FFFFFF`, accent `#FF6A00`. Thème sombre : fond `#000000`, accent `#8B5CF6`. Pas de couleur dynamique. Teintes provisoires, à affiner à la tâche 9.
- Nouveau dossier : toujours `RELATIVE_PATH = "Pictures/<nom>/"`. MediaStore y accepte les images comme les vidéos.
- Rognage : enregistrer une **copie** `<nom>_crop.jpg` dans le même `RELATIVE_PATH`, en JPEG qualité 95. Jamais d'écrasement de l'original.
- Textes de l'interface en français.
- Tous les essais sur appareil se font **uniquement** sur le dossier `Pictures/TossIt-Test/`, rempli de médias factices, jamais sur les vraies photos.
- Commandes (PowerShell, à la racine) :
  - tests : `.\gradlew.bat :app:testDebugUnitTest`
  - installation : `.\gradlew.bat installDebug`

## Points de vigilance (Review Focus)

1. **Photos pivotées par EXIF** (portrait pris au téléphone) : le cadre de rognage affiché doit découper la même zone dans le fichier brut. Test `mapCropRect` (tâche 8).
2. **Média supprimé ailleurs alors qu'il est affiché** : on passe au suivant sans plantage. Test `remove_current_advances` (tâche 2).
3. **« Annuler » après avoir déjà swipé le média suivant** : le média restauré revient à sa position d'origine dans le paquet. Test `reinsert_restores_index` (tâche 2).
4. **Nom de nouveau dossier vide, contenant `/`, ou déjà existant** : erreur dans le champ, aucune création. Tests `validateFolderName` (tâche 5).
5. **Swipes enchaînés très vite pendant qu'une animation ou un déplacement est en cours** : les gestes sont ignorés jusqu'à la fin de l'opération. Vérification sur appareil (tâche 4).

---

## Prérequis (à faire par l'utilisateur, une seule fois)

- [ ] Installer Android Studio, avec le SDK placé dans `E:\Softwares\Android Studio\android-sdk` (fait). Définir `ANDROID_HOME` vers ce dossier (fait). Définir la variable d'environnement `GRADLE_USER_HOME=E:\FDM\AI Projects\Claude\outils\gradle-home`.
- [ ] Dans Android Studio : New Project → *Empty Activity* (Compose). Nom `TossIt`, package `app.tossit`, emplacement `E:\FDM\AI Projects\Claude\Projects\TossIt`, Minimum SDK API 31, langage Kotlin, build Kotlin DSL.
- [ ] Sur le téléphone : activer les Options développeur, puis le Débogage USB. Brancher le téléphone. `adb devices` doit lister l'appareil.
- [ ] Créer `Pictures/TossIt-Test/` sur le téléphone et y copier une vingtaine de photos et vidéos factices, dont au moins une photo prise en portrait.
- [ ] Copier la spec dans `docs/`, puis exécuter `git init`, et faire le premier commit.

## Structure des fichiers

```
app/src/main/java/app/tossit/
  MainActivity.kt          activité + MediaRequestLauncher + thème
  ui/Theme.kt              deux palettes
  ui/AppScaffold.kt        4 onglets + icône réglages + navigation (état)
  ui/PermissionScreen.kt
  data/MediaItem.kt        data class MediaItem, Folder
  data/MediaRepository.kt  lecture, déplacement, corbeille, favori, observation
  data/MediaRequestLauncher.kt
  data/Settings.kt         DataStore : réglages + état du paquet
  deck/ShuffleDeck.kt      logique pure
  random/RandomScreen.kt   + RandomViewModel.kt, SwipeableMedia.kt, FolderSheet.kt
  media/MediaView.kt       image (Coil) ou vidéo (ExoPlayer), réutilisé partout
  media/ActionsBar.kt      partager, rogner, infos, favori
  favorites/FavoritesScreen.kt
  slideshow/SlideshowConfig.kt, SlideshowScreen.kt
  crop/CropMath.kt, CropScreen.kt
  settings/SettingsScreen.kt
app/src/test/java/app/tossit/
  ShuffleDeckTest.kt, FolderNameTest.kt, SlideshowConfigTest.kt, CropMathTest.kt
```

---

### Tâche 1 : squelette, thème, onglets, permissions

**Fichiers :** modifier `app/build.gradle.kts`, `gradle/libs.versions.toml` et `AndroidManifest.xml`. Créer `MainActivity.kt`, `ui/Theme.kt`, `ui/AppScaffold.kt` et `ui/PermissionScreen.kt`.

**Interfaces :**
- Produit :
  - `TossItTheme(dark: Boolean, content: @Composable () -> Unit)` ;
  - `enum class Tab { RANDOM, FAVORITES, SLIDESHOW, COLLAGE }` ;
  - `AppScaffold(onOpenSettings: () -> Unit, content: @Composable (Tab) -> Unit)` ;
  - `PermissionScreen(onGranted: () -> Unit)`.

- [ ] **Étape 1 :** ajouter les dépendances autorisées au catalogue et à `app/build.gradle.kts`. Garder `minSdk 31` et `targetSdk/compileSdk 37` tels que créés par Android Studio. Déclarer les trois permissions dans le manifeste.
- [ ] **Étape 2 :** `Theme.kt`. Deux `ColorScheme` construits avec les couleurs des Contraintes globales : `primary` = accent, `background` et `surface` = fond, `onBackground` = noir sur clair et blanc sur sombre. Pas de `dynamicColor`.
- [ ] **Étape 3 :** `AppScaffold`. Une `NavigationBar` à 4 items, Collage `enabled = false` avec le libellé « Bientôt ». Une `TopAppBar` avec l'icône ⚙️. L'onglet courant est stocké dans un `rememberSaveable`.
- [ ] **Étape 4 :** `PermissionScreen`.
  - Demander d'abord `READ_MEDIA_IMAGES` + `READ_MEDIA_VIDEO` via `RequestMultiplePermissions`.
  - Ensuite, si `!MediaStore.canManageMedia(context)`, lancer `Intent(Settings.ACTION_REQUEST_MANAGE_MEDIA, "package:app.tossit".toUri())`.
  - Si la lecture est refusée : texte explicatif et bouton vers `ACTION_APPLICATION_DETAILS_SETTINGS`.
  - Si `MANAGE_MEDIA` est refusée : continuer quand même, et `AppScaffold` affiche le bandeau « Sans la gestion des médias, Android demandera une confirmation à chaque action. »
- [ ] **Étape 5 :** compiler et installer : `.\gradlew.bat installDebug`. Résultat attendu : `BUILD SUCCESSFUL`.
- [ ] **Étape 6 : vérification sur appareil.**
  - Premier lancement : les deux permissions sont demandées.
  - Les 4 onglets sont visibles, Collage est grisé.
  - Le thème suit le mode sombre du téléphone.
- [ ] **Étape 7 :** `git commit -am "feat: squelette, thème bicolore, onglets, permissions"`

### Tâche 2 : ShuffleDeck (logique pure) et sa persistance

**Fichiers :** créer `deck/ShuffleDeck.kt`, `data/Settings.kt` et `test/ShuffleDeckTest.kt`.

**Interfaces :**
- Produit :
  ```kotlin
  class ShuffleDeck(order: List<Long>, position: Int = 0) {
      val order: List<Long>; val position: Int
      fun current(): Long?            // null si paquet vide ou épuisé
      fun next(); fun previous()      // previous borné à 0
      fun remove(id: Long): Int       // retourne l'index qu'avait l'id, -1 si absent
      fun reinsert(id: Long, index: Int)
      fun insertNew(ids: Collection<Long>, random: Random)  // seulement dans [position+1, fin]
      val isExhausted: Boolean        // position >= order.size
      companion object { fun shuffled(ids: Collection<Long>, random: Random): ShuffleDeck }
  }
  ```
- `Settings.kt` produit :
  - `class SettingsStore(context)` avec des `Flow` et des setters pour :
    - `theme` (SYSTEM/LIGHT/DARK) ;
    - `swipeThreshold` (0.15/0.25/0.35, défaut 0.25) ;
    - `invertGestures` (défaut false) ;
    - `videoSoundOn` (défaut false) ;
    - `undoSeconds` (3/5/10, défaut 5) ;
    - `selectedFolders: Set<String>` (des `RELATIVE_PATH`) ;
    - `recentFolders: List<String>` (5 maximum) ;
    - `slideshowConfig` (tâche 7) ;
  - `deckState: Flow<ShuffleDeck?>` et `saveDeck(deck)`, l'ordre étant stocké en chaîne d'identifiants séparés par des virgules, avec la position.

- [ ] **Étape 1 : écrire les tests qui échouent.** Tous utilisent `Random(42)` et des identifiants `1L..10L`.
  - `shuffled_contains_all_once` : `order.sorted() == (1L..10L).toList()`.
  - `next_walks_without_repeat` : 10 appels à `current()` puis `next()` donnent 10 identifiants distincts, puis `isExhausted`.
  - `remove_current_advances` : `remove(current)` ; le nouveau `current()` est l'ancien suivant, et `position` est inchangée.
  - `remove_before_position_shifts` : retirer un id d'index inférieur à `position` décrémente `position`.
  - `reinsert_restores_index` : `val i = remove(x); next(); reinsert(x, i)` ; `order.indexOf(x) == i`.
  - `insertNew_only_in_unseen` : à la position 5, `insertNew([11, 12])` ; les index de 11 et 12 sont strictement supérieurs à 5, et `order.take(6)` est inchangé.
  - `previous_at_zero_stays`.
- [ ] **Étape 2 :** lancer `.\gradlew.bat :app:testDebugUnitTest`. Attendu : ÉCHEC (classe introuvable).
- [ ] **Étape 3 :** implémenter `ShuffleDeck`, avec `order` interne en `MutableList`, puis `SettingsStore`.
- [ ] **Étape 4 :** relancer les tests. Attendu : tous PASSENT.
- [ ] **Étape 5 :** `git commit -am "feat: ShuffleDeck + SettingsStore"`

### Tâche 3 : MediaRepository (lecture) et Random en affichage seul

**Fichiers :** créer `data/MediaItem.kt`, `data/MediaRepository.kt`, `media/MediaView.kt`, `random/RandomViewModel.kt` et `random/RandomScreen.kt`.

**Interfaces :**
- Consomme : `ShuffleDeck` et `SettingsStore` (tâche 2).
- Produit :
  ```kotlin
  data class MediaItem(val id: Long, val uri: Uri, val isVideo: Boolean, val name: String,
                       val relativePath: String, val dateTaken: Long, val size: Long,
                       val width: Int, val height: Int, val isFavorite: Boolean)
  data class Folder(val relativePath: String, val name: String, val count: Int)
  class MediaRepository(context) {
      suspend fun folders(): List<Folder>
      suspend fun media(folders: Set<String>, images: Boolean = true, videos: Boolean = true): List<MediaItem>
      suspend fun item(id: Long): MediaItem?          // null si disparu
      suspend fun favorites(): List<MediaItem>
      val changes: Flow<Unit>                          // ContentObserver, debounce 500 ms
  }
  @Composable fun MediaView(item: MediaItem, soundOn: Boolean, modifier: Modifier)
  ```

- [ ] **Étape 1 :** `MediaRepository`.
  - Requêtes sur `MediaStore.Files.getContentUri(VOLUME_EXTERNAL)` avec `MEDIA_TYPE IN (IMAGE, VIDEO)`.
  - `folders()` regroupe par `RELATIVE_PATH`.
  - `favorites()` utilise `QUERY_ARG_MATCH_FAVORITE = MATCH_ONLY`.
  - Les éléments à la corbeille sont exclus par défaut.
  - `changes` passe par un `callbackFlow` qui enregistre un `ContentObserver`.
- [ ] **Étape 2 :** `MediaView`.
  - Image : `AsyncImage` (Coil) en `ContentScale.Fit`.
  - Vidéo : un **seul** `ExoPlayer` par écran, conservé dans `remember`, affiché par `PlayerView` dans un `AndroidView`. Lecture automatique, `repeatMode = REPEAT_MODE_ONE`, volume 0 sauf si `soundOn`. Un toucher inverse le son.
  - Erreur de lecture : miniature (Coil + `VideoFrameDecoder`) et icône ⚠.
- [ ] **Étape 3 :** `RandomViewModel`.
  - Au démarrage : relire le paquet depuis `SettingsStore`. S'il est absent, ou si la sélection de dossiers a changé : `ShuffleDeck.shuffled(media(selected).map { it.id })`.
  - Sur `changes` : retirer les identifiants disparus et `insertNew` ceux qui sont nouveaux.
  - Sauvegarder le paquet après chaque changement.
  - Si `item(current)` vaut null : `remove` puis réessayer.
- [ ] **Étape 4 :** `RandomScreen`.
  - En haut : un `LazyRow` de `FilterChip`, avec « Tout » et « Aucun ».
  - Au centre : `MediaView` du média courant.
  - Swipe gauche ou droite : `next` ou `previous`. Version provisoire avec `detectHorizontalDragGestures`, remplacée à la tâche 4.
  - Paquet épuisé ou vide : écran « Tout vu ! » avec les boutons « Remélanger » et « Changer de dossiers ».
- [ ] **Étape 5 :** `.\gradlew.bat installDebug`, puis **vérification sur appareil** avec seulement `TossIt-Test` sélectionné :
  - tous les médias défilent sans répétition ;
  - les vidéos tournent en boucle, sans le son ;
  - après avoir quitté puis relancé l'app, on reprend au même média ;
  - une photo ajoutée dans le dossier depuis l'appareil photo apparaît plus loin dans le paquet.
- [ ] **Étape 6 :** `git commit -am "feat: lecture MediaStore et Random en affichage"`

### Tâche 4 : gestes, corbeille et Annuler

**Fichiers :** créer `data/MediaRequestLauncher.kt` et `random/SwipeableMedia.kt`. Modifier `MediaRepository.kt`, `RandomViewModel.kt`, `RandomScreen.kt` et `MainActivity.kt`.

**Interfaces :**
- Consomme : `MediaRepository` et `ShuffleDeck`.
- Produit :
  ```kotlin
  class MediaRequestLauncher(activity: ComponentActivity) {   // registerForActivityResult(StartIntentSenderForResult)
      suspend fun run(pi: PendingIntent): Boolean            // true si RESULT_OK
  }
  // dans MediaRepository :
  fun trashRequest(items: List<MediaItem>, trashed: Boolean): PendingIntent   // MediaStore.createTrashRequest
  fun favoriteRequest(items: List<MediaItem>, fav: Boolean): PendingIntent    // createFavoriteRequest
  fun writeRequest(items: List<MediaItem>): PendingIntent                     // createWriteRequest
  enum class SwipeAction { NEXT, PREVIOUS, MOVE, TRASH }
  @Composable fun SwipeableMedia(threshold: Float, inverted: Boolean, enabled: Boolean,
                                 onAction: (SwipeAction) -> Unit, onDoubleTap: () -> Unit,
                                 content: @Composable () -> Unit)
  ```

- [ ] **Étape 1 :** `MediaRequestLauncher`. Il s'enregistre dans `MainActivity.onCreate`, avant `setContent`, et met en file une requête à la fois via un `CompletableDeferred`. Avec `MANAGE_MEDIA`, la requête aboutit sans interface. Sans elle, Android affiche sa fenêtre.
- [ ] **Étape 2 :** `SwipeableMedia`.
  - Le décalage est un `Animatable<Offset>`. Il est **lu dans `Modifier.graphicsLayer { }`**, jamais pendant la composition (voir le skill chrisbanes sur la lecture des gestes). La rotation suit le décalage horizontal, avec un maximum de ±8°.
  - Au relâchement : axe dominant, puis comparaison avec `threshold × hauteur ou largeur`. En dessous du seuil, retour élastique avec `spring()` ; au-dessus, on émet l'action.
  - Haut = `MOVE` et bas = `TRASH`, inversés si `inverted`.
  - Si `enabled = false`, tous les gestes sont ignorés (Review Focus n°5).
  - Double-tap : `onDoubleTap`.
- [ ] **Étape 3 : `TRASH` dans le ViewModel.**
  - `busy = true` ;
  - animation de sortie vers le bas, 250 ms ;
  - `launcher.run(trashRequest([item], true))` ;
  - en cas de succès : `val i = deck.remove(id)`, puis Snackbar « Mis à la corbeille » avec l'action « Annuler », pendant `undoSeconds` ;
  - « Annuler » : `trashRequest([item], false)` puis `deck.reinsert(id, i)` ;
  - en cas d'échec : retour élastique et Snackbar « Impossible de supprimer » ;
  - `busy = false`.
- [ ] **Étape 4 :** remplacer le swipe provisoire de la tâche 3 par `SwipeableMedia`.
- [ ] **Étape 5 : vérification sur appareil** (`TossIt-Test` uniquement) :
  - swipe vers le bas, aucune fenêtre système, le média disparaît ;
  - il apparaît dans la corbeille de Google Photos ou de Files ;
  - « Annuler » le restaure au même endroit du paquet ;
  - un swipe court revient en place ;
  - cinq swipes enchaînés très vite donnent exactement un seul média traité par geste, sans plantage.
- [ ] **Étape 6 :** `git commit -am "feat: gestes, corbeille système et annulation"`

### Tâche 5 : déplacement vers un dossier

**Fichiers :** créer `random/FolderSheet.kt` et `test/FolderNameTest.kt`. Modifier `MediaRepository.kt` et `RandomViewModel.kt`.

**Interfaces :**
- Consomme : `writeRequest` et `MediaRequestLauncher.run` (tâche 4), `recentFolders` (tâche 2).
- Produit :
  ```kotlin
  fun validateFolderName(name: String, existing: Set<String>): String?   // null = OK, sinon message d'erreur
  suspend fun MediaRepository.move(item: MediaItem, relativePath: String): Boolean
  @Composable fun FolderSheet(folders: List<Folder>, recent: List<String>,
                              onPick: (String) -> Unit, onDismiss: () -> Unit)
  ```

- [ ] **Étape 1 : écrire les tests qui échouent** (dans `FolderNameTest`, avec `existing = setOf("Vacances")`) :
  - `""` et `"   "` donnent « Nom vide » ;
  - `"a/b"` donne « Caractère / interdit » ;
  - `"vacances"` donne « Ce dossier existe déjà » (comparaison insensible à la casse) ;
  - `"Plage 2026"` donne `null`.
- [ ] **Étape 2 :** lancer les tests. Attendu : ÉCHEC.
- [ ] **Étape 3 :** implémenter `validateFolderName` (après `trim`), puis `move`.
  - `move` : `launcher.run(writeRequest([item]))`, puis `contentResolver.update(item.uri, ContentValues { RELATIVE_PATH = relativePath })`.
  - Retourne `false` sur exception ou sur un nombre de lignes modifiées nul.
  - Aucune copie suivie d'un effacement.
- [ ] **Étape 4 :** lancer les tests. Attendu : SUCCÈS.
- [ ] **Étape 5 :** `FolderSheet`, un `ModalBottomSheet` contenant :
  - en tête, « + Nouveau dossier », qui ouvre un champ texte avec l'erreur de `validateFolderName` affichée en `supportingText` et produit `"Pictures/<nom>/"` ;
  - ensuite les dossiers de `recent` ;
  - puis tous les autres, triés par nom ;
  - le dossier actuel du média est exclu.
- [ ] **Étape 6 : `MOVE` dans le ViewModel.**
  - Le geste ouvre la feuille, et le média reste soulevé, décalé de 15 % vers le haut.
  - Si on ferme sans choisir : retour élastique.
  - Si on choisit : animation d'envol (translation vers le haut, échelle de 1 à 0,3, alpha de 1 à 0, 300 ms) en parallèle de `move`.
  - En cas de succès : `deck.remove(id)` et ajout du dossier en tête de `recentFolders`.
  - En cas d'échec : animation inverse et Snackbar « Déplacement impossible ».
- [ ] **Étape 7 : vérification sur appareil.**
  - Déplacer vers un dossier existant, puis vers un nouveau dossier `TossIt-Test2`. Les deux sont visibles dans Google Photos et dans le gestionnaire de fichiers, à `Pictures/TossIt-Test2/`.
  - Un nom invalide affiche son erreur.
  - Le dossier utilisé remonte en tête de liste.
- [ ] **Étape 8 :** `git commit -am "feat: déplacement par swipe vers un dossier"`

### Tâche 6 : favoris, barre d'actions, partage, infos

**Fichiers :** créer `media/ActionsBar.kt` et `favorites/FavoritesScreen.kt`. Modifier `RandomScreen.kt` et `RandomViewModel.kt`.

**Interfaces :**
- Consomme : `favoriteRequest`, `favorites()`, `MediaView`.
- Produit :
  - `ActionsBar(item, onShare, onCrop, onInfo, onToggleFavorite)`, où `onCrop` est caché si `item.isVideo` ;
  - `FavoritesScreen(onOpen: (MediaItem) -> Unit)` ;
  - `FullscreenViewer(items: List<MediaItem>, start: Int)`, qui gère le swipe gauche ou droite **seulement** et ne contient pas `SwipeableMedia`.

- [ ] **Étape 1 :** favori. Le double-tap ou l'icône lance `launcher.run(favoriteRequest([item], !item.isFavorite))`, puis un cœur animé (échelle de 0 à 1,2 à 1, puis fondu, 600 ms).
- [ ] **Étape 2 :** partage. `Intent.ACTION_SEND` avec `EXTRA_STREAM = item.uri`, le type `image/*` ou `video/*`, `FLAG_GRANT_READ_URI_PERMISSION`, et `Intent.createChooser`.
- [ ] **Étape 3 :** infos. Un `ModalBottomSheet` affiche le nom, la date (formatée selon la locale), la taille (en Mo, une décimale), les dimensions et le dossier.
- [ ] **Étape 4 :** `FavoritesScreen`. Un `LazyVerticalGrid(GridCells.Adaptive(110.dp))` de miniatures Coil, rafraîchi sur `changes`. Un toucher ouvre `FullscreenViewer` avec `ActionsBar`. État vide : « Aucun favori. Double-tape un média dans Random. »
- [ ] **Étape 5 : vérification sur appareil.**
  - Un double-tap ajoute le média aux Favoris, et il est aussi marqué favori dans Google Photos.
  - Le partage vers WhatsApp fonctionne.
  - Les infos sont correctes.
  - Dans Favoris, swiper vers le haut ou le bas ne fait rien.
- [ ] **Étape 6 :** `git commit -am "feat: favoris natifs, partage, infos"`

### Tâche 7 : Slideshow

**Fichiers :** créer `slideshow/SlideshowConfig.kt`, `slideshow/SlideshowScreen.kt` et `test/SlideshowConfigTest.kt`. Modifier `Settings.kt`.

**Interfaces :**
- Consomme : `media()`, `favorites()`, `MediaView`, `SettingsStore`.
- Produit :
  ```kotlin
  enum class SlideSource { FOLDERS, FAVORITES }; enum class SlideType { PHOTOS, VIDEOS, BOTH }
  sealed interface SlideLength { data class Count(val n: Int) : SlideLength
      data class Minutes(val m: Int) : SlideLength; data object Loop : SlideLength }
  data class SlideshowConfig(val source: SlideSource = FOLDERS, val type: SlideType = BOTH,
      val shuffle: Boolean = true, val photoSeconds: Int = 5, val videoMaxSeconds: Int? = null,
      val length: SlideLength = SlideLength.Loop, val fade: Boolean = true)
  fun buildSequence(items: List<MediaItem>, cfg: SlideshowConfig, random: Random): List<MediaItem>
  ```

- [ ] **Étape 1 : écrire les tests qui échouent**, avec 6 éléments (3 photos, 3 vidéos, `dateTaken` de 1 à 6) :
  - `type_photos_filters` : seulement les 3 photos ;
  - `chronological_sorted` : avec `shuffle = false`, tri par `dateTaken` croissant ;
  - `count_truncates` : `Count(2)` donne 2 éléments ;
  - `count_larger_than_items` : `Count(10)` donne les 6 éléments, sans duplication.
- [ ] **Étape 2 :** lancer les tests. Attendu : ÉCHEC.
- [ ] **Étape 3 :** implémenter `buildSequence`. `Minutes` et `Loop` ne tronquent pas : c'est le lecteur qui gère.
- [ ] **Étape 4 :** lancer les tests. Attendu : SUCCÈS.
- [ ] **Étape 5 :** `SlideshowScreen`.
  - Formulaire des réglages, avec durées par photo 3, 5, 10 ou 20 s. Réglages persistés en JSON simple via `SettingsStore`, sans bibliothèque de sérialisation (`org.json` d'Android suffit).
  - « Lancer » passe en plein écran, avec `FLAG_KEEP_SCREEN_ON` et les barres système masquées.
  - Photo : attente de `photoSeconds`. Vidéo : fin de la lecture, ou `videoMaxSeconds`.
  - `Crossfade` si `fade`.
  - `Minutes` : arrêt à l'échéance. `Loop` : retour au début avec un nouveau mélange si `shuffle`.
  - Un toucher met en pause et affiche précédent, pause, suivant et quitter.
- [ ] **Étape 6 : vérification sur appareil.**
  - Favoris + photos + 3 s : seuls les favoris défilent toutes les 3 s.
  - Une vidéo coupée à 5 s s'arrête bien à 5 s.
  - L'écran ne se met pas en veille.
- [ ] **Étape 7 :** `git commit -am "feat: slideshow configurable"`

### Tâche 8 : rognage des photos

**Fichiers :** créer `crop/CropMath.kt`, `crop/CropScreen.kt` et `test/CropMathTest.kt`.

**Interfaces :**
- Consomme : `ActionsBar.onCrop` (tâche 6).
- Produit :
  ```kotlin
  // rect en fraction [0..1] de l'image AFFICHÉE (après rotation EXIF) ; renvoie un rect en pixels du fichier BRUT
  fun mapCropRect(left: Float, top: Float, right: Float, bottom: Float,
                  rotationDegrees: Int, rawWidth: Int, rawHeight: Int): IntArray   // [l, t, r, b]
  fun lockAspect(rect: FloatArray, ratio: Float?, imageAspect: Float): FloatArray   // ratio null = libre
  @Composable fun CropScreen(item: MediaItem, onDone: () -> Unit)
  ```
  `IntArray` plutôt que `android.graphics.Rect` : les tests JVM n'ont pas de vraie classe `Rect`. L'appelant construit le `Rect`.

- [ ] **Étape 1 : écrire les tests qui échouent** sur une image brute de 4000 × 3000 :
  - `rotation0_identity` : `(0, 0, 0.5, 0.5)` donne `[0, 0, 2000, 1500]` ;
  - `rotation90` (Review Focus n°1) : l'image affichée fait 3000 × 4000, et le quart haut-gauche affiché `(0, 0, 0.5, 0.5)` donne `[0, 1500, 2000, 3000]` en coordonnées brutes ;
  - `rotation180` : `(0, 0, 0.5, 0.5)` donne `[2000, 1500, 4000, 3000]` ;
  - `rotation270` : `(0, 0, 0.5, 0.5)` donne `[2000, 0, 4000, 1500]` ;
  - `lockAspect_square` : avec un ratio de 1 sur une image 4:3, le rect obtenu a des côtés égaux en pixels affichés.
- [ ] **Étape 2 :** lancer les tests. Attendu : ÉCHEC.
- [ ] **Étape 3 :** implémenter `CropMath`, avec `mapCropRect` qui retourne `IntArray`.
- [ ] **Étape 4 :** lancer les tests. Attendu : SUCCÈS.
- [ ] **Étape 5 :** `CropScreen`.
  - Affichage de l'image avec Coil.
  - Le cadre est un état `FloatArray` en fractions. Les poignées des 4 coins sont glissables, ainsi que l'intérieur du cadre. Le dessin passe par `drawBehind`.
  - Choix des proportions : Libre, 1:1, 4:3 ou 16:9.
  - « Enregistrer une copie » :
    1. lire la rotation avec `android.media.ExifInterface(inputStream)` ;
    2. calculer `mapCropRect` ;
    3. décoder la région avec `BitmapRegionDecoder.newInstance(inputStream)` ;
    4. tourner le bitmap avec `Matrix.postRotate` ;
    5. insérer dans MediaStore avec `IS_PENDING = 1` et le `RELATIVE_PATH` du média, nom `<nom>_crop.jpg` ;
    6. compresser en JPEG 95 ;
    7. passer `IS_PENDING = 0`.
  
  Ajouter le commentaire `// ponytail: région décodée en pleine résolution ; inSampleSize si une région dépasse ~50 Mpx`.
  - En cas d'erreur : supprimer l'entrée en attente et afficher « Rognage impossible ».
- [ ] **Étape 6 : vérification sur appareil.**
  - Rogner une photo **portrait** en 1:1 : la copie montre exactement la zone choisie, dans le bon sens.
  - L'original est intact.
  - La copie apparaît dans le même dossier.
- [ ] **Étape 7 :** `git commit -am "feat: rognage des photos en copie"`

### Tâche 8b : grilles zoomables (Favoris, Random en grille)

*Ajoutée le 2026-10-06 après la tâche 8, à la demande de l'utilisateur (spec 4.1, 4.2 et 4.6).*

**Fichiers :** créer `ui/ZoomableGrid.kt`. Modifier `deck/ShuffleDeck.kt`, `test/ShuffleDeckTest.kt`, `data/Settings.kt`, `random/RandomViewModel.kt`, `random/RandomScreen.kt` et `favorites/FavoritesScreen.kt`.

**Interfaces :**
- Consomme : `ShuffleDeck`, `SettingsStore`, `MediaView`, `SwipeableMedia`.
- Produit :
  ```kotlin
  // ShuffleDeck : déplace un id pas encore vu (index >= position) à `position` ; sans effet s'il est déjà vu ou absent.
  fun bringToFront(id: Long)
  // SettingsStore (clé = "random", "favorites", "folders") :
  fun gridColumns(key: String): Flow<Int>          // défaut 4
  suspend fun setGridColumns(key: String, columns: Int)
  val randomGridMode: Flow<Boolean>                // défaut false
  suspend fun setRandomGridMode(value: Boolean)
  // Pincer : zoom > 1,25 retire une colonne, < 0,8 en ajoute une, borné à [2, 6].
  @Composable fun ZoomableGrid(columns: Int, onColumnsChange: (Int) -> Unit,
                               modifier: Modifier = Modifier, content: LazyGridScope.() -> Unit)
  // RandomViewModel : RandomUiState gagne gridMode, gridColumns et upcoming: List<MediaItem> (paquet à partir de position)
  fun setGridMode(on: Boolean); fun setGridColumns(n: Int); fun openFromGrid(id: Long)
  ```

- [ ] **Étape 1 : tests qui échouent** dans `ShuffleDeckTest`, avec `Random(42)` et `1L..10L` :
  - `bringToFront_moves_to_position` : à la position 3, `bringToFront(order[7])` ; `current()` vaut cet id, `order.take(3)` est inchangé, et l'ordre relatif des autres non vus est conservé.
  - `bringToFront_seen_is_noop` : à la position 3, `bringToFront(order[1])` ne change ni `order` ni `position`.
- [ ] **Étape 2 :** lancer les tests. Attendu : ÉCHEC (`bringToFront` introuvable).
- [ ] **Étape 3 :** implémenter `bringToFront`, puis lancer les tests. Attendu : SUCCÈS.
- [ ] **Étape 4 :** `ZoomableGrid`, un `LazyVerticalGrid(GridCells.Fixed(columns))` avec un `pointerInput` qui suit le zoom (`detectTransformGestures`) et appelle `onColumnsChange` une fois par seuil franchi.
- [ ] **Étape 5 :** Favoris passe à `ZoomableGrid`, avec la clé `"favorites"`.
- [ ] **Étape 6 : Random.**
  - Le ViewModel garde une table `id → MediaItem` des médias sélectionnés, mise à jour avec le paquet, et publie `upcoming`.
  - En haut, le bouton ▦ / ▢ appelle `setGridMode`. En grille : `ZoomableGrid` (clé `"random"`) des miniatures de `upcoming`.
  - Un toucher appelle `openFromGrid(id)` : `bringToFront`, puis le plein écran, puis sauvegarde du paquet.
- [ ] **Étape 7 : vérification sur appareil.**
  - Pincer dans Favoris et dans Random fait passer de 4 à 5, 6, puis à 3 et 2 colonnes. La taille est retenue après relance.
  - La grille de Random montre d'abord le média courant, puis la suite du paquet.
  - Toucher la 10e miniature l'ouvre en plein écran ; revenir en grille montre que les 9 précédentes sont toujours là, juste après.
  - Le mode grille ou plein écran est retenu après relance.

### Tâche 8c : grilles de dossiers (choix des dossiers de Random, déplacement)

*Ajoutée le 2026-10-06 (spec 4.1 et 4.6).*

**Fichiers :** créer `ui/FolderTile.kt` et `random/FolderSelector.kt`. Modifier `data/MediaItem.kt`, `data/MediaRepository.kt`, `random/FolderSheet.kt` et `random/RandomScreen.kt`.

**Interfaces :**
- Consomme : `ZoomableGrid` et `gridColumns("folders")` (tâche 8b), `validateFolderName` (tâche 5).
- Produit :
  ```kotlin
  data class Folder(val relativePath: String, val name: String, val count: Int, val cover: MediaItem)  // cover = dateTaken max
  @Composable fun FolderTile(folder: Folder, checked: Boolean?, onClick: () -> Unit, modifier: Modifier = Modifier)
      // miniature carrée (Coil, VideoFrameDecoder si vidéo), nom, nombre ; checked null = pas de coche
  @Composable fun FolderSelector(folders: List<Folder>, selected: Set<String>, columns: Int, onColumnsChange: (Int) -> Unit,
                                 onToggle: (String) -> Unit, onSelectAll: () -> Unit, onSelectNone: () -> Unit, onDone: () -> Unit)
  // FolderSheet garde sa signature et gagne columns + onColumnsChange ; ModalBottomSheet déplié (skipPartiallyExpanded).
  ```

- [ ] **Étape 1 :** `folders()` renseigne `cover` avec le média le plus récent de chaque dossier.
- [ ] **Étape 2 :** `FolderTile`.
- [ ] **Étape 3 :** `FolderSelector`, en plein écran avec `BackHandler` vers `onDone`. La rangée de puces de Random est remplacée par le bouton « 📁 Dossiers (n) », où n est le nombre de dossiers sélectionnés.
- [ ] **Étape 4 :** `FolderSheet` en grille.
  - Première case « + Nouveau dossier » : elle ouvre le champ texte existant, avec `validateFolderName` inchangé.
  - Ensuite, les récents (sous-titre « Récents »), puis les autres (« Tous les dossiers »), avec `GridItemSpan(maxLineSpan)` pour les titres.
  - Les récents qui ne sont pas encore dans `folders` (dossier tout juste créé et vidé) sont ignorés.
- [ ] **Étape 5 :** lancer les tests. Attendu : tous PASSENT (aucune régression de `FolderNameTest`).
- [ ] **Étape 6 : vérification sur appareil.**
  - « 📁 Dossiers » ouvre la grille, avec une miniature récente par dossier. Cocher ou décocher, « Tout », « Aucun » et « OK » mettent à jour le paquet.
  - Un swipe vers le haut ouvre la grille de déplacement : « + Nouveau dossier » en tête, puis les récents, puis le reste, sans le dossier actuel. Fermer remet le média en place, et le déplacement fonctionne comme à la tâche 5.
  - Pincer fonctionne dans les deux grilles.

### Tâche 9 : paramètres et finitions

**Fichiers :** créer `settings/SettingsScreen.kt`. Modifier `MainActivity.kt`, `ui/Theme.kt` et les écrans concernés.

**Interfaces :**
- Consomme : tous les réglages de `SettingsStore` et `RandomViewModel.reshuffle()`.

- [ ] **Étape 1 :** `SettingsScreen` reprend la liste de la spec (section 4.5) :
  - thème (Système, Clair, Sombre) ;
  - sensibilité des swipes (Faible 0.35, Normale 0.25, Forte 0.15) ;
  - inversion des gestes ;
  - « Remélanger le paquet », avec un dialogue de confirmation ;
  - son des vidéos par défaut ;
  - durée d'Annuler (3, 5 ou 10 s) ;
  - **navigation** (ajoutée le 2026-10-06) : `enum class NavMode { SWIPE, EDGE_TAP }`, via `SettingsStore.navMode` (défaut `SWIPE`).
    - Random : en `EDGE_TAP`, `SwipeableMedia` ignore le glissement horizontal ; un toucher dans le tiers gauche donne `PREVIOUS`, dans le tiers droit `NEXT`. Haut et bas restent des swipes.
    - Diaporama : en `SWIPE`, un glissement horizontal fait précédent ou suivant ; en `EDGE_TAP`, les tiers gauche et droit font précédent ou suivant. Dans les deux modes, un toucher au centre met en pause.
  
  Chaque réglage est appliqué immédiatement. La taille des grilles n'est pas un réglage : elle se change en pinçant (tâche 8b).
- [ ] **Étape 2 :** brancher le thème choisi sur `TossItTheme` dans `MainActivity`.
- [ ] **Étape 3 : passe design avec le skill impeccable** (critique, puis polissage).
  - Fixer les teintes définitives d'orange et de violet.
  - Vérifier le contraste AA du texte et des icônes sur les deux fonds.
  - Harmoniser les durées et courbes d'animation.
  - Vérifier que chaque cible tactile mesure au moins 48 dp et que les `contentDescription` sont en français.
  - Mettre à jour les valeurs dans `Theme.kt` et dans la spec.
- [ ] **Étape 4 : vérification complète sur appareil**, en rejouant les checklists des tâches 3 à 8c en mode clair puis en mode sombre, avec les gestes inversés au moins une fois et la navigation « Toucher un bord » au moins une fois.
- [ ] **Étape 5 :** compiler la version de sortie : `.\gradlew.bat assembleRelease` (signature debug acceptable pour un usage personnel). Attendu : `BUILD SUCCESSFUL`.
- [ ] **Étape 6 :** `git commit -am "feat: paramètres et finitions V1"`, puis `git tag v1.0`.

### Tâche 9b : fond flouté, mode immersif, filtre de type, anglais

*Ajoutée le 2026-10-06 après la vérification de la tâche 9 (spec 4.5 bis).*

**Fichiers :** créer `res/values-fr/strings.xml` et `res/xml/locales_config.xml`. Modifier `res/values/strings.xml` (anglais par défaut), `AndroidManifest.xml` (`android:localeConfig`), `data/Settings.kt`, `media/MediaView.kt`, `media/MediaRequest.kt`, `media/ActionsBar.kt`, `ui/AppScaffold.kt`, `ui/Icons.kt`, `random/*`, `favorites/FavoritesScreen.kt`, `settings/SettingsScreen.kt`, ainsi que tout fichier qui contient du texte affiché.

**Interfaces :**
- Produit :
  ```kotlin
  enum class MediaFilter { ALL, PHOTOS, VIDEOS }                       // Settings.kt
  val mediaFilter: Flow<MediaFilter>; suspend fun setMediaFilter(f: MediaFilter)
  val immersive: Flow<Boolean> /* défaut true */; suspend fun setImmersive(on: Boolean)
  val LocalChromeHidden: ProvidableCompositionLocal<MutableState<Boolean>>  // AppScaffold masque ses barres et les barres système
  fun mediaRequest(context: Context, item: MediaItem, sizePx: Int? = null): ImageRequest
  // MediaView : paramètre soundOn piloté par l'appelant en immersif ; fond flouté derrière le média
  ```

- [ ] **Étape 1 :** fond flouté dans `MediaView`, pour les photos et les vidéos (fond de `PlayerView` transparent) : même média en `ContentScale.Crop`, petite taille (96 px), `Modifier.blur(32.dp)`, voile noir à 35 %.
- [ ] **Étape 2 :** filtre de type. `RandomViewModel.setFilter`, `media(selected, images = filter != VIDEOS, videos = filter != PHOTOS)` dans le remélange et la synchronisation. Sélecteur `SingleChoiceSegmentedButtonRow` à icônes.
- [ ] **Étape 3 :** mode immersif. En vue d'un seul média et si le réglage est actif : `LocalChromeHidden` vaut vrai, et un toucher au centre l'inverse. Barres système masquées par `WindowInsetsControllerCompat`. Bouton son dans `ActionsBar` pour les vidéos.
- [ ] **Étape 4 :** traduction. Tous les textes affichés passent par `stringResource` ; les messages des ViewModel deviennent des `@StringRes Int`. Ajout de `locales_config.xml` (en, fr) et d'un réglage Langue via `LocaleManager` (masqué sous Android 13).
- [ ] **Étape 5 :** `.\gradlew.bat :app:testDebugUnitTest :app:assembleRelease`. Attendu : tests au vert, `BUILD SUCCESSFUL`.
- [ ] **Étape 6 : vérification sur appareil.**
  - Une photo horizontale et une vidéo horizontale ont un fond flouté, sans bande blanche ni noire.
  - Le filtre Photos ne montre que des photos, Vidéos que des vidéos ; le paquet est remélangé à chaque changement.
  - En immersif, la vue d'un seul média occupe tout l'écran ; un toucher au centre fait réapparaître ou disparaître les commandes. Le réglage désactivé rétablit l'affichage habituel.
  - Langue English : tous les écrans passent en anglais. Système : l'app suit le téléphone.



# TossIt : spécification V1

*Date : 2026-10-06. Emplacement prévu : `E:\FDM\AI Projects\Claude\Projects\TossIt\docs\`*

## 1. Intention

TossIt est une galerie Android à usage personnel, peut-être publiée plus tard. Elle poursuit **deux buts à parts égales** :

- **Trier** : parcourir ses médias au hasard et les ranger ou les jeter d'un swipe ;
- **Redécouvrir** : revoir ses photos et vidéos par le hasard, les favoris et les diaporamas.

On considère la V1 réussie si elle tourne sur le téléphone de l'utilisateur (Android 16), qu'elle trie vite, sans fenêtre système à chaque geste et sans perte de données, et qu'elle sait lancer un diaporama configurable.

## 2. Périmètre

### V1
- **Random** : parcours aléatoire avec swipes de tri ;
- **Favoris** ;
- **Slideshow** configurable ;
- **Rognage** des photos ;
- **Partage et infos** ;
- **Paramètres** ;
- **Thème** bicolore jour/nuit.

### Abandonné (décision du 2026-10-06 : garder l'app légère, pas de V2)
Les points ci-dessous, prévus d'abord pour une V2, ne seront pas faits.
- Collage (l'onglet grisé « Bientôt » a été retiré) ;
- Ajout de GIF et de texte sur les images ;
- Rognage des vidéos ;
- Musique de fond et transitions variées dans le Slideshow ;
- Couleurs personnalisées et statistiques de tri ;
- Sélection multiple dans les grilles (appui long, puis Déplacer ou Corbeille sur toute la sélection).

## 3. Plateforme et choix techniques

- **Langage et interface** : Kotlin + Jetpack Compose (Material 3).
- **Version Android** : minSdk 31 (Android 12), targetSdk et compileSdk 37 (appareil cible : Android 16).
- **Dépendances, et uniquement celles-ci** :
  - **Coil** (+ `coil-video`) : images et miniatures ;
  - **Media3 ExoPlayer** : vidéos ;
  - **DataStore Preferences** : paramètres et état du paquet.
- **Interdits sans raison mesurée** : Hilt, Room, Retrofit, bibliothèque de rognage, bibliothèque de navigation tierce. MediaStore sert de base de données et l'injection se fait à la main.
- **Fonctions natives utilisées** :
  - `MediaStore` pour la lecture ;
  - `RELATIVE_PATH` pour le déplacement ;
  - `createTrashRequest` / `IS_TRASHED` pour la corbeille ;
  - `createFavoriteRequest` / `IS_FAVORITE` pour les favoris ;
  - `ACTION_SEND` pour le partage.
- **Permissions** :
  - `READ_MEDIA_IMAGES` et `READ_MEDIA_VIDEO` ;
  - `MANAGE_MEDIA`, accordée une fois via `ACTION_REQUEST_MANAGE_MEDIA`, pour que déplacements et corbeille se fassent sans fenêtre système ;
  - **Pas de** `MANAGE_EXTERNAL_STORAGE`, refusée par le Play Store pour une galerie.

## 4. Navigation et écrans

Une barre de 3 onglets en bas : **Random · Favoris · Slideshow**. Une icône en haut à droite ouvre les Paramètres. La navigation est un simple état Compose, sans bibliothèque.

### 4.0 Premier lancement
Un écran unique explique les deux permissions et les demande l'une après l'autre.

### 4.1 Random
- **En haut** : un bouton « 📁 Dossiers (n) » qui ouvre la grille de dossiers (section 4.6), et un bouton ▦ / ▢ qui bascule entre la grille et le plein écran. La sélection de dossiers et le dernier mode sont mémorisés.
- **En grille** : les médias qui restent à voir dans le paquet, dans l'ordre aléatoire, à partir du média courant. Toucher une miniature ouvre ce média en plein écran ; il passe en tête du paquet, sans marquer comme vus ceux qui le précédaient.
- **Au centre** : le média en plein écran. Les vidéos se lancent automatiquement, en boucle, sans le son (réglable) ; un toucher active ou coupe le son.
- **Gestes** :
  - **swipe vers le haut** : le média monte et un grand panneau inférieur s'ouvre, présentant les dossiers en grille avec miniatures (section 4.6) : la case « + Nouveau dossier » en tête, puis les dossiers récemment utilisés, puis tous les autres. Au choix d'un dossier, le média s'envole avec une animation simple (translation + réduction + fondu) et le suivant apparaît. Si on ferme le panneau sans choisir, le média revient à sa place.
  - **swipe vers le bas** : le média part à la corbeille système. Un bouton « Annuler » s'affiche pendant N secondes (réglable) et restaure le média à sa position. Aucune confirmation.
  - **swipe à gauche ou à droite** : média suivant ou précédent dans le paquet ;
  - **double-tap** : ajoute ou retire le favori, avec une animation de cœur.
- **Barre d'actions** : Partager, Rogner (photos seulement), Infos (nom, date, taille, dimensions, dossier), Favori.
- **Seuil de déclenchement** : réglable. Un geste en dessous du seuil ramène le média à sa place.

### 4.2 Favoris
Une grille zoomable (section 4.6) de tous les médias `IS_FAVORITE`, en lazy grid. Un toucher ouvre le visionneur plein écran avec la barre d'actions, **sans les swipes de tri**.

### 4.3 Slideshow
**Écran de réglages :**
- **Source** : dossiers sélectionnés ou Favoris ;
- **Type** : photos, vidéos ou les deux ;
- **Ordre** : aléatoire ou chronologique ;
- **Durée par photo** : 3, 5, 10 ou 20 s ;
- **Vidéos** : lues en entier, ou coupées après X secondes ;
- **Longueur** : N médias, une durée totale, ou en boucle ;
- **Transition** : fondu ou aucune.

**Bouton « Lancer »** : plein écran avec l'écran maintenu allumé. Un toucher met en pause et affiche les contrôles (précédent, pause, suivant, quitter). Les réglages sont mémorisés.

### 4.4 Rognage
Réservé aux photos.
- Un cadre ajustable par les coins et les bords, et déplaçable.
- Proportions : libre, 1:1, 4:3 ou 16:9.
- « Enregistrer une copie » crée un nouveau fichier dans le même dossier, nommé `<nom>_crop.jpg`. **L'original n'est jamais écrasé.**
- La découpe passe par `BitmapRegionDecoder` pour ne pas charger les très grandes images entières.

### 4.5 Paramètres
- **Thème** : clair, sombre ou automatique ;
- **Animation des swipes** : « Inclinée » (défaut, le média penche en suivant le doigt) ou « Simple » (il glisse en ligne droite, dans toutes les directions) ;
- **Sensibilité des swipes** ;
- **Inversion des gestes** (haut et bas) ;
- **Remélanger le paquet Random** ;
- **Son des vidéos** activé par défaut : oui ou non ;
- **Durée du bouton « Annuler »** : 3, 5 ou 10 s ;
- **Navigation** (Random et diaporama) : « Glisser » (gauche/droite) ou « Toucher un bord » (côté droit = suivant, côté gauche = précédent, comme une liseuse). Dans Random, haut et bas restent des swipes dans les deux cas.

La taille des grilles n'est pas un réglage : elle se change en pinçant et elle est mémorisée.

### 4.5 bis Affichage, filtre et langue (ajouts du 2026-10-06)
- **Formats différents** : derrière un média, l'espace libre est rempli par le même média, flouté et assombri ; le média reste entier.
- **Mode immersif** (réglage, activé par défaut) : en vue d'un seul média (Random, visionneur des Favoris), l'en-tête, la barre d'actions, les onglets et les barres système disparaissent. Un toucher au centre les fait réapparaître ou disparaître ; en mode immersif, le son d'une vidéo se règle par un bouton de la barre d'actions.
- **Filtre de type dans Random** : sélecteur Tout · Photos · Vidéos (icônes) à côté de Dossiers ; un changement remélange le paquet ; mémorisé.
- **Langues** : français et anglais. L'app suit la langue du téléphone (anglais par défaut hors français) ; Paramètres → Langue : Système · Français · English (Android 13+, par app).
- **Rotation des photos** : elle est lue dans MediaStore (`ORIENTATION`), pas dans l'EXIF, car certains appareils (Samsung) ne l'écrivent que dans MediaStore.

### 4.6 Grilles
- **Grille zoomable**, un seul composant réutilisé : pincer change le nombre de colonnes, de 2 à 6 (4 par défaut). Chaque grille (Random, Favoris, dossiers) retient sa taille.
- **Grille de dossiers** : chaque case montre la dernière image du dossier (la plus récente), son nom et son nombre de médias.
  - Choix des dossiers de Random : plein écran, une coche ✓ sur les dossiers sélectionnés, boutons « Tout », « Aucun » et « OK ».
  - Déplacement : case « + Nouveau dossier » en tête, puis les récents, puis les autres ; le dossier actuel du média est exclu.

## 5. Thème
- **Jour** : fond blanc, accent orange.
- **Nuit** : fond noir, accent violet.

L'app a deux couleurs par thème, ni plus ni moins, et **pas de couleur dynamique Material You** : l'identité bicolore prime. Les teintes exactes sont à fixer lors de l'étape design, en respectant un contraste AA.

**Teintes définitives (tâche 9, contrastes WCAG AA vérifiés) :**
- Jour : fond `#FFFFFF`, accent `#CC4A00` (4,6:1 sur blanc ; texte blanc sur l'accent, 4,6:1).
- Nuit : fond `#000000`, accent `#A78BFA` (7,7:1 sur noir ; encre `#1E0B47` sur l'accent, 7,7:1).
- Orange vif de marque `#FF6A00` : réservé au logo et aux aplats sans texte (2,9:1 sur blanc, insuffisant pour du texte).
- Icônes : jeu dessiné sur mesure (trait de 2 sur une grille de 24, extrémités arrondies), sans emoji ni bibliothèque.
- Mouvement : une courbe d'arrivée (décélération), une de départ (accélération), et trois durées (200, 300, 500 ms).
- Logo : une photo-carte blanche lancée de biais, avec des traits de mouvement, sur fond orange vif. Montagne et soleil sont découpés dans la carte ; une variante monochrome existe pour les icônes thématisées.

## 6. Architecture

Deux modules de logique et des écrans.

1. **`MediaRepository`** : le seul code qui parle à MediaStore.
   - `folders()` ;
   - `media(folders, type)` ;
   - `move(item, folder)` : met à jour `RELATIVE_PATH`, en créant le dossier si besoin ;
   - `trash(item)` / `restore(item)` ;
   - `setFavorite(item, bool)` ;
   - `favorites()` ;
   - observation des changements via un `ContentObserver`, exposé en Flow.
2. **`ShuffleDeck`** : de la logique pure, testable sans Android.
   - mélange la liste d'identifiants une seule fois ;
   - garde la position courante ;
   - `remove(id)` ;
   - `insertNew(ids)` : insère au hasard dans la partie pas encore vue ;
   - `reshuffle()` ;
   - `bringToFront(id)` : place un média pas encore vu à la position courante (ouverture depuis la grille), sans toucher à l'ordre des autres ;
   - le paquet n'est **pas** sauvegardé : il est remélangé à chaque ouverture et à chaque retour dans l'app, même bref (décision du 2026-10-07, pour garder l'effet surprise). Seuls la sélection de dossiers, le filtre de type et les réglages sont mémorisés. Exception : pas de remélange si le panneau de déplacement est ouvert.
3. **Écrans Compose** : chacun a un `ViewModel` qui lit ces deux modules. Aucun écran n'accède directement à MediaStore.

**Flux d'un swipe vers le haut** :
1. le geste dépasse le seuil ;
2. le panneau des dossiers s'ouvre ;
3. l'utilisateur choisit un dossier ;
4. l'animation se lance ;
5. `MediaRepository.move` est appelé ;
6. en cas de succès, `ShuffleDeck.remove`, puis le média suivant s'affiche ;
7. en cas d'échec, animation inverse et message.

## 7. Cas d'erreur

| Cas | Comportement |
|---|---|
| Accès aux médias refusé | Écran explicatif avec un bouton vers les réglages Android |
| `MANAGE_MEDIA` refusée | L'app fonctionne avec les fenêtres système ; un bandeau le signale |
| Média disparu (supprimé ailleurs) | Retiré du paquet en silence, on passe au suivant |
| Échec d'un déplacement | Le média revient à sa place et un message s'affiche ; aucune perte (on ne fait jamais copier puis effacer) |
| Nom de dossier existant ou invalide | Erreur affichée dans le champ de saisie |
| Sélection vide ou paquet terminé | Écran « Tout vu ! » avec Remélanger et Changer de dossiers |
| Vidéo illisible | Miniature et indicateur ; les swipes restent actifs |
| Photo très grande au rognage | Découpe par région, sans chargement complet |

## 8. Tests
- **Tests unitaires JUnit** sur `ShuffleDeck` (aucune répétition, reprise, `remove`, `insertNew`, `reshuffle`) et sur le calcul du rectangle de rognage.
- **Checklist sur appareil** à la fin de chaque étape du plan (swipes, corbeille vérifiée dans Google Photos, déplacements vérifiés dans le gestionnaire de fichiers, etc.).
- **Un dossier `TossIt-Test`** rempli de médias factices. **Jamais de premiers essais sur les vraies photos.**

## 9. Environnement de développement
- Projet dans `E:\FDM\AI Projects\Claude\Projects\TossIt\`, sous Git. Rien sur C:.
- Android Studio ou le SDK Android installé sur E: (dans `E:\FDM\AI Projects\Claude\outils\`). Rediriger aussi le cache Gradle (`GRADLE_USER_HOME`) vers E:, sinon il remplit C:.
- Téléphone sous Android 16 avec le débogage USB activé.
- Développement avec Claude Code.

## 10. Compétences (skills) pour Claude Code

### Déjà dans le flux
- **Ponytail** : la discipline minimaliste, active sur toute tâche de code. C'est elle qui justifie la liste de dépendances réduite de la section 3.
- **Superpowers** (obra) : `writing-plans` pour le plan, `executing-plans` ou `subagent-driven-development` pour l'exécution, `test-driven-development` pour `ShuffleDeck`, `systematic-debugging` et `verification-before-completion` pour les étapes de test. À vérifier : est-ce installé dans Claude Code, pas seulement dans claude.ai ?
- **Impeccable** : pour l'étape design (hiérarchie, couleur, mouvement, accessibilité, critique des écrans). Il est pensé pour le web, mais ses principes s'appliquent. À utiliser surtout pour fixer les teintes, auditer le contraste et polir les animations.

### À installer pour Android
- **chrisbanes/skills** (recommandé). Chris Banes est une référence de l'écosystème Compose. Ses skills sont ciblés et légers : état Compose, effets de bord, performance de recomposition, lecture des gestes et animations hors composition (crucial pour des swipes fluides), Flow et StateFlow.
  ```
  /plugin marketplace add chrisbanes/skills
  /plugin install chrisbanes-skills@chrisbanes-skills
  ```

### Écartés
- **dpconde/claude-android-skill** et **alinaqi android-kotlin** : ils imposent Hilt, Room, Retrofit et une architecture multi-modules. C'est en contradiction directe avec Ponytail et avec la section 3.
- **frontend-design** : spécifique au web (HTML/CSS/React), il n'est pas adapté à Compose.

## 11. Ordre de construction (aperçu, le détail viendra dans le plan)
1. Squelette : projet, thème bicolore, 4 onglets, permissions.
2. `MediaRepository` en lecture + `ShuffleDeck` avec ses tests, puis Random en affichage seul.
3. Swipes : corbeille + Annuler, puis déplacement + panneau + animation.
4. Favoris + barre d'actions (partage, infos).
5. Slideshow.
6. Rognage.
7. Paramètres + polissage (étape Impeccable).


## 12. Version 1.1 (décidée le 2026-10-09)

- **Remélange au retour** : comme avant, sauf au retour d'un partage lancé depuis TossIt (le paquet en cours est gardé).
- **Rognage** : si le dossier de l'original refuse l'écriture (ex. `Android/media/…` de WhatsApp), la copie va dans `Pictures/TossIt/` et un message le dit.
- **Annuler un déplacement** : message « Déplacé vers *dossier* » avec Annuler (durée du réglage Annuler) ; le média revient dans son dossier et à sa place dans le paquet.
- **Zoom** sur une image en plein écran (Random, Favoris) : pincer jusqu'à ×5, glisser pour se déplacer. Swipes de tri désactivés tant que l'image est zoomée. Le double-tap reste le favori.
- **Barre de lecture** des vidéos (position, durée, glisser pour chercher), visible avec les commandes.
- **Bouton volume +** du téléphone : active le son de la vidéo. Focus audio : une vidéo avec son met en pause la musique des autres apps.
- **Ruban du dossier d'origine** en haut du média, visible même en immersif ; réglage pour le masquer.
- **Dossiers épinglés** (appui long sur un dossier) à la place des récents, en tête et figés, dans la grille de déplacement et dans la grille de choix. La grille de déplacement n'affiche plus les dossiers qui refusent le type du média.
- *(Abandonné le 2026-10-10)* **Toucher l'onglet déjà ouvert** : Random remélange (le bouton Remélanger quitte les Paramètres) ; Slideshow lance le diaporama ; Favoris ouvre un favori au hasard, ou revient à la grille depuis le visionneur.
- *(Abandonné le 2026-10-10)* **Rognage intelligent** (essai) : bouton « Détecter » qui place le cadre sur l'image contenue dans une capture d'écran, par une détection simple sans bibliothèque. Gardé seulement s'il est fiable.
- **Widget** d'écran d'accueil : une photo au hasard parmi les favoris (à défaut, les dossiers sélectionnés), qui change toutes les heures et au toucher d'une flèche ; toucher la photo l'ouvre dans TossIt. Sans bibliothèque (RemoteViews).
- **Version** : versionName 1.1, versionCode 2.

## 13. Version 1.2 (décidée le 2026-10-14)

Retour d'un bêta-testeur : le diaporama est sous-travaillé. La création de vidéos, les nouvelles transitions et la relance par l'onglet ont été étudiées, puis écartées pour garder l'app légère, rapide et simple. La création de vidéos ferait de TossIt un logiciel de montage, et Google Photos ou la Galerie Samsung le font déjà. La 1.2 se limite à **l'écran vitrine du Slideshow**.

De haut en bas :
- **Aperçu vivant.**
  - C'est un cadre aux coins arrondis. Il fait défiler jusqu'à 8 photos, prises selon la source et le type choisis (photos seulement : si le type est « Vidéos », l'aperçu montre le message vide).
  - Il utilise la transition en cours (Fondu ou Aucune), sans le son, et se met à jour quand un réglage change.
  - S'il n'y a rien à montrer, il affiche le message existant « Aucun média à montrer avec ces réglages ».
- **Bouton « Lancer »**, grand, visible sans défiler.
- **Résumé en une ligne**, par exemple « Favoris · Photos et vidéos · Au hasard · 5 s ».
- **Les réglages existants**, inchangés, en trois groupes titrés :
  - *Quoi* : source, type ;
  - *Comment* : ordre, durée par photo, durée des vidéos, transition ;
  - *Combien* : longueur.

Code : l'affichage d'une diapo (le média et sa transition) devient un composant partagé entre le diaporama et l'aperçu. Le comportement du diaporama ne change pas.

Tests : des tests unitaires couvrent la fabrication du résumé et le choix des photos de l'aperçu ; une checklist est vérifiée sur le téléphone.

Version : versionName 1.2, versionCode 6.

**Ajouts à la 1.2 (décidés le 2026-10-14).** Les transitions sont revenues, avec du caractère :
- Au hasard, par défaut, sans jamais répéter la même ;
- Lancer, jetée au hasard vers la gauche ou la droite ;
- Sur la table, Cube, Retourner, Page de livre, Plongée, Iris et Flash ;
- les calmes : Fondu enchaîné, Fondu et Aucune.

Le mouvement lent (Ken Burns) s'applique aux photos et il est activé par défaut. Les coupes sont nettes si les animations d'Android sont désactivées. Version finale : versionCode 6.

**Prochaine étape (1.3, à cadrer) : un bouton « Exporter en vidéo » sur l'écran vitrine.**
- Il fabrique un MP4 vertical avec exactement ce que montre l'aperçu : réglages, transitions et mouvement lent, rendus image par image avec les mêmes composants.
- L'export tourne en arrière-plan, avec une notification à la fin.
- Pas de musique, ou un morceau choisi sur le téléphone.
- Il n'y a ni éditeur ni réglage supplémentaire.
- On commence par un essai technique : photos seulement.

## 14. Version 1.3 (décidée le 2026-10-19)

**Essai d'export (fait).** Rendu image par image par la puce graphique (RenderNode + HardwareRenderer) directement dans l'encodeur vidéo (MediaCodec), sans bibliothèque. Sur le Galaxy A15, une vidéo de 30 s (1080×1920) est fabriquée en 17 s ; la lecture, les transitions et le fond flouté sont fidèles. Le code d'essai est dans l'historique (commit « spike(1.3) »).

**Lot A : mise à jour intégrée.**
- **Vérification.** Elle a lieu en arrière-plan tous les 3 jours, planifiée par Android (JobScheduler), même app fermée. Un bouton « Rechercher maintenant » et un interrupteur se trouvent dans les Paramètres.
- **Source.** C'est un petit fichier `tossit-version.json` à la racine du site (versionCode, versionName, nouveautés FR/EN, adresse et SHA-256 de l'APK), généré par `publier.ps1`.
- **Téléchargement.** Si une version plus récente existe, l'APK est téléchargé en arrière-plan et son empreinte vérifiée. Une notification « TossIt X est prête » s'affiche, et une fenêtre de nouveautés apparaît à l'ouverture de l'app.
- **Installation.** Elle passe par PackageInstaller. La première fois, Android demande d'autoriser TossIt à installer des applis, puis de confirmer. Ensuite, la mise à jour se fait sans confirmation quand Android le permet (Android 12+, TossIt étant l'installateur), ce qui reste à vérifier sur Samsung.
- **Conséquence.** TossIt obtient l'autorisation Internet, utilisée seulement pour cette vérification. La page de téléchargement le dit : « Pas de compte, pas de pub. TossIt ne se connecte que pour vérifier ses mises à jour, tous les 3 jours. Tes photos ne quittent jamais ton téléphone. »

**Lot B : l'atelier vidéo.**
- **Accès.** L'écran vitrine garde « Lancer » et gagne « Créer une vidéo ».
- **Les trois étapes :**
  1. choisir le dossier de travail (grille des dossiers, avec les épinglés et les Favoris) ;
  2. piquer les photos : l'ordre des touchers donne l'ordre de la vidéo et chaque photo affiche son numéro ; le bouton « Tout » sélectionne tout ;
  3. régler les effets : aperçu vivant de la sélection, transition, mouvement lent, durée par photo.
- **« Lancer le craft ».** La vidéo est fabriquée en arrière-plan, avec une notification de progression (et Annuler), puis la notification « Vidéo prête » propose Ouvrir et Partager.
- **Format.** MP4 vertical 1080×1920, fond flouté, rangé dans Movies/TossIt. Photos seulement ; plafond de 5 minutes.
- **Code.** Chaque transition devient une recette unique, partagée entre l'écran et l'export.

**Lot C : musique.** Un morceau choisi sur le téléphone, coupé à la longueur de la vidéo, avec un fondu final.

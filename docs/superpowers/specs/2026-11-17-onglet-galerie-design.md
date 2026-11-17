# Lot E (1.4) : onglet « Galerie »

Validé en discussion le 2026-11-17.

## But
TossIt **remplace la Galerie Samsung** : tout le téléphone, rangé par date et par album, avec les actions
habituelles (corbeille, déplacer, partager, favori, rogner), sans avoir à ouvrir une autre app.

## Décisions
- Nouvel onglet **Galerie en premier** : Galerie · Random · Favoris · Diaporama. L'onglet d'ouverture reste un
  réglage (inchangé ; Galerie y devient un choix possible).
- Périmètre : **toutes les photos et vidéos du téléphone, sauf les dossiers masqués**.
- Visionneur **façon Random** : gauche/droite = précédent/suivant dans l'ordre de la galerie ; haut = corbeille,
  bas = déplacer (inversables par le réglage existant) avec Annuler ; barre d'actions ; gestes vidéo ; rognage
  (lot C) ; mode immersif et barre fine.
- Données : la liste légère de tous les médias (pas les images) est lue en une fois depuis MediaStore, triée par
  date décroissante, relue à chaque changement (`MediaRepository.changes`). Miniatures chargées au défilement (Coil,
  taille miniature existante). **Aucune nouvelle bibliothèque** (pas de Paging).

## Livraison en 4 étapes (chacune validée sur le téléphone)

### E1 — Photos
- Grille de tout le téléphone, groupée par **jour** avec un intitulé par groupe : « Aujourd'hui », « Hier »,
  sinon « mercredi 12 novembre » (l'année ajoutée si ce n'est pas l'année en cours). À 7 colonnes ou plus :
  groupes par **mois** (« novembre 2026 »).
- Zoom à deux doigts pour le nombre de colonnes (`ZoomableGrid` existant), mémorisé (`gridColumns("gallery")`).
- Miniature vidéo avec le repère ▶ existant (`MediaThumbnail`).
- Toucher une miniature ouvre le visionneur sur ce média ; Retour revient à la grille au même endroit.
- Le visionneur travaille sur la liste de la galerie : après corbeille/déplacement, le suivant s'affiche ; Annuler
  remet le média à sa place (comme Random). Après un rognage, la version rognée reste à la même place.
- État vide : « Aucune photo » ; permissions : mêmes écrans que le reste de l'app.

### E2 — Albums
- Sélecteur en haut de l'onglet : **Photos | Albums**.
- Albums : grille des dossiers (`MediaRepository.folders()`), miniature = média le plus récent, nom et nombre ;
  dossiers épinglés en tête (épinglage existant) ; tri par nom.
- Toucher un album : ses médias en grille (même grille que Photos, par jour), puis le même visionneur.
- **Masquer un dossier** : appui long sur un album → « Masquer de Photos ». Un dossier masqué n'apparaît plus dans
  Photos ni dans la recherche ; il reste listé dans Albums avec un repère discret et peut être réaffiché de la même
  façon. Réglage stocké : `hiddenFolders` (DataStore).

### E3 — Sélection multiple (Photos et albums)
- Appui long sur une miniature : mode sélection, la miniature est cochée ; **glisser** sans lever coche/décoche
  les miniatures parcourues (comme Samsung) ; un toucher coche/décoche une miniature.
- Toucher l'intitulé d'un jour/mois coche tout le groupe.
- Barre en haut : nombre sélectionné, Fermer (Retour aussi), Tout sélectionner.
- Barre d'actions en bas : **Corbeille** (une seule requête pour tout, message « N à la corbeille · Annuler »),
  **Déplacer** (panneau des dossiers existant), **Partager** (partage multiple), **Favori** (ajoute ; retire si
  tous l'étaient déjà).

### E3b — Corbeille (ajoutée le 2026-11-17 à la demande de l'utilisateur)
- La corbeille Android (partagée avec la Galerie Samsung) : album **« Corbeille »** juste après Récents
  (couverture = dernier élément mis à la corbeille ; icône corbeille si vide).
- Grille des éléments, chacun avec les **jours restants** avant l'effacement automatique (« 12 j »), du plus
  récemment jeté au plus ancien ; nom affiché sans le préfixe `.trashed-…`.
- Visionneur simple (gauche/droite) avec **Restaurer** et **Supprimer définitivement** ; sélection multiple avec
  les mêmes deux actions ; **« Vider la corbeille »** dans la barre de l'album.
- Suppression définitive et vidage : **fenêtre de confirmation** (irréversible). Essais uniquement sur les images de
  `Pictures/TossItTest`.

### E4 — Recherche
- Icône loupe en haut de Photos ; champ de recherche ; résultats en grille (même visionneur).
- Correspond si chaque mot tapé se trouve dans : le nom du fichier, le nom du dossier, ou la date
  (année « 2025 », nom de mois FR/EN « novembre » / « november », jour « 12 »).
  Insensible à la casse et aux accents.
- Les dossiers masqués sont exclus.

## Hors champ
- Albums virtuels (Vidéos, Captures, Récents), carte, reconnaissance de visages ou d'objets, création d'albums,
  renommage.

## Tests
- JVM (TDD) : groupement par jour/mois et intitulés (aujourd'hui, hier, année), correspondance de la recherche
  (accents, mois FR/EN, plusieurs mots), filtrage des dossiers masqués, sélection par glissement (indices parcourus).
- Téléphone : checklist par étape ; actions destructives uniquement sur le dossier de test `Pictures/TossItTest`.

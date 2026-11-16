# Lot C (1.4) : éditeur de rognage façon Samsung

Validé en discussion le 2026-11-16. Remplace entièrement `crop/CropScreen.kt` (pas de doublon d'écran).
Référence visuelle : vidéo de l'utilisateur, `E:\FDM\Exemple du rognage de capture d'écran de Samsung.mp4`
(éditeur de captures Samsung).

## But
Rogner une photo vite et précisément, avec le look Samsung, et que la version rognée **remplace** l'original
à sa place, sans copie `_crop` en double, avec possibilité d'annuler.

## Hors champ
- Formats imposés (1:1, 16:9…) : seulement **Libre**. La barre de formats disparaît.
- Rotation, miroir, redressement, dessin.
- Détection automatique de zone : lot D (le bouton y sera ajouté plus tard).
- Vidéos : le bouton Rogner reste réservé aux photos.

## 1. Écran
- Fond noir plein écran ; la photo centrée ; l'extérieur du cadre légèrement assombri (noir ~25 %).
- Cadre : trait blanc fin (1 dp) ; coins en « L » blancs (trait 3 dp, branches ~20 dp, bouts arrondis).
- Grille des tiers (traits blancs fins, semi-transparents) seulement pendant un toucher sur le cadre.
- Barre flottante arrondie en bas (gris foncé, au-dessus de la zone des gestes système) avec trois icônes
  `TossItIcons` (grille 24, trait 2 arrondi), sans texte ni emoji :
  - Fermer (`Close`) : quitte sans rien changer ;
  - Réinitialiser (nouvelle icône `Reset`, flèche circulaire) : visible seulement si le cadre ou la photo a changé ;
  - Enregistrer (`Check`).
- Pendant l'enregistrement : boutons désactivés et petit indicateur de chargement dans la barre.

## 2. Gestes
- Coins et bords : tirer redimensionne (zone d'accroche ~24 dp autour du trait). Le cadre reste dans la photo
  et ne descend pas sous une taille minimale (~48 dp de côté).
- Au lâcher d'un coin ou d'un bord : animation (~300 ms) qui recentre le cadre et l'agrandit au maximum de la zone
  disponible, la photo zoomant et se déplaçant d'autant (le même morceau de photo reste dans le cadre).
- Un doigt dans le cadre : déplace la photo sous le cadre (le cadre ne bouge pas). La photo couvre toujours
  le cadre.
- Deux doigts : zoom de la photo (sans descendre sous la taille qui couvre le cadre ; maximum raisonnable, ×8).
- Géométrie en fonctions pures dans `crop/CropMath.kt` (TDD) : tirer un bord/coin, garder la photo sur le cadre,
  recentrer + zoomer, convertir le cadre en rectangle de pixels du fichier brut (rotation EXIF/MediaStore comprise,
  `mapCropRect` existant).

## 3. Enregistrement : remplacement de l'original
Ordre, dans `MediaRepository` (une fonction `replaceWithCrop`, une fonction `undoCrop`) :
1. Décoder la zone et l'encoder **en mémoire** dans le format d'origine : JPEG (qualité 95, EXIF utile recopié,
   orientation remise à « normale » car la rotation est appliquée), PNG, WebP. HEIC/HEIF et autres formats
   qu'Android ne sait pas écrire : JPEG, nom gardé mais extension `.jpg`. Échec ici : rien n'est touché.
2. Mettre l'original à la **corbeille Android** (`createTrashRequest`, sans fenêtre avec MANAGE_MEDIA).
3. Écrire la version rognée **au même dossier, même nom** (libéré par la corbeille), avec la date de prise de vue
   et le favori de l'original :
   - dossiers où MediaStore accepte une image (DCIM/, Pictures/) : insertion MediaStore (`IS_PENDING`) ;
   - ailleurs, avec l'accès à tous les fichiers : écriture directe du fichier puis scan ;
   - ailleurs, sans cet accès : on ne rogne pas (étape 2 jamais faite) et un message l'explique.
   Échec à l'étape 3 : l'original sort immédiatement de la corbeille, message d'échec.
4. Retour **direct sur la photo rognée**, à la même place :
   - Random : le nouvel id remplace l'ancien dans la pile, au même rang ;
   - visionneur des Favoris : la nouvelle version s'affiche au même rang.
5. Message « Rognée · Annuler » pendant la durée d'annulation réglée (`undoSeconds`), glissable comme les autres.
   Annuler : supprimer la version rognée (fichier de l'app : sans fenêtre), sortir l'original de la corbeille,
   remettre l'ancien id à sa place.

Date de prise de vue : à vérifier sur le téléphone que MediaStore garde `DATE_TAKEN` fourni à l'insertion ;
sinon la recopier dans l'EXIF (JPEG) — pour un PNG sans EXIF, accepter la date du jour et le noter.

## Ce qui disparaît
- Copies `_crop.jpg`, repli `Pictures/TossIt/` pour le rognage, réglage interne `cropFallbackExplained`,
  chaînes des formats et de « Enregistrer une copie ».
- Le relevé de log `TossItSpeed` (mesure du lot B, terminée).

## Tests
- JVM (TDD) : géométrie du cadre et de la photo ; choix du format de sortie et du nom ; ordre
  corbeille/écriture/restauration avec un faux dépôt (échec à chaque étape → original intact).
- Téléphone, dans un **dossier de test** avec des images fabriquées (jamais les vraies photos) : JPEG, PNG,
  JPEG tourné (EXIF 90°), HEIC si possible, dossier hors DCIM/Pictures ; checklist pour l'utilisateur.

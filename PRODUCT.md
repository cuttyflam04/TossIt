# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Stack
Application : Kotlin + Jetpack Compose (Material 3), minSdk 31.
Page de téléchargement : délégué, page statique HTML/CSS unique dans `site/`, sans framework ni dépendance. Elle est hébergée à la racine de https://aracho-dommum.pages.dev, avec le dépôt F-Droid sous `/repo`. Ce choix vise une page légère, rapide sur mobile et sans rien à maintenir.

## Users
- **Les proches de l'auteur, non techniques**, sur téléphone Android. Ils veulent un moyen simple de trier leurs photos et de retrouver leurs souvenirs.
- L'auteur lui-même (SS Monarch, sous le nom Aracho Dommum), qui distribue l'app hors du Play Store.

## Product Purpose
TossIt est une galerie Android pour **trier ses photos et vidéos d'un geste** et **redécouvrir ses souvenirs** :
- glisser vers le haut pour ranger dans un dossier, vers le bas pour la corbeille, sur le côté pour passer à la suivante ;
- double toucher pour un favori ;
- un diaporama ;
- des widgets « au hasard » et « favoris », floutés jusqu'à ce qu'on les dévoile.

Le succès, c'est qu'un proche installe l'app depuis un simple lien, sans aide.

## Positioning
- Le tri se fait par **gestes**, une photo à la fois, en ordre aléatoire : on retrouve des souvenirs oubliés au lieu de faire défiler une grille.
- Les déplacements se font **sans fenêtre de confirmation** (autorisation « gérer les médias »).
- L'app est **légère par principe**.

## Operating Context
- Distribution hors du Play Store, par APK direct (`https://aracho-dommum.pages.dev/repo/app.tossit_<versionCode>.apk`) et par le dépôt F-Droid « Aracho Dommum ».
- Pour installer, il faut autoriser le navigateur à installer des applications : c'est une étape intimidante pour un non-technicien.
- Au premier lancement, l'app demande l'accès aux photos et vidéos, puis la gestion des médias.

## Capabilities and Constraints
- Android 12 ou plus récent (minSdk 31). Pas de version iPhone.
- Aucune donnée ne quitte le téléphone. Seule connexion : la vérification des mises à jour (tous les 3 jours ou à la demande), qui lit un fichier de version et télécharge l'APK sur le site de l'auteur.
- Les langues de l'app : français et anglais, selon la langue du téléphone. La page de téléchargement est aussi en FR + EN.

## Brand Commitments
- Nom : **TossIt**. Logo-texte : « Toss » à l'encre du thème, « It » en orange, graisse Black, lettres légèrement resserrées.
- Orange de marque `#FF6A00`. Accent du thème sombre : violet `#A78BFA`. Contenants pêche `#FFE4D3`.
- L'icône de l'app est un pictogramme photo blanc sur carré orange (`app/src/main/res/drawable/ic_launcher_foreground.xml`).
- Le ton est vif, ludique et léger, pas « pro ».
- L'éditeur s'affiche comme **Aracho Dommum** ; l'auteur, comme **SS Monarch**.

## Evidence on Hand
- Une animation promo (`E:\FDM\tossit-promo_*.mp4`, 9:16, 20 s) et son brief (`docs/promo-brief.md`).
- Il n'y a ni témoignage, ni nombre d'utilisateurs, ni note : n'en inventer aucun.
- Aucune capture contenant les photos personnelles de l'auteur ne doit être utilisée.

## Product Principles
- Un geste vaut mieux qu'un menu.
- Léger d'abord : chaque fonction doit mériter sa place.
- Rassurer avant de demander : expliquer une autorisation dans les mots de tout le monde.
- Rien ne quitte le téléphone.

## Accessibility & Inclusion
Le public est non technique : un langage simple, sans jargon (« APK », « sideload »…), de grandes cibles tactiles, et une page lisible sur un petit écran Android.

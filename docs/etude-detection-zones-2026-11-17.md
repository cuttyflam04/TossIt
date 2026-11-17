# Étude : détection automatique de zones dans les captures (lot D, 1.4)

Date : 2026-11-17. Résultat : **seuil non atteint, bouton non ajouté** (règle fixée avant l'étude).

## Protocole (fixé avant les mesures)
- Captures « téléphone » de pages web publiques (Edge piloté, 412 × 892 points, densité 2,625 = 1081 × 2341 px),
  réencodées en **JPEG qualité 90** comme les vraies captures. Aucune photo de l'utilisateur.
- Vérité terrain par **différence de pixels** : chaque vue est capturée avec puis sans les images/vidéos
  (masquées sans changer la mise en page) ; la bonne réponse = ce qui change dans les rectangles des éléments média
  (≥ 3 % de l'écran, ≤ 95 %, côté ≥ 48 points).
- Deux lots séparés : **réglage** (24 sites, 77 vues : 38 avec image, 39 sans) et **test** (20 autres sites,
  68 vues : 24 avec image, 44 sans), le test passé **une seule fois** à la fin.
- Budget : 4 essais de méthode sur le lot de réglage.
- Seuils : 1re zone proposée avec recouvrement (IoU) ≥ 0,9 sur ≥ 85 % des captures avec image ;
  aucun bouton sur ≥ 90 % des captures sans image ; < 150 ms sur le téléphone.
- Changement par rapport au protocole annoncé : la vérité terrain par différence de pixels remplace la lecture
  directe de la page (qui ratait les images couvertes d'un lien transparent) ; les seuils sont inchangés.

## Méthodes (Kotlin/Java pur, image réduite au 1/4)
- **B** — blocs « photo » contre blocs « interface », regroupés.
- **C** — rectangles à bords droits : longs bords horizontaux appariés, bords verticaux vérifiés (le bord de l'écran
  compte), intérieur « photo » (≥ 25 % des pixels hors des 3 couleurs dominantes), rejet des rectangles traversés
  par un autre bord net (deux images empilées).

## Résultats
| Lot | Méthode | 1re zone IoU ≥ 0,9 | dans les 3 premières | sans image : pas de bouton | temps (PC) |
|---|---|---|---|---|---|
| réglage | B | 24 % | 26 % | 100 % | 5,5 ms |
| réglage | C essai 1 | 16 % | 18 % | 92 % | 12,6 ms |
| réglage | C essai 2 (rejet des empilements) | 45 % | 55 % | 100 % | 3,7 ms |
| réglage | C essai 3 (bords en couleur) | 39 % | 53 % | 95 % | 5,9 ms |
| réglage | C essai 4 (luminosité ou couleur forte) | 45 % | 55 % | 100 % | 5,3 ms |
| **test** | **C essai 4** | **33 %** | 46 % | **98 %** | 5,8 ms |

## Lecture
- Le seuil principal (85 %) est très loin : **33 %** sur le lot de test. La méthode est en revanche très prudente :
  presque jamais de bouton à tort (98 %), et rapide.
- Quand elle propose quelque chose (13 captures sur 24 dans le test), la bonne zone est dans les 3 premières
  propositions 11 fois sur 13 (85 %) ; mais elle ne propose rien sur près de la moitié des captures avec image.
- Causes des ratés vues sur les captures annotées : images sans bord net (fond noir, ciel clair sur blanc),
  coins arrondis, texte posé sur l'image, mosaïques, bandeaux de cookies par-dessus.
- Samsung s'appuie probablement sur une IA et/ou la structure de l'écran au moment de la capture ; une méthode
  classique sans bibliothèque ne s'en approche pas sur des captures variées.

## Pistes (rien n'est décidé)
1. **Abandonner** la détection (recommandé par la règle fixée).
2. Bouton « seulement si sûr » : la méthode C actuelle, bouton absent la plupart du temps, 1 à 3 touchers pour
   trouver la bonne zone quand il apparaît. Utile mais rare (~46 % des captures avec image).
3. IA embarquée : nécessite un modèle (dépendance lourde) : contraire à « app légère ».

Outils de l'étude (hors du dépôt) : `E:\FDM\AI Projects\Claude\outils\tossit-detect\` (capture2.js, Bench.java,
corpus-tune, corpus-test).

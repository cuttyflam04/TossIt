# Brief : animation de promotion TossIt

## L'app en une phrase
TossIt est une galerie Android pour **trier ses photos d'un geste et redécouvrir ses souvenirs** : glisser pour jeter, déplacer ou garder ; double toucher pour un favori.

## Ce qu'on montre (15 à 20 s, sans voix off)
1. **Accroche** : une pile de photos en désordre, avec le texte « Des milliers de photos. Jamais triées. »
2. **Le geste** : une photo en plein écran ; un doigt la glisse.
   - vers le haut : elle s'envole vers un dossier ;
   - vers le bas : corbeille ;
   - sur le côté : suivante.
   - Le compteur « 24 / 42 » avance.
3. **Favori** : double toucher, un cœur orange apparaît.
4. **Redécouvrir** : le diaporama défile en fondu.
5. **Widget** : une photo floutée sur l'écran d'accueil. L'œil la dévoile, puis le flou revient.
6. **Fin** : le logo « Toss**It** », avec le slogan « Trie d'un geste. Redécouvre tout. »

## Identité
- **Logo** : « Toss » à l'encre (noir en clair, blanc en sombre), « It » en orange. Police très grasse (Black), lettres légèrement resserrées.
- **Couleurs** : orange de marque `#FF6A00` (accent), blanc `#FFFFFF`, contenants pêche `#FFE4D3`, texte foncé `#4A1A00`. En thème sombre, accent violet `#A78BFA`.
- **Interface** :
  - un en-tête avec le logo et l'icône réglages ;
  - un bouton « Dossiers (n) » et des filtres photo/vidéo en pilule ;
  - une barre d'actions : partager, rogner, infos, cœur ;
  - trois onglets en bas : Random, Favoris, Slideshow.
  - Le sélecteur actif a un fond pêche.
- **Ton** : vif, ludique, léger. Ce n'est pas une app « pro ».

## Contraintes
- **Aucune photo personnelle de l'utilisateur.** Utiliser des images génériques ou libres de droits (paysages, animaux, voyages) ou des formes abstraites colorées.
- **Interface reconstruite en HTML** d'après la description ci-dessus, pas d'enregistrement d'écran.
- **Format** : vertical **9:16** (1080×1920), pour les réseaux sociaux. Une version 16:9 est optionnelle.
- **Musique** légère et rythmée, ou aucune ; sons discrets sur les gestes (whoosh, pop du cœur).

## Fichiers utiles dans le projet
- `app/src/main/java/app/tossit/ui/Theme.kt` : couleurs exactes.
- `app/src/main/res/drawable/ic_launcher_foreground.xml` : icône de l'app (vectoriel).
- `docs/2026-10-06-tossit-design.md` : spec complète, pour d'autres idées de scènes.

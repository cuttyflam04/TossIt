# Roadmap de build d'une app (méthode TossIt)

1. **Idée → spec.** Brainstorming : une question à la fois, des options avec une recommandation. La spec est écrite dans `docs/` et je la valide.
2. **Plan.** Tâches numérotées, petites et testables chacune sur l'appareil, avec fichiers, tests et critères de réussite.
3. **Prérequis d'abord.** Outils, SDK, téléphone, débogage USB : vérifiés avec moi avant de coder, et chaque action qu'on me demande est expliquée comme à un débutant.
4. **Une tâche à la fois.**
   - Code le plus simple qui marche (ponytail) et skills spécialisés (chrisbanes pour Compose).
   - TDD pour la logique pure.
   - Build, tests, installation sur le téléphone, commit git local.
5. **Validation à chaque tâche.**
   - Checklist en français simple ; j'essaie et je donne mon retour. On n'avance pas sans mon OK.
   - Bug : la cause est prouvée (logs, sources) avant le correctif.
6. **Mes données sont protégées.** Dossier de test pour tout ce qui est destructif, jamais mes vrais fichiers. Pas de captures de mes contenus personnels. Rien n'est publié (GitHub…) sans mon accord.
7. **Fin de version.**
   - Revue de code finale par un agent indépendant, puis correction des points critiques et importants.
   - Numéro de version, fichier livrable nommé et vérifié (APK…), tag git.
8. **Versions suivantes.**
   - Mes idées sont classées en lots (A, B, C…) dans un plan, avec un essai d'abord pour ce qui est risqué.
   - Livraison lot par lot, comme aux étapes 4 et 5.
   - Si un lot est abandonné : revert propre, noté dans git et dans le plan.
   - L'app reste légère.

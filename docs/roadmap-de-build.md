# Roadmap de build d'une app (méthode TossIt)

1. **Idée → spec.** Brainstorming : une question à la fois, des options avec une recommandation. La spec est écrite dans `docs/` et je la valide.
2. **Plan.** Tâches numérotées, petites et testables chacune sur l'appareil, avec fichiers, tests et critères de réussite.
3. **Prérequis d'abord.** Outils, SDK, téléphone, débogage USB : vérifiés avec moi avant de coder, et chaque action qu'on me demande est expliquée comme à un débutant.
4. **Une tâche à la fois.**
   - Code le plus simple qui marche (ponytail) et skills spécialisés (chrisbanes pour Compose).
   - TDD pour la logique pure.
   - Build, tests, installation sur le téléphone, commit git local.
   - **Installation sur le téléphone (Samsung A15)** : jamais `adb install`, car le téléphone plante sur les envois compressés. Il faut quatre commandes séparées, sans rien enchaîner, pour savoir laquelle casse :
     1. `adb push -Z app.apk /data/local/tmp/t.apk` (envoi sans compression) ;
     2. `adb shell pm install -r /data/local/tmp/t.apk`, puis `rm` du fichier ;
     3. vérification de la version (`dumpsys package … | grep versionName`) ;
     4. démarrage de l'app et contrôle qu'elle tourne.
   - Après une installation de test, `adb shell cmd package compile -m speed -f <package>`, sinon l'app paraît lente.
   - Si la connexion tombe : réautoriser le débogage USB (« Toujours autoriser »). Sinon, débogage sans fil (VPN coupé, code tapé depuis l'ordinateur sans quitter la fenêtre du téléphone). En dernier recours, l'APK est envoyé pour une installation à la main.
5. **Validation à chaque tâche.**
   - Checklist en français simple ; j'essaie et je donne mon retour. On n'avance pas sans mon OK.
   - Bug : la cause est prouvée (logs, sources) avant le correctif.
6. **Mes données sont protégées.** Dossier de test pour tout ce qui est destructif, jamais mes vrais fichiers. Pas de captures de mes contenus personnels. Rien n'est publié (GitHub…) sans mon accord.
7. **Fin de version.**
   - Revue de code finale par un agent indépendant, puis correction des points critiques et importants.
   - Numéro de version, fichier livrable nommé et vérifié (APK…), tag git.
   - **Contrôle de l'APK optimisé par R8** : `python -I "E:\FDM\AI Projects\Claude\Projects\RymWithIt\tools\check_dex_access.py" app.apk` doit annoncer 0 problème. Une classe rendue inaccessible par R8 ferme l'app au démarrage, et ça ne se voit que sur le téléphone : c'est ce qui a cassé RymWithIt 0.13 et 0.14.
   - **Distribution** : dépôt F-Droid « Aracho Dommum » sur Cloudflare Pages. Le mode d'emploi est dans `E:\FDM\AI Projects\Claude\fdroid\README.md`. Chaque app a sa clé dans le coffre `signing/aracho-dommum.jks`, qu'il faut sauvegarder.
   - **Mises à jour des apps distribuées** : chaque app embarque une mise à jour intégrée.
     - Elle lit un fichier de version sur le site tous les 3 jours, ou à la demande, télécharge en arrière-plan, vérifie l'empreinte, notifie et installe.
     - Avant chaque publication : écrire les nouveautés FR/EN, puis publier avec `publier.ps1 -Deployer`.
     - Le détail est dans `fdroid/README.md`.
8. **Versions suivantes.**
   - Mes idées sont classées en lots (A, B, C…) dans un plan, avec un essai d'abord pour ce qui est risqué.
   - Livraison lot par lot, comme aux étapes 4 et 5.
   - Si un lot est abandonné : revert propre, noté dans git et dans le plan.
   - L'app reste légère.

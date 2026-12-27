# Suivi des anomalies et travaux reportés

Dernière revue : **7 novembre 2026**, après v0.6.0. Les sujets terminés, validés sur la TV par le propriétaire ou abandonnés sont retirés ; leur historique reste dans git et dans les changes archivés. Les numéros déjà attribués ne sont pas réutilisés.

## 18. Cohérence du design system avec la maquette

**Constat** : v0.6.0 a unifié le matériau verre (flou givré Haze partagé, bord et reflets conservés), givré le bouton du héro et branché dock, capsule, menus, bulle de suivi, listes déroulantes des réglages et panneau d'accueil sur `GlassSurface`. La comparaison complète avec la maquette Penpot n'a pas encore été faite composant par composant.

**Piste** : comparer à la maquette les cartes, les modales du suivi (`TrackingModal`) et les lignes des réglages : rayons, ombres, typographie et focus ; corriger les écarts dans le design system plutôt que composant par composant. Faire aussi la passe Penpot du menu d'À suivre pour Ajouter et les actions du compte, prévue dans l'exigence « Menu « Ouvrir avec… » » d'up-next.

## 22. Version pour Fire TV

**Constat** : SygixOs n'est publié que pour Google TV et Android TV. Le propriétaire veut aussi une version pour les Fire TV Stick d'Amazon.

**Piste** : vérifier ce que Fire OS permet à un launcher tiers (devenir l'écran d'accueil, bouton Accueil, permissions, Shizuku et ADB intégré), les apps et les intents disponibles (sources d'À suivre, programmes), puis choisir la forme de la publication : variante de build ou APK commun, sur GitHub ou sur l'Amazon Appstore.

## 23. Publication sur les stores

**Constat** : SygixOs n'est distribué que par les releases GitHub. Le propriétaire veut le publier sur les stores : Google Play (que l'on peut aussi installer avec Aurora Store), et d'autres comme F-Droid ou IzzyOnDroid.

**Piste** : relever les règles de chaque store pour un launcher TV (permissions sensibles, ADB intégré, Shizuku, mise à jour intégrée depuis GitHub, signature) et choisir une variante par store si nécessaire. Préparer les fiches (textes dans les cinq langues, captures TV, politique de confidentialité) et automatiser l'envoi dans le workflow de release.

## 24. Tsuyu comme seul accès avancé

**Constat** : SygixOs propose deux voies automatiques, avec Tsuyu ou en demandant lui-même le débogage de la TV (« Automatique sans Tsuyu »). Le propriétaire veut retirer la seconde dans une prochaine version : le choix serait avec ou sans Tsuyu, certaines fonctions étant désactivées sans lui.

**Piste** : retirer l'ADB intégré (`AdbAccessGateway`, `SwitchingAccess`, `dadb`), les écrans du débogage propres à cette voie et leurs exigences dans `launcher-shell`. Lister les fonctions réservées à Tsuyu (désactiver l'accueil Google TV, réparation automatique, activation automatique du service) et les afficher grisées avec « Nécessite Tsuyu », sans les cacher (choix du propriétaire) ; « Par autorisations » reste la voie sans Tsuyu. Une TV déjà configurée par le débogage garde une fonction pour rétablir l'accueil Google TV, ou propose d'installer Tsuyu pour débloquer le reste (choix du propriétaire). À trancher : les TV où Tsuyu n'est pas disponible.

## 25. Désinstaller une app depuis la grille

**Constat** : l'appui long sur une tuile ouvre déjà un menu (épingler ou retirer du dock, déplacer, cacher), sans moyen de désinstaller l'app. Le propriétaire veut cette action dans le même menu, pour la prochaine version.

**Piste** : ajouter « Désinstaller » en dernier, avec la demande de confirmation d'Android (`ACTION_DELETE`, permission `REQUEST_DELETE_PACKAGES`), sans dépendre de Tsuyu. Le focus passe à la tuile voisine seulement si l'app disparaît vraiment ; une annulation le rend à la même tuile. À trancher : une app du système ne se désinstalle pas, donc action absente ou grisée avec sa raison. Passer par la maquette avant le code.

## 26. Ajouter à la grille une app non détectée

**Constat** : la grille ne montre que les apps qui déclarent une icône pour TV (`LEANBACK_LAUNCHER`). Une app de téléphone installée à la main n'y apparaît donc jamais. Le propriétaire veut pouvoir l'ajouter lui-même, pour la prochaine version.

**Piste** : une entrée « Ajouter une application » ouvre la liste des apps installées absentes de la grille, à partir de leur icône ordinaire (`LAUNCHER`, déjà visible par `<queries>`). Une app ajoutée se comporte comme les autres (dock, déplacer, cacher, désinstaller), s'ouvre par son activité ordinaire, et peut être retirée de la grille sans être désinstallée. Son choix est gardé après une mise à jour de l'app. À trancher : emplacement de l'entrée (fin de la grille ou réglages) et visuel de la tuile, ces apps n'ayant pas de bannière. Passer par la maquette avant le code.

## 27. Petits défauts vus sur l'émulateur avant la v0.7.0

**Constat** :
- juste après un redémarrage de la TV, les noms et bannières des apps restent un moment dans la langue de la TV quand SygixOs en utilise une autre (déjà dans la v0.6.1) ;
- « Rétablir l'accueil Google TV » ne connaît que le premier écran d'accueil relevé : s'il n'est plus actif, l'accueil Google TV est bien réactivé mais SygixOs reste l'écran d'accueil, alors que le texte promet le contraire (déjà dans la v0.6.1) ;
- Bas pressé avant que le panneau d'une touche soit affiché descend d'une ligne dans la liste derrière ;
- à partir de 7 appuis courts par seconde sur Volume, le volume avance par sauts d'environ une seconde. Le volume final est juste, et une autre app de touches fait pareil ;
- dans la grille, les apps jamais déplacées sont triées sans tenir compte des accents : « Écran » passe après « Voyage » ;
- sur une ligne d'app focusée, le fond de l'icône disparaît sur le blanc, alors que la maquette garde un fond sombre.

**Piste** : relire les noms des apps quand Android applique la langue choisie ; choisir l'accueil Google TV quand l'ancien accueil n'est plus actif ; retenir les touches dès l'ouverture du panneau ; décider du volume après le retour de la TV ; trier les noms selon la langue affichée, en sachant que des tuiles changeront de place chez ceux qui n'ont rien déplacé ; donner à l'icône d'une ligne focusée le fond des tuiles.

## 28. Kotlin 2.5, Compose 1.13 et Haze 2.3

**Constat** : CodeQL refuse encore Kotlin 2.5 (versions sous 2.4.30 seulement). Compose 1.13 démarre les tests en mode tactile, ce qui fait échouer 20 tests de focus sans un réglage commun.

**Piste** : une PR à part quand CodeQL accepte Kotlin 2.5, avec un contrôle du verre givré et du défilement sur une TV. Remplacer alors les `runCatching` au résultat ignoré par la forme que demande Kotlin.

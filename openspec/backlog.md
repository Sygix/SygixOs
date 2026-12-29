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

## 28. Kotlin 2.5 et contrôle de Compose 1.13 sur une TV

**Constat** : Kotlin reste en 2.4 parce que CodeQL refuse encore la 2.5 : sa dernière version publiée n'accepte que les versions sous 2.4.30. La prise en charge est fusionnée dans CodeQL, mais pas encore publiée (dernière vérification : 29 décembre 2026). Compose 1.13 et Haze 2.3 sont en place, mais leur verre givré, leurs bordures et leur défilement n'ont pas encore été contrôlés sur une TV.

**Piste** : contrôler ces trois points sur une TV ; une PR à part quand une version publiée de CodeQL accepte Kotlin 2.5. Remplacer alors les `runCatching` au résultat ignoré par la forme que demande Kotlin.

## 29. Ordre de la liste « Ouvrir avec »

**Constat** : cette liste trie les apps selon la langue du système. Les autres listes d'apps suivent la langue de SygixOs.

**Piste** : lui donner la langue affichée, que `TrackingViewModel` connaît déjà.

## 30. Icônes traduites des apps dans le héro et À suivre

**Constat** : quelques apps ont une icône par langue. Dans le héro et À suivre, cette icône reste celle de la langue de la TV après un redémarrage, même si une autre langue est choisie dans SygixOs. Les noms et les bannières suivent déjà la langue choisie.

**Piste** : lire l'icône avec `LocalizedPackages`, comme les bannières, au lieu de `pm.getApplicationIcon` (`AppIconCache` pour le héro, `TvProviderUpNextSource` pour À suivre), et garder en mémoire une icône par langue.

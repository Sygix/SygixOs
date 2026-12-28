# Proposal

## Why
La grille ne montre que les apps prévues pour la TV, et rien dans SygixOs ne permet d'en supprimer une. Une app de téléphone installée à la main reste donc invisible, et désinstaller une app oblige à passer par les réglages d'Android. Le propriétaire veut faire les deux depuis la grille et depuis les réglages de SygixOs, et trouver vite une app dans une longue liste, à la voix si la TV le permet.

Le propriétaire ne veut plus de point coloré devant l'état d'une ligne, mais une fine icône de la couleur du texte, la même partout.

## What Changes
- **Désinstaller** : dernière action du menu d'appui long, dans la grille, le dock et les réglages. Android demande la confirmation, SygixOs n'en ajoute pas. Tsuyu n'est pas nécessaire.
- **App du système** : « Désinstaller » reste visible, grisée, avec la raison « Application du système ».
- **Retour de la demande d'Android** : SygixOs retrouve la même tuile ou la même ligne. Le focus passe à la voisine seulement si l'app a vraiment disparu.
- **Ajouter une application** : une tuile + ferme la grille tant qu'une app installée n'y est pas, non prévue pour la TV ou cachée. Elle ouvre un panneau qui liste ces apps. OK en ajoute une, et sa ligne quitte la liste. Quand il n'y a plus rien à ajouter, la tuile et le panneau disparaissent.
- **Recherche** : à partir de 8 apps, le panneau et la catégorie « Applications » ont un champ de recherche. On y écrit avec le clavier du système, ou on dicte avec un bouton micro, sans ouvrir le clavier.
- **App ajoutée** : elle arrive en fin de grille et se comporte comme les autres (ouvrir, déplacer, épingler, désinstaller). « Retirer de la grille » remplace « Cacher ».
- **Réglages** : la catégorie « Applications cachées » devient « Applications ». Elle a la recherche, ouvre le même panneau, et montre les apps cachées puis celles de la grille, chacune avec un switch « dans la grille » et le menu d'appui long.
- **Contenus retirés d'À suivre** : ils passent dans la catégorie « Écran d'accueil », avec les mêmes règles.
- **Mise à jour par app** : un changement sur une app ne met à jour que ses éléments, sans relire toute la grille.
- **État d'une ligne** : « Fait », « En cours… », « Échec »… perdent leur point coloré, et « Échec » son texte rouge. Une fine icône de la couleur du texte précède un état terminé, en cours ou en problème ; les autres n'ont que leur texte. Un seul composant du design system sert à tous les écrans : parcours et panneau du launcher principal, « Écran d'accueil » et « Télécommande ».

## Capabilities

### New Capabilities
- `search-field` : champ de recherche commun, recherche d'une application, dictée sans clavier, permission du micro et touche de recherche. Une capability à part, car le composant n'appartient ni à la grille ni aux réglages et servira à d'autres listes.

### Modified Capabilities
- `launcher-shell` : « Grille d'apps » (contenu, menu, détection), « Navigation 3 paliers » et « Focus d'une app disparue » (tuile d'ajout), « Persistance de la grille » (apps ajoutées). Nouvelles exigences « Désinstaller une application », « Retour d'une demande de désinstallation », « Ajouter une application à la grille », « Panneau d'ajout d'applications », « Applications ajoutées », « Mise à jour de la grille par application » et « État de ligne » ; « Écrans du débogage » et « Configuration automatique de l'écran d'accueil » y renvoient au lieu de décrire un point coloré.
- `settings` : « Catégorie « Applications » » et « Contenus retirés dans « Écran d'accueil » » remplacent « Applications cachées » ; « Page de réglages », « Catégorie « Écran d'accueil » » et « Réglages du launcher système » suivent ce déplacement, la dernière avec « État de ligne » ; « Apps sources » liste aussi les apps ajoutées ; « Cacher une application » ne s'applique pas à elles.
- `ui-testing` : « Navigation D-pad des trois zones » (grille sans app) et « Couverture du style tvOS » (actions du menu, sélecteurs). « Couverture de la catégorie « Applications » » et « Couverture des contenus retirés d'À suivre » remplacent « Couverture du volet Applications cachées ». Nouvelles exigences « Sélecteurs des applications de la grille », « Couverture de la désinstallation », « Couverture de l'ajout d'applications » et « Couverture de la recherche et de la dictée ». « Sélecteurs de l'écran d'accueil » et « Couverture du parcours avec Tsuyu » suivent « État de ligne ».
- `tsuyu-access` : « Téléchargement vérifié de Tsuyu », « Installation de Tsuyu par le système » et « États de Tsuyu » renvoient à « État de ligne ».

`up-next` et `watch-tracking` ne changent pas : ils parlent de « Réafficher » sans dire où.

Dépendances : `remote-button-mapping`, archivé avant. Les deux modifient « Page de réglages », « États de Tsuyu » et « Couverture du parcours avec Tsuyu » : les deltas de ce change partent du texte de l'autre. Sa liste « Ouvrir une application » contient déjà toutes les apps de la grille, donc les apps ajoutées, et une action choisie pour la touche de recherche passe avant la dictée. Aucune dépendance envers les groupes restants de `code-refactor` ; `design.md` dit comment les deux se partagent l'événement par paquet.

## Non-goals
- Désinstaller sans la confirmation d'Android, ou plusieurs apps à la fois.
- Retirer les mises à jour d'une app du système, ou la désactiver : cela demande un accès privilégié.
- Installer une app depuis SygixOs.
- Adapter une app de téléphone à la télécommande (pointeur, touches simulées).
- Choisir l'image ou le nom d'une app ajoutée.
- Ajouter la même app deux fois, ou plusieurs de ses activités.
- Gérer les apps d'un autre profil Android.
- Mettre une recherche dans les autres listes (« Apps sources », « Ouvrir une application ») : le composant est prêt pour elles. La recherche de contenus reste en P8.
- Changer la pastille bleue de mise à jour, les coches des listes de choix ou les détails sous un titre : seul l'état au bout d'une ligne change.
- Commander SygixOs à la voix, écouter en permanence, ou reconnaître la voix sans le service de la TV.
- Prévenir avant de désinstaller Tsuyu : ses fonctions s'arrêtent déjà proprement. Le retrait de l'ADB intégré (backlog, point 24) devra garder un moyen de rétablir l'accueil Google TV sans Tsuyu.

## Questions ouvertes
Aucune.

## Impact
- Code : lecture des apps installées, catalogue et préférences de la grille, menu d'une app, grille et règles de focus, nouveau panneau, champ de recherche et dictée, catégories « Applications », « Écran d'accueil » et « Apps sources », état au bout des lignes, textes dans les cinq langues.
- Manifeste : `REQUEST_DELETE_PACKAGES`, accordée à l'installation ; `RECORD_AUDIO`, demandée seulement pour dicter ; micro déclaré non obligatoire ; services de reconnaissance ajoutés à `<queries>`, qui couvre déjà les icônes ordinaires. `QUERY_ALL_PACKAGES` n'est pas nécessaire.
- Données : deux clés de plus dans les préférences du launcher, les apps ajoutées et la dernière liste d'apps à icône ordinaire ; les choix existants sont conservés, sans migration. Rien de la dictée n'est enregistré.
- Aucune nouvelle dépendance.
- README : grille, menu d'appui long, réglages, recherche et dictée, contenus retirés, feuille de route.

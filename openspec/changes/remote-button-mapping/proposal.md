# Proposal

## Why
Les boutons d'une télécommande (Netflix, Guide, Source, touches de couleur…) sont figés par le constructeur, et plusieurs ne font plus rien une fois l'accueil Google TV désactivé pour SygixOs : Réglages et Guide/CH sur la TV de référence, Source, Réglages et les boutons d'applications sur une Google TV Thomson. L'utilisateur veut que chaque bouton marche dès l'installation comme prévu, et pouvoir lui donner une autre action, sans installer une application de remappage à côté du launcher.

## What Changes
- Par défaut, chaque touche garde sa fonction d'origine : le bouton Netflix ouvre Netflix, partout, sans réglage. SygixOs affiche cette fonction quand la TV permet de la connaître.
- Une touche qui ne fait plus rien une fois l'accueil Google TV désactivé reçoit par défaut l'action équivalente : Réglages ouvre les réglages Android, Guide la TV en direct, Source le choix de la source, un bouton d'application connu son application. Elle s'affiche et se modifie comme une touche réglée par l'utilisateur. Dans le doute sur l'état d'une touche, SygixOs n'y touche pas.
- À côté d'une autre application de touches déjà active, SygixOs n'agit que sur les touches réglées dans SygixOs.
- Nouveau panneau « Choix de la source » de SygixOs, pour les TV qui n'en ont plus : TV en direct, ports HDMI et autres entrées, par-dessus l'application en cours.
- Nouvelle catégorie de réglages « Télécommande » : la liste des touches avec leur action, l'ajout d'une touche en appuyant dessus, le choix d'une autre action et le retour à la fonction d'origine, touche par touche ou pour toutes.
- Actions proposées : ouvrir une application, un écran de SygixOs (accueil, À suivre, applications, réglages), reprendre la lecture du premier programme d'À suivre, une fonction de la TV (réglages Android, choix de la source, chaque entrée HDMI, TV en direct, veille, lecture/pause, muet, assistant), ne rien faire. Seules celles que la TV accepte sont proposées.
- Le choix s'applique partout : dans SygixOs et dans toutes les applications. Une touche a une seule action, au relâchement ; un appui long vaut un appui court.
- Une touche que la TV garde pour elle (volume, Marche/arrêt, assistant, d'autres selon la marque) est signalée avec sa raison quand l'utilisateur la presse pour la régler.
- Le service d'accessibilité existant, limité à Home, traite aussi les touches qui ont une action. Il ne lit toujours aucun écran et n'enregistre aucun appui. Ses textes, qui promettent de ne lire que la touche Home, sont corrigés.
- Volume reste intact : une aide des touches, lancée par Tsuyu, garde le défilement de Volume maintenu pendant que SygixOs traite les autres touches. Elle ne regarde que Volume + et −. Sans Tsuyu, SygixOs n'intercepte aucune touche nouvelle et le remappage est affiché « Nécessite Tsuyu ».
- L'accueil Google TV étant désactivé et Tsuyu actif, SygixOs active ce service une fois : juste après la désactivation, ou au premier lancement après la mise à jour. Rétablir l'accueil Google TV le retire, sauf si l'utilisateur a réglé des touches.

## Capabilities

### New Capabilities
- `remote-buttons` : identité et fonction d'origine d'une touche, remappage par défaut, autre application de touches, choix de la source, actions, touches réglables ou non, ajout d'une touche, volume et manettes préservés, conservation des choix, service nécessaire et confidentialité.

### Modified Capabilities
- `settings` : « Page de réglages » gagne la catégorie « Télécommande » ; nouvelles exigences « Catégorie « Télécommande » » et « Choix de l'action d'une touche ».
- `launcher-shell` : « Retour Home par le service d'accessibilité » (le service ne se limite plus à Home), « Désactivation de l'accueil d'origine » (activation du service après une désactivation réussie), « Rétablissement de l'accueil d'origine » et « Opérations privilégiées limitées » (retrait de ce service), « Page Par autorisations » (un réglage posé par SygixOs ne compte pas comme une autorisation de l'utilisateur), « Détails des modifications » (texte de la ligne « Touche Home »).
- `ui-testing` : nouvelles exigences « Sélecteurs de la télécommande » et « Couverture de la télécommande ».
- `tsuyu-access` : nouvelle exigence « Aide des touches par Tsuyu ». « Réparation automatique » couvre le service d'accessibilité, qui garde son identité, dès que son activation par Tsuyu est enregistrée dans « Détails des modifications ».

Dépendances : le lot 1 de `code-refactor`. Son groupe 3 (socle) passe avant le service et les actions, son groupe 4 (réglages) avant l'interface, pour ne pas les écrire deux fois. La maquette peut commencer tout de suite.

## Non-goals
- Double appui et action distincte pour l'appui long : une seule action par touche, décision du propriétaire.
- Réglages différents selon l'application au premier plan : ils demanderaient de lire les fenêtres, ce que le service ne fait pas.
- Croix directionnelle, OK, Retour et Home : ils pilotent SygixOs et ne se règlent pas.
- Volume, Marche/arrêt, assistant et touches que la TV garde pour elle : Android 14 ne les transmet à aucun service d'accessibilité. Les récupérer demanderait de modifier le système.
- Lire toutes les touches par un processus privilégié : il verrait tous les appuis. L'aide des touches ne regarde que deux touches et ne transmet rien.
- Remapper sans Tsuyu : filtrer sans l'aide casse Volume maintenu sur une partie des TV.
- Simuler une touche dans une autre application (macros, raccourcis) : même raison.
- Revenir à l'application précédente : il faudrait lire l'usage des applications ou les fenêtres.
- Renommer les entrées ou afficher un aperçu de l'image dans « Choix de la source ».
- Sauvegarde et transfert des choix entre TV.

## Questions ouvertes
Aucune.

## Impact
- Code : service d'accessibilité et son filtre, nouveau stockage local des choix, lecture de la table des touches du firmware, liste des touches connues par marque, exécution des actions, panneau des sources, catégorie de réglages, séquence de désactivation de l'accueil d'origine, textes dans les cinq langues.
- Manifeste : déclarations de visibilité pour les applications qui traitent les touches et les sources, une activité pour le panneau des sources ; aucune nouvelle permission.
- Aucune nouvelle dépendance.
- README : « Remote button remapping » passe des projets aux fonctions, avec les touches que la TV garde pour elle et le besoin de Tsuyu.
- Livraison : version candidate publiée d'abord, la TV et sa télécommande n'étant pas disponibles pendant le développement.

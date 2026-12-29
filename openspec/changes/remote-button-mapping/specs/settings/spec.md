# Spec Delta

## ADDED Requirements

### Requirement: Catégorie « Télécommande »
La catégorie « Télécommande » SHALL afficher l'en-tête des autres catégories (titre « Télécommande », description « Choisissez ce que fait chaque touche, dans SygixOs et dans toutes les applications. »), puis « Ajouter une touche », les touches connues avec leur action, et « Rétablir toutes les touches » si au moins un choix existe. Les règles des touches viennent de `remote-buttons`. Quatre situations, une seule à la fois : Tsuyu nécessaire, touches à activer, liste, TV non compatible.

#### Scenario: contenu
- **WHEN** le service est connecté et que la catégorie est affichée
- **THEN** « Ajouter une touche » vient en premier, puis une ligne par touche réglable de la table du firmware, par touche remappée par défaut et par touche ajoutée ou réglée, chacune avec son nom et, en texte secondaire, son action : « Netflix · d'origine », « Fonction d'origine », « Sans effet » ou son action, comme « Réglages Android » ou « Ouvrir Jellyfin » ; sous la liste, un texte non focalisable indique que la TV garde pour elle le volume, Marche/arrêt, l'assistant et d'autres touches selon la marque

#### Scenario: touche remappée par défaut
- **WHEN** la liste ou le panneau montre une touche remappée par défaut (`remote-buttons`)
- **THEN** ligne et panneau sont ceux d'une touche réglée par l'utilisateur : son action en texte secondaire et la même action cochée, sans autre mention

#### Scenario: touches signalées en premier
- **WHEN** des touches sont « Sans effet » ou visent une cible absente
- **THEN** leurs lignes précèdent les autres, qui suivent l'ordre du nom affiché

#### Scenario: chargement
- **WHEN** les choix ou la table des touches ne sont pas encore lus
- **THEN** « Ajouter une touche » est affichée et focalisable, avec « Chargement… » sous elle ; la liste apparaît sans déplacer le focus

#### Scenario: aucune touche connue
- **WHEN** la table est absente ou illisible, qu'aucune touche n'est remappée et qu'aucune n'a été ajoutée
- **THEN** le volet affiche « Ajouter une touche » et le texte « Appuyez sur une touche de la télécommande pour la régler. », sans message d'erreur

#### Scenario: choix impossibles à lire ou à enregistrer
- **WHEN** la lecture ou l'écriture des choix échoue
- **THEN** le volet affiche « Vos choix n'ont pas pu être lus » avec « Les touches gardent leur action de départ. », ou « Votre choix n'a pas pu être enregistré », et « Réessayer » ; aucune ligne n'affiche un choix qui n'est pas enregistré

#### Scenario: Tsuyu nécessaire
- **WHEN** Tsuyu n'est pas « Actif »
- **THEN** le volet montre la ligne « Installer Tsuyu », « Mettre à jour Tsuyu », « Démarrer Tsuyu » ou « Autoriser SygixOs dans Tsuyu » selon « États de Tsuyu » (`tsuyu-access`), où OK ouvre l'écran correspondant ; « Ajouter une touche », grisée et non focalisable, avec « Nécessite Tsuyu » ; et le texte « Tsuyu permet à SygixOs de reconnaître les touches sans gêner le volume. Il n'enregistre aucun appui. Sans Tsuyu, chaque touche garde sa fonction d'origine. »

#### Scenario: touches à activer
- **WHEN** Tsuyu est « Actif » et que les touches ne sont pas actives : jamais activées, désactivées, ou service arrêté par la TV
- **THEN** le volet ne montre que la ligne « Activer les touches de la télécommande » et le texte « SygixOs reconnaît les touches avec Tsuyu et son service d'accessibilité. La touche Home ouvrira aussi SygixOs. Il ne lit jamais l'écran et n'enregistre aucun appui. » ; la ligne affiche « À faire », « En attente… » jusqu'à la connexion du service, dans un délai borné, ou « Échec » avec « OK : réessayer » après un essai manqué, en gardant le focus ; quitter la page n'arrête pas l'essai en cours, et un échec est oublié à la visite suivante ; OK active ou relie toujours le service par Tsuyu, sans ouvrir de réglage Android ; les choix existants sont conservés

#### Scenario: TV non compatible
- **WHEN** Tsuyu est « Indisponible sur cette TV » et ne répond pas, ou que cette TV refuse l'aide des touches
- **THEN** la ligne est « Indisponible » avec « Cette TV ne permet pas de changer les touches sans gêner le volume. », OK sans effet, et « Ajouter une touche » reste grisée avec « Indisponible sur cette TV », jamais « Nécessite Tsuyu »

#### Scenario: touches en pause
- **WHEN** une manette connectée suspend le filtrage (`remote-buttons`)
- **THEN** un message non focalisable sous l'en-tête indique « Manette connectée » et « Les touches réglées sont en pause jusqu'à sa déconnexion. », sans déplacer le focus

#### Scenario: autre application de touches
- **WHEN** une autre application de touches suspend le remappage par défaut (`remote-buttons`)
- **THEN** un message non focalisable sous l'en-tête, après celui de la manette, indique « <application> gère déjà des touches » et « Réglez chaque touche dans une seule des deux applications. » ; les touches qui seraient remappées par défaut ou « Sans effet » affichent « Laissée à <application> » à leur place habituelle et restent réglables ; avec plusieurs applications, le message et les lignes nomment la première dans l'ordre alphabétique

#### Scenario: état relu au retour
- **WHEN** SygixOs revient au premier plan, ou qu'une application est installée, supprimée, activée ou désactivée pendant que la catégorie est affichée
- **THEN** l'état du service, la fonction d'origine et la cible de chaque ligne sont recalculés, sans déplacer le focus

#### Scenario: navigation D-pad
- **WHEN** droite est pressé sur la catégorie « Télécommande »
- **THEN** le focus va sur la première ligne ; haut et bas parcourent les lignes sans boucler, la liste défile pour garder la ligne visible ; droite ne fait rien ; gauche revient à la catégorie ; Retour ferme les réglages selon « Page de réglages »

#### Scenario: rétablir toutes les touches
- **WHEN** l'utilisateur presse OK sur « Rétablir toutes les touches »
- **THEN** le dialogue « Rétablir toutes les touches ? » dit « Vos choix seront effacés et chaque touche retrouvera son action de départ. », avec « Annuler » focalisé ; après « Rétablir », la ligne disparaît et le focus va sur la dernière touche de la liste ; après « Annuler » ou Retour, rien ne change et la ligne garde le focus

#### Scenario: ligne focalisée disparue
- **WHEN** la ligne focalisée disparaît, par exemple après la désactivation du service
- **THEN** le focus va sur la ligne la plus proche, ou sur la catégorie si le volet n'a plus de ligne

### Requirement: Choix de l'action d'une touche
OK sur une touche SHALL ouvrir par-dessus les réglages un panneau à son nom avec, dans cet ordre : « Fonction d'origine », « Ouvrir une application », « Écran de SygixOs », « Reprendre la lecture », « Fonction de la TV » et « Ne rien faire ». L'action active SHALL porter une coche et recevoir le focus. Les entrées qui mènent à une liste SHALL l'ouvrir dans le même panneau.

#### Scenario: choix direct
- **WHEN** l'utilisateur presse OK sur « Fonction d'origine », « Reprendre la lecture » ou « Ne rien faire »
- **THEN** le choix est enregistré, le panneau se ferme et la ligne de la touche a le focus avec sa nouvelle action

#### Scenario: choix dans une liste
- **WHEN** l'utilisateur presse OK sur « Ouvrir une application », « Écran de SygixOs » ou « Fonction de la TV », puis sur un élément
- **THEN** la liste s'ouvre avec le focus sur l'élément actif, sinon sur le premier ; l'élément choisi est enregistré, le panneau se ferme et la ligne de la touche a le focus

#### Scenario: retour dans le panneau
- **WHEN** Retour est pressé dans une liste, puis dans le panneau
- **THEN** la liste revient au panneau avec le focus sur l'entrée qui l'a ouverte, puis le panneau se ferme sans rien changer et la ligne de la touche a le focus

#### Scenario: bords du panneau
- **WHEN** le focus est sur la première ou la dernière entrée du panneau ou d'une liste
- **THEN** haut et bas ne bouclent pas ; gauche et droite ne font rien

#### Scenario: retirer une touche ajoutée
- **WHEN** le panneau est ouvert sur une touche ajoutée par l'utilisateur, ni dans la table du firmware ni remappée par défaut
- **THEN** il contient aussi « Retirer de la liste », en dernier ; OK efface la touche et son choix, et le focus va sur la ligne la plus proche

#### Scenario: identifiant de la touche
- **WHEN** le panneau d'une touche est ouvert
- **THEN** il affiche en petit le code Android et le code matériel de la touche, pour qu'un utilisateur puisse signaler un bouton sans autre outil

#### Scenario: attente d'un appui
- **WHEN** l'utilisateur presse OK sur « Ajouter une touche »
- **THEN** un panneau affiche « Appuyez sur la touche à régler », le temps restant et l'aide « Retour : annuler » ; une touche réglable ouvre son panneau d'actions, et la fermeture de celui-ci rend le focus à la ligne de cette touche ; Retour ferme le panneau et rend le focus à « Ajouter une touche »

#### Scenario: attente terminée sans touche
- **WHEN** le panneau d'ajout propose « Réessayer » et « Fermer »
- **THEN** « Réessayer » a le focus ; gauche et droite passent de l'un à l'autre sans boucler, haut et bas ne font rien ; « Fermer » ou Retour rend le focus à « Ajouter une touche »

#### Scenario: touche Home pendant le choix
- **WHEN** Home est pressé pendant le choix d'une action ou l'attente d'un appui
- **THEN** le panneau et les réglages se ferment selon « Touche Home avec SygixOs au premier plan » de `launcher-shell`, sans changer le choix enregistré

## MODIFIED Requirements

### Requirement: Page de réglages
Les réglages SHALL conserver deux volets plein écran, leur fond et leurs pilules sans zoom, accueil masqué sans perdre son état. Une catégorie Télécommande SHALL accueillir les touches de la télécommande. Une catégorie Suivi de visionnage SHALL accueillir le compte et ses réglages. Une catégorie Langue SHALL précéder À propos. Les panneaux ouverts SHALL recevoir Retour avant la page ; navigation et restauration SHALL conserver les comportements existants.

#### Scenario: structure
- **WHEN** les réglages s'ouvrent
- **THEN** les catégories sont Apps sources, Applications, Écran d'accueil, Télécommande, Suivi de visionnage, Langue et À propos ; la première a le focus et son contenu est à droite

#### Scenario: changement de catégorie
- **WHEN** haut/bas est pressé à gauche puis droite
- **THEN** la catégorie active et son contenu changent ; droite atteint le premier contrôle du volet ; gauche revient à la catégorie, sauf depuis un panneau ou une liste actifs, ou depuis le bouton micro, qui rend le champ de recherche

#### Scenario: navigation rapide entre catégories
- **WHEN** haut/bas est maintenu ou répété sur les catégories
- **THEN** le focus passe aussitôt d'une catégorie à l'autre au rythme des touches, sans attendre le contenu de droite ; ce contenu suit sans bloquer la navigation et montre la catégorie focusée une fois la rafale terminée ; les pilules suivent « répétition de touche » de « Focus tvOS » (`launcher-shell`)

#### Scenario: retour
- **WHEN** Retour est pressé
- **THEN** une liste ou un panneau actif se ferme d'abord avec restauration de son contrôle ; dans le volet, une dictée s'arrête puis une recherche s'efface d'abord (search-field) ; sinon les réglages ferment sur le héro focusé et sa lecture reprend à la position conservée

#### Scenario: accueil masqué
- **WHEN** les réglages sont affichés
- **THEN** aucun élément du home n'est dessiné ni focusable dessous ; panneaux et listes utilisent les réglages comme arrière-plan, selon leur matériau

#### Scenario: retour immédiat
- **WHEN** les réglages sont quittés par Retour ou Home au premier plan
- **THEN** visuel, titre et bouton du héro reviennent sans mascotte, écran noir ou fondu d'entrée ; sa vidéo reprend sans rechargement sauf libération pendant un passage en arrière-plan

#### Scenario: fond
- **WHEN** les réglages s'ouvrent
- **THEN** leur fond reste celui de la zone grille

#### Scenario: focus d'une ligne
- **WHEN** une ligne prend le focus
- **THEN** elle devient une pilule claire à texte et icônes sombres sans zoom, halo ou verre, sans changer son rectangle ; les lignes au repos n'ont pas de fond, sauf le champ de recherche, son bouton micro, « Ajouter une application » et « Tout réafficher », qui gardent un fond discret

#### Scenario: catégorie active, focus à droite
- **WHEN** le focus est à droite
- **THEN** la catégorie active garde sa pilule grise et son texte blanc, les autres catégories sans fond

#### Scenario: vignette des lignes d'apps
- **WHEN** une ligne d'app est affichée
- **THEN** elle garde la vignette 16:9, bannière sinon icône centrée sur le fond sombre des tuiles, ligne focusée ou non ; le fournisseur de suivi n'est pas ajouté à la liste des applications

**Détails.** — Le focus des catégories, lignes, contenus, dépliages, contrôles et actions reprend la pilule claire sans zoom, halo ou verre, et l'état marqué de la catégorie active. Les parcours de connexion et pays respectent cette base et leur navigation propre ; les autres catégories ne changent pas de règles.

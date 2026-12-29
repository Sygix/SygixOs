# Spec Delta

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

### Requirement: Apps sources
« Apps sources » SHALL lister uniquement les apps TV installées et les apps ajoutées à la grille, avec un switch Apple activé par défaut pour leur contribution au héro, Top Shelf et Up Next. Les compteurs SHALL couvrir tous leurs programmes du TV Provider, avec une seule observation active réglages ouverts, en pause hors premier plan et recomptage au retour ; tri, focus et comptage SHALL suivre les scénarios ci-dessous.

#### Scenario: présentation
- **WHEN** la catégorie « Apps sources » est affichée
- **THEN** la description du volet est « Choisissez les applications qui alimentent le héro, le Top Shelf et À suivre. », aucune ligne de contenu retiré n'y figure, et chaque ligne montre l'icône de l'app, son nom et sous le nom des informations sur l'app dont le nombre de programmes publiés dans le TV Provider, avec à droite de la ligne un toggle switch

#### Scenario: tri par contenu publié
- **WHEN** la catégorie est affichée avec des apps publiant respectivement 12, 0, 3 et 0 programmes
- **THEN** l'ordre est : l'app à 12, l'app à 3, puis les deux apps à 0 par ordre alphabétique

#### Scenario: compteurs prêts à l'entrée
- **WHEN** l'utilisateur entre dans la catégorie « Apps sources » alors qu'un comptage, lancé à une ouverture précédente des réglages, est déjà connu
- **THEN** la liste s'affiche directement triée par les derniers compteurs connus, sans passage par l'ordre alphabétique ni retri ultérieur tant que la catégorie reste active ; le comptage lancé à l'ouverture met seulement à jour les nombres affichés

#### Scenario: compteurs en retard
- **WHEN** l'utilisateur entre dans la catégorie « Apps sources » avant l'arrivée du tout premier comptage, lancé à la première ouverture des réglages, puis ce comptage arrive alors que le focus est sur une ligne
- **THEN** la liste s'affiche d'abord par ordre alphabétique, puis elle est retriée une seule fois par compteur à l'arrivée du comptage ; le focus reste sur la même app, à sa nouvelle position ; les émissions suivantes mettent seulement à jour les nombres affichés, sans retri

#### Scenario: app qui ne publie que du Watch Next
- **WHEN** une app ne publie aucun `PreviewPrograms` mais publie des `WatchNextPrograms`
- **THEN** son compteur affiché est le nombre de ses `WatchNextPrograms`, supérieur à 0, et elle est triée parmi les apps à compteur non nul selon ce nombre, jamais parmi les apps à 0

#### Scenario: égalité de compteur
- **WHEN** deux apps publient le même nombre de programmes, supérieur à 0
- **THEN** elles sont départagées par ordre alphabétique de leur nom dans la langue affichée (sans tenir compte des accents ni des majuscules), à leur place dans la partie des apps à compteur non nul

#### Scenario: compteurs mis à jour dans la catégorie
- **WHEN** un compteur change (programme `PreviewPrograms` ou `WatchNextPrograms` publié ou retiré dans le TV Provider) alors que la catégorie « Apps sources » est active
- **THEN** le nombre affiché sur la ligne se met à jour sur place, aucune ligne ne change de position et le focus reste sur la même ligne (hors le retri unique du scénario « compteurs en retard »)

#### Scenario: nouvel ordre à la prochaine entrée
- **WHEN** l'utilisateur quitte la catégorie (autre catégorie ou fermeture des réglages) puis y revient après un changement de compteur
- **THEN** l'ordre est recalculé avec les compteurs connus à cette nouvelle entrée

#### Scenario: comptage en pause en arrière-plan
- **WHEN** les réglages sont fermés, ou le launcher passe en arrière-plan (une autre app au premier plan), et qu'une app publie ou retire des programmes pendant ce temps
- **THEN** l'observation du TV Provider pour les compteurs est arrêtée : aucune lecture des compteurs n'a lieu tant que les réglages restent fermés ou que le launcher reste en arrière-plan ; les derniers compteurs connus sont conservés

#### Scenario: nouveau comptage au retour au premier plan
- **WHEN** le launcher revient au premier plan réglages ouverts, ou que les réglages sont ouverts
- **THEN** un nouveau comptage est lancé aussitôt et l'observation reprend ; les nombres affichés se mettent à jour sur place, la prochaine entrée dans « Apps sources » ordonne la liste avec ce comptage, et une catégorie « Apps sources » déjà active garde son ordre (aucun retri : le retri unique du scénario « compteurs en retard » ne concerne que le tout premier comptage)

#### Scenario: aucun compteur disponible
- **WHEN** le comptage ne peut rien lire (TV Provider absent ou permission refusée)
- **THEN** toutes les apps sont considérées à 0 et listées par ordre alphabétique, y compris après l'arrivée du comptage vide, sans erreur visible ni crash ; le switch de chaque ligne reste utilisable

#### Scenario: bascule
- **WHEN** l'utilisateur presse OK sur une ligne
- **THEN** le switch bascule avec l'animation Apple, l'effet est immédiat : les programmes de l'app disparaissent ou réapparaissent dans le héro, le Top Shelf et la rangée Up Next sans redémarrage, et l'état est persisté (DataStore) ; la bascule ne change pas la position de la ligne (le tri ne dépend pas de l'état du switch) et le focus reste sur la ligne

#### Scenario: app ajoutée à la grille
- **WHEN** une app est ajoutée à la grille, désactivée ici, retirée de la grille, puis ajoutée de nouveau
- **THEN** elle est listée comme une app TV, switch activé au premier ajout ; retirée de la grille, elle n'est plus listée et ses programmes restent écartés ; ajoutée de nouveau, elle est listée avec son switch désactivé

**Détails.** — Compteurs des sources : Les compteurs SHALL compter tous les PreviewPrograms et WatchNextPrograms par app à l'ouverture des réglages, non à l'affichage de l'accueil, par l'unique observation existante sans seconde lecture. Elle SHALL réagir aux deux tables tant que les réglages sont ouverts, s'arrêter réglages fermés ou en arrière-plan sans relecture, conserver ses valeurs puis recompter aussitôt au retour au premier plan réglages ouverts. Cas « comptage partagé et cycle de vie » : quand les réglages s'ouvrent ou se ferment, ou que le launcher passe en arrière-plan ou revient, les scénarios de compteurs de « Apps sources », y compris Watch Next seul et aucun compteur disponible, s'appliquent. — Tri stable des sources : À chaque entrée de catégorie, les apps SHALL être triées : compteur > 0 décroissant, égalité par nom sans casse, puis zéros par nom. Sans premier comptage, alphabet puis un seul retri à son arrivée, focus par app, pas position. Ensuite les nombres seuls SHALL changer, ordre figé jusqu'à nouvelle entrée ; un aller-retour entre volets ne recalcule pas. Cas « compteurs en retard ou actualisés » : quand un compteur arrive dans la catégorie, « compteurs en retard », « compteurs mis à jour dans la catégorie » et « nouvel ordre à la prochaine entrée » de « Apps sources » s'appliquent sans saut sous le focus.

### Requirement: Cacher une application
Le menu contextuel d'une tuile SHALL offrir une option « Cacher » en plus des autres actions (épingler/retirer du dock, déplacer, désinstaller), sauf sur une app ajoutée par l'utilisateur, qui a « Retirer de la grille » à la place ; une app cachée disparaît de la grille et du dock. Chaque masquage SHALL être daté (instant du masquage) et cette date SHALL être persistée avec l'app cachée ; les apps cachées avant l'introduction de la date restent cachées, sans date.

#### Scenario: action cacher
- **WHEN** l'utilisateur choisit « Cacher » dans le menu contextuel (appui long sur OK)
- **THEN** l'app disparaît de la grille et du dock (épinglage éventuel retiré), sans confirmation supplémentaire, et l'état est persisté (DataStore) avec la date du masquage

#### Scenario: portée du masquage
- **WHEN** une app est cachée
- **THEN** elle n'apparaît plus ni dans la grille ni dans le dock ; sa contribution au héro, au Top Shelf et à Up Next reste régie uniquement par les apps sources

#### Scenario: réinstallation
- **WHEN** une app cachée est réinstallée ou mise à jour
- **THEN** elle reste cachée jusqu'à ce que l'utilisateur la réaffiche, dans les réglages ou par le panneau d'ajout (launcher-shell), avec sa date de masquage inchangée

#### Scenario: nouveau masquage d'une app réactivée
- **WHEN** une app réactivée est cachée à nouveau
- **THEN** la date persistée est celle du nouveau masquage

#### Scenario: compatibilité de lecture
- **WHEN** le launcher démarre avec des apps cachées enregistrées par une version antérieure (ensemble sans date)
- **THEN** ces apps restent cachées (grille et dock), sont listées sans date dans le groupe « Cachées » d'« Applications », et aucune donnée n'est perdue ni réécrite au démarrage

#### Scenario: app ajoutée par l'utilisateur
- **WHEN** le menu contextuel s'ouvre sur une app ajoutée à la grille
- **THEN** « Cacher » est absent et « Retirer de la grille » suit « Applications ajoutées » de launcher-shell ; l'app retirée ne figure pas dans le groupe « Cachées »

### Requirement: Catégorie « Écran d'accueil »
Avant À propos, `SettingsCategory.HOME_SCREEN` SHALL suivre 7.7 : titre « Écran d'accueil » en `headlineSmall`, description « Choisissez ce qu'affiche l'accueil de SygixOs. » en `bodyMedium` blanc 60 %, espacements des autres catégories. Les lignes SHALL garder `Dimens.SettingsRowCorner`, minimum `Dimens.SettingsRowHeight`, retraits Apps sources et focus standard ; afficher À suivre, sa position, « Mouvement des visuels », contenus retirés, autres réglages, sans changer le focus initial.

#### Scenario: en-tête du volet
- **WHEN** la catégorie « Écran d'accueil » est active
- **THEN** le volet droit affiche le titre « Écran d'accueil », la description « Choisissez ce qu'affiche l'accueil de SygixOs. », puis la ligne « Afficher À suivre », la ligne « Position d'À suivre » et la ligne « Mouvement des visuels », suivies de « Contenus retirés dans « Écran d'accueil » » s'il y en a, avec le même en-tête et les mêmes espacements que les autres catégories

#### Scenario: lignes de la catégorie
- **WHEN** une ligne de la catégorie est affichée, avec ou sans le focus
- **THEN** son rectangle a la même hauteur minimale et les mêmes retraits que les lignes d'« Apps sources », et son libellé est en `TextStyles.Row` au repos et `TextStyles.RowFocused` au focus

### Requirement: Réglages du launcher système
Après les réglages de l'accueil et les contenus retirés, « Launcher système » non focusable SHALL précéder la seule ligne « Configurer SygixOs comme launcher principal », ouvrant le panneau de launcher-shell (9.14/9.15/8.21) puis retrouvant le focus. Ces réglages ne SHALL figurer sur aucune autre ligne/catégorie. Focus sans zoom et D-pad standard SHALL sauter l'intertitre, sans boucle ni effet droite ; état et détail SHALL suivre les scénarios ci-dessous, relus à chaque retour.

#### Scenario: emplacement
- **WHEN** l'utilisateur ouvre la catégorie « Écran d'accueil »
- **THEN** le volet droit présente, dans cet ordre, « Afficher À suivre », « Position d'À suivre », « Mouvement des visuels », le groupe « Retirés d'À suivre » s'il existe, l'intertitre « Launcher système » et « Configurer SygixOs comme launcher principal » avec son détail et son état ; le focus initial reste sur « Afficher À suivre » ; aucune ligne « SygixOs comme écran d'accueil », « Remplacer le launcher », « Démarrer à l'allumage » ou « Retour à l'accueil » n'existe

#### Scenario: navigation D-pad de la ligne P5
- **WHEN** le focus est sur l'élément focusable qui précède l'intertitre, « Mouvement des visuels » sans contenu retiré, et l'utilisateur presse bas, puis bas encore, puis remonte par haut, redescend, presse droite, puis gauche
- **THEN** le focus passe à « Configurer SygixOs comme launcher principal » (l'intertitre n'est jamais focalisé), puis y reste (dernière ligne, sans boucle) ; il remonte jusqu'à « Afficher À suivre », redescend ; droite ne fait rien ; gauche rend le focus au volet des catégories, sur « Écran d'accueil » ; Retour depuis la ligne ferme les réglages (« Page de réglages », scénario « retour »)

#### Scenario: ouverture du parcours
- **WHEN** l'utilisateur presse OK sur « Configurer SygixOs comme launcher principal »
- **THEN** le panneau « Launcher principal » s'affiche par-dessus la page de réglages ; à sa fermeture, la page de réglages est toujours ouverte sur « Écran d'accueil » et la ligne a le focus avec son état et son détail recalculés

#### Scenario: synthèse partielle
- **WHEN** la voie automatique est à configurer et qu'une partie seulement des lignes de la voie par autorisations est faite
- **THEN** la ligne affiche l'état « En partie », sans icône, et le détail « Automatique : à configurer · Par autorisations : en partie » (maquette 8.18)

#### Scenario: synthèse terminée
- **WHEN** la voie automatique est active et que la voie par autorisations n'est pas utilisée
- **THEN** la ligne affiche l'état « Actif » précédé de la coche d'« État de ligne » (`launcher-shell`) et le détail « Automatique : actif · Par autorisations : non utilisée » (maquette 8.15)

#### Scenario: touche Home bloquée
- **WHEN** la voie par autorisations est bloquée et que la voie automatique est à configurer
- **THEN** la ligne affiche l'état « Bloqué » précédé du triangle d'alerte d'« État de ligne » et le détail « Automatique : à configurer · Par autorisations : bloquée » (maquette 8.19)

#### Scenario: rien de fait
- **WHEN** aucune voie n'est utilisée
- **THEN** la ligne affiche l'état « À configurer », sans icône, et le détail « Automatique : à configurer · Par autorisations : à faire » (maquette 8.20)

#### Scenario: état relu au retour
- **WHEN** SygixOs revient au premier plan après un écran système ouvert depuis le parcours, après tout passage en arrière-plan, ou à la fin d'une séquence de la configuration automatique
- **THEN** l'écran d'accueil effectif, l'accueil d'origine, le service d'accessibilité, la permission et le rôle HOME sont relus auprès du système et l'état et le détail de la ligne sont recalculés, sans valeur périmée

**Détails.** — État de la ligne launcher : État/détail SHALL être recalculés au retour au premier plan, à la fermeture du panneau et en fin de séquence. Le détail SHALL être « Automatique : <état> · Par autorisations : <état> », états en minuscules. À droite, selon « État de ligne » (`launcher-shell`) : « Actif » si une voie active, sinon « Bloqué » si voie bloquée, sinon « En partie » si partielle, sinon « À configurer ». Cas « libellés des états des voies » : quand la ligne est relue, la voie automatique donne « actif », « à configurer » ou « indisponible sur cette TV », la voie par autorisations « active », « en partie », « bloquée », « non utilisée » ou « à faire », selon launcher-shell ; le premier contrôle reste « Afficher À suivre », et aucune autre ligne rôle HOME, allumage, accessibilité, débogage ou accueil d'origine n'est ajoutée.

## REMOVED Requirements

### Requirement: Applications cachées
**Reason**: la catégorie gère toutes les applications de la grille, pas seulement celles qui sont cachées, et les contenus retirés d'À suivre rejoignent les réglages de l'accueil.
**Migration**: « Catégorie « Applications » » reprend les apps cachées, « Contenus retirés dans « Écran d'accueil » » reprend les contenus retirés. Les apps cachées, leurs dates et les contenus retirés déjà enregistrés sont conservés.

## ADDED Requirements

### Requirement: Catégorie « Applications »
La catégorie SHALL montrer, dans l'ordre : la recherche (« Recherche d'une application », search-field), le bouton « Ajouter une application » si une app est à ajouter à l'entrée (launcher-shell), le groupe « Cachées » et le groupe « Dans la grille ». Un switch activé SHALL y vouloir dire « dans la grille », dock compris. OK sur une ligne SHALL le basculer avec effet immédiat. Une ligne basculée SHALL garder sa place jusqu'à la sortie de la catégorie.

#### Scenario: contenu du volet
- **WHEN** la catégorie est active, avec des apps cachées et d'autres dans la grille
- **THEN** sous « Applications » et « Choisissez les applications de la grille. Appui long : désinstaller, épingler. », viennent le champ si le seuil est atteint par les deux groupes réunis, le bouton s'il est présent, l'intertitre « Cachées » et ses apps, switch désactivé, puis « Dans la grille » et les apps TV visibles et ajoutées, dock compris, par ordre alphabétique de la langue affichée, switch activé ; une app ajoutée a le détail « Non prévue pour la TV », un groupe vide est absent avec son intertitre et aucune app n'a deux lignes

#### Scenario: focus initial
- **WHEN** droite entre dans le volet, y compris après gauche puis droite
- **THEN** le premier contrôle présent a le focus : le champ, sans ouvrir de clavier, sinon « Ajouter une application », sinon la première ligne

#### Scenario: recherche
- **WHEN** un texte est dans le champ
- **THEN** le bouton reste sous le champ et les groupes ne montrent que les apps trouvées, repliées comprises, sans « Tout réafficher » ni « Afficher les N autres » ; un groupe sans résultat est absent avec son intertitre, et « Aucune application ne correspond à « … » » s'affiche sous le bouton, ou sous le champ sans bouton, si les deux le sont ; switch, appui long et place des lignes suivent les mêmes règles que sans recherche

#### Scenario: enlever de la grille
- **WHEN** OK est pressé sur une ligne au switch activé
- **THEN** le switch se désactive avec l'animation Apple ; une app TV est cachée selon « Cacher une application », une app ajoutée est retirée selon « Applications ajoutées » (launcher-shell) ; la ligne garde sa place et le focus

#### Scenario: reprise pendant la même visite
- **WHEN** OK est pressé de nouveau sur une ligne désactivée depuis l'entrée dans la catégorie, sans ajout par le panneau entre-temps
- **THEN** l'app revient dans la grille à la place qu'elle avait et retrouve son épingle si le dock n'est pas plein ; une app ajoutée l'est de nouveau

#### Scenario: réafficher une app cachée
- **WHEN** OK est pressé sur une ligne du groupe « Cachées »
- **THEN** l'app revient aussitôt dans la grille à son ancienne place si elle est connue, sinon selon l'ordre alphabétique, sans épingle ; sa ligne garde sa place et le focus, et un nouvel appui la recache avec une nouvelle date

#### Scenario: tri des apps cachées
- **WHEN** des apps ont une date de masquage et d'autres non
- **THEN** les datées viennent en premier, de la plus récente à la plus ancienne, puis les autres par ordre alphabétique de la langue affichée, sans tenir compte des accents ni des majuscules

#### Scenario: tout réafficher
- **WHEN** « Tout réafficher », première ligne du groupe « Cachées » s'il compte au moins deux apps à l'entrée, est validé
- **THEN** toutes les apps du groupe, repliées comprises, reviennent dans la grille sans confirmation ; leurs lignes restent, switch activé, et le bouton garde le focus ; ni les apps enlevées de « Dans la grille » pendant la visite, ni une app cachée désinstallée ne changent

#### Scenario: groupe des cachées limité à 3 lignes
- **WHEN** cinq apps sont cachées, ou quatre, et que le contrôle qui suit les trois premières lignes est validé
- **THEN** ce contrôle, « Afficher les 2 autres » ou « Afficher l'autre », laisse la place à toutes les lignes, la quatrième a le focus, et le groupe est de nouveau replié à la prochaine entrée dans la catégorie ; « Dans la grille » n'est jamais replié

#### Scenario: appui long
- **WHEN** OK est maintenu sur une ligne
- **THEN** le menu de « Grille d'apps » (launcher-shell) s'ouvre sans « Déplacer », avec « Désinstaller » en dernier, ou seule si le switch est désactivé ; le relâchement ne bascule rien, « Cacher » et « Retirer de la grille » agissent comme le switch, et Retour rend le focus à la ligne

#### Scenario: désinstallation depuis le volet
- **WHEN** l'app est désinstallée depuis ce menu, ou que la demande est annulée
- **THEN** « Désinstaller une application » et « Retour d'une demande de désinstallation » (launcher-shell) s'appliquent : la ligne disparaît, ou elle reprend le focus au même défilement

#### Scenario: ajouter une application
- **WHEN** des apps sont ajoutées ou réaffichées depuis le panneau ouvert par « Ajouter une application »
- **THEN** chaque app qui avait une ligne la garde, switch activé, et chaque autre en a une dans « Dans la grille », à sa place alphabétique ; une app retirée pendant la visite suit la même règle d'ajout que les autres, sans retrouver sa place ni son épingle

#### Scenario: panneau fermé de lui-même
- **WHEN** le panneau se ferme parce que plus rien n'est à ajouter
- **THEN** la ligne de la dernière app ajoutée ou réaffichée est visible avec le focus ; si elle n'est pas affichée, la première ligne le prend, sinon le champ

#### Scenario: présence du bouton d'ajout
- **WHEN** la dernière app à ajouter est réaffichée par son switch ou désinstallée, puis qu'un switch est désactivé
- **THEN** « Ajouter une application » disparaît aussitôt et ne revient qu'à la prochaine entrée dans la catégorie ; le focus reste sur sa ligne, qui garde sa hauteur à l'écran tant que la liste peut défiler

#### Scenario: élément focusé disparu
- **WHEN** l'élément focusé disparaît, par exemple parce que son app est désinstallée
- **THEN** l'élément focusable qui prend sa position dans le volet a le focus, sinon le précédent, sinon la catégorie ; si c'était le dernier résultat d'une recherche, le champ le prend

#### Scenario: autre app modifiée
- **WHEN** une autre app est installée, mise à jour ou désinstallée pendant la visite
- **THEN** seule sa ligne apparaît dans « Dans la grille » à sa place alphabétique, change ou disparaît ; le focus et la hauteur de sa ligne suivent « présence du bouton d'ajout »

#### Scenario: sortie de la catégorie
- **WHEN** la catégorie est quittée, ou les réglages fermés, puis rouverte
- **THEN** la recherche est effacée, et le seuil, le bouton, les groupes, le tri et le repli sont recalculés avant la première image ; une app enlevée est dans « Cachées » ou absente, et ne retrouve plus son épingle

#### Scenario: passage par les catégories
- **WHEN** le focus passe à gauche puis à droite sans changer de catégorie
- **THEN** la recherche, les lignes, les switches et le dépliage sont conservés

#### Scenario: navigation D-pad dans le volet
- **WHEN** le focus parcourt le volet
- **THEN** haut et bas suivent champ, boutons, lignes et dépliage sans boucle en sautant les intertitres ; l'élément focusé reste entièrement visible, droite ne fait rien hors du champ, gauche rend la catégorie hors du bouton micro et Retour, sans recherche, ferme les réglages

#### Scenario: aucune app
- **WHEN** aucune app n'est installée, ou que la liste n'est pas encore lue
- **THEN** le volet ne montre que son en-tête, avec « Aucune app TV détectée » dans le premier cas ; droite laisse le focus sur la catégorie, Retour ferme les réglages ; la première lecture vaut une entrée dans la catégorie et ne déplace pas le focus

#### Scenario: choix non enregistré
- **WHEN** l'enregistrement d'une bascule ou de « Tout réafficher » échoue
- **THEN** chaque switch montre la valeur enregistrée, le message court « Votre choix n'a pas pu être enregistré » s'affiche, et le focus ne bouge pas

### Requirement: Contenus retirés dans « Écran d'accueil »
« Retirés d'À suivre » SHALL suivre les réglages de l'accueil et précéder « Launcher système », avec les contenus de « Contenus retirés d'À suivre » (up-next), du retrait le plus récent au plus ancien, trois lignes puis « Afficher les N autres ». OK SHALL supprimer le masquage local pour toutes les sources de la rangée et les candidats du fournisseur actif du héro, sans modifier le compte. Sans contenu, le groupe SHALL être absent avec son intertitre.

#### Scenario: place du groupe
- **WHEN** des contenus sont retirés et que la catégorie « Écran d'accueil » est ouverte, « Afficher À suivre » activé ou non
- **THEN** l'intertitre « Retirés d'À suivre » et ses lignes viennent après « Mouvement des visuels » et avant « Launcher système » ; le focus initial reste sur « Afficher À suivre »

#### Scenario: ligne d'un contenu
- **WHEN** un contenu local ou de suivi est retiré
- **THEN** sa ligne montre une vignette 16:9, image persistée sinon placeholder, son titre, puis « Série · … » ou « Film · … » avec ses sources affichables, ou le type seul sans source ; « Réafficher » n'apparaît à droite que sur la ligne focusée, et BetaSeries est nommé sans paquet d'app fictif

#### Scenario: réafficher un contenu
- **WHEN** OK est pressé sur un contenu retiré
- **THEN** son masquage et sa ligne sont supprimés ; la ligne qui prend sa position dans le groupe a le focus, sinon la précédente ; le contenu revient selon ses sources valides et l'éligibilité du héro, sans exiger une publication TV si le compte le fournit

#### Scenario: dernier contenu réaffiché
- **WHEN** le seul contenu du groupe est réaffiché
- **THEN** le groupe et son intertitre disparaissent et la ligne qui les précédait, « Mouvement des visuels », a le focus

#### Scenario: groupe limité à 3 lignes
- **WHEN** cinq contenus sont retirés, puis quatre
- **THEN** trois lignes sont suivies d'« Afficher les 2 autres », puis d'« Afficher l'autre »

#### Scenario: dépliage du groupe
- **WHEN** « Afficher les N autres » est validé
- **THEN** toutes les lignes apparaissent, le contrôle disparaît, la quatrième ligne a le focus, et le groupe est de nouveau replié à la prochaine entrée dans la catégorie

#### Scenario: navigation D-pad
- **WHEN** le focus parcourt la catégorie avec des contenus retirés
- **THEN** bas depuis « Mouvement des visuels » atteint la première ligne du groupe et bas depuis son dernier élément « Configurer SygixOs comme launcher principal », en sautant les intertitres ; haut fait le chemin inverse, droite ne fait rien, gauche rend la catégorie, Retour ferme les réglages et l'élément focusé reste entièrement visible

**Détails.** — Les sources encore installées sont séparées par des virgules. Le dépliage n'est pas persisté et reste pendant un passage à gauche puis à droite. « Tout réafficher » d'« Applications » n'annule jamais un retrait de contenu.

# Spec Delta

## MODIFIED Requirements

### Requirement: Grille d'apps
La grille SHALL réunir les apps TV, détectées automatiquement, et les apps ajoutées par l'utilisateur (« Applications ajoutées »), avec des titres non focusables et l'ordre des sections de settings. Le titre À suivre SHALL rester visible en erreur ; son masquage SHALL dépendre de toutes ses sources selon up-next, pas de la seule permission TV Provider. Style et espacements existants SHALL être conservés.

#### Scenario: affichage
- **WHEN** le home s'ouvre
- **THEN** les apps TV et les apps ajoutées apparaissent en cinq colonnes, tuiles 16:9 avec bannière sinon icône entière centrée, suivies de la tuile d'« Ajouter une application à la grille » ; ordre et épinglage restent persistés

#### Scenario: menu contextuel
- **WHEN** OK est maintenu sur la tuile d'une app
- **THEN** le menu propose, dans cet ordre, « Épingler au dock » ou « Retirer du dock », « Déplacer » depuis la grille seulement, « Cacher », ou « Retirer de la grille » pour une app ajoutée, puis « Désinstaller » ; OK valide, Retour ferme, un appui court ouvre l'app

#### Scenario: lisibilité du menu contextuel
- **WHEN** le menu s'ouvre sur des tuiles claires ou sombres
- **THEN** le voile sombre et le verre du menu rendent le texte lisible ; nom et package précèdent les actions verticales, la pilule claire focusée n'a ni zoom ni halo et les actions non focusées n'ont pas de fond

#### Scenario: navigation dans le menu
- **WHEN** le menu d'une tuile s'ouvre
- **THEN** la première action, Épingler ou Retirer du dock selon l'état, a le focus ; haut/bas parcourent les actions sans boucle, gauche/droite ne sortent pas du menu, Retour rend le focus à la tuile

#### Scenario: titres de section
- **WHEN** À suivre est réglé avant les applications
- **THEN** son titre précède sa rangée puis Applications et sa première rangée ; l'ordre inverse est utilisé avec le réglage après les applications

#### Scenario: titres jamais focusables
- **WHEN** le D-pad passe d'une section à l'autre
- **THEN** il saute les titres et garde le titre de la section d'arrivée entièrement visible au-dessus de sa première ligne

#### Scenario: section Up Next masquée
- **WHEN** la rangée est désactivée ou qu'aucune source ne fournit de contenu affichable selon up-next
- **THEN** son titre et sa place sont supprimés ; Applications devient le seul titre s'il existe des apps ; un indicateur de suivi en erreur reste accessible selon son propre contrat

#### Scenario: aucune app TV détectée
- **WHEN** aucune app TV n'est détectée et qu'aucune app n'est ajoutée
- **THEN** « Aucune app TV détectée », non focusable, occupe l'espace des apps sans titre Applications, centré, avec dessous la tuile « Ajouter une application » si une app est à ajouter ; À suivre suit ses propres sources

#### Scenario: titre au-dessus de la carte d'erreur
- **WHEN** la carte d'erreur locale remplace le contenu de la rangée
- **THEN** le titre À suivre reste au-dessus et appartient au bloc focusé

#### Scenario: style des titres
- **WHEN** une section est affichée
- **THEN** son titre utilise `SygixTypography.titleLarge` et `SygixColors.OnDarkSecondary`, aligné sur la première carte, séparé par `Dimens.SectionTitleGap` ; le second titre suit l'espacement `Dimens.GridRowSpacing`

**Détails.** — Détection : une app TV déclare une activité LEANBACK_LAUNCHER ; une app qui n'a qu'une icône ordinaire (LAUNCHER) n'entre dans la grille que si l'utilisateur l'ajoute ; SygixOs n'y figure pas. Les titres partagent le fond de la grille, défilent avec leur section et restent alignés à `Dimens.ScreenMarginH`, premier titre à `Dimens.GridTopMargin`, conformément aux maquettes 4.1/7.1/7.2/7.5 et au composant Titre de section. Les groupes vides et titres correspondants sont absents, la tuile « Ajouter une application » ne comptant pas comme une app ; une erreur avec carte garde son titre. Le haut de la zone grille reste le haut du titre de sa première section.

### Requirement: Navigation 3 paliers
Le D-pad SHALL conserver héro, dock et grille comme trois paliers, avec une seule zone active. À suivre SHALL rester une ligne de grille. Parcours et actions de suivi SHALL restaurer leur origine sans créer de palier ; les messages non bloquants ne SHALL pas voler le focus. Défilement, positions et replis existants SHALL être conservés.

#### Scenario: descente depuis le héro
- **WHEN** bas est pressé depuis le héro
- **THEN** le premier élément du dock prend le focus, sinon la grille avec son défilement existant

#### Scenario: traversée du dock
- **WHEN** l'utilisateur descend du dock
- **THEN** héro, dock et capsule sortent ensemble par le haut pendant que la grille remonte en une animation continue ; elle retrouve sa position et son dernier élément, sinon le premier de sa première ligne ; la lecture du héro est en pause

#### Scenario: rangée Up Next affichée en tête
- **WHEN** l'utilisateur descend pour la première fois avec À suivre avant les applications
- **THEN** son titre arrive en haut, sa première carte prend le focus et bas mène aux apps sans changement de fond

#### Scenario: rangée masquée
- **WHEN** la rangée est masquée
- **THEN** titre et rangée sont sautés sans place réservée ; la grille restaure les apps selon ses règles habituelles

#### Scenario: déplacements dans la rangée Up Next
- **WHEN** gauche ou droite est pressé sur À suivre
- **THEN** le focus reste dans la rangée sans boucle aux bords

#### Scenario: retour dans la grille à la position laissée
- **WHEN** la grille est quittée puis réouverte
- **THEN** elle retrouve sa position de défilement et son dernier élément à la même place à l'écran, sans descente forcée d'un écran

#### Scenario: carte laissée disparue avant le retour
- **WHEN** la dernière carte visitée n'existe plus au retour
- **THEN** sa suivante, sinon précédente prend le focus ; si la rangée est vide le repli de rangée vide s'applique

#### Scenario: dock jamais visible en vue grille
- **WHEN** la grille est active, pendant ou après défilement
- **THEN** le dock ne recouvre jamais la grille et ne réapparaît qu'avec le héro

#### Scenario: remontée
- **WHEN** haut est pressé sur la première ligne de grille
- **THEN** le défilement inverse restaure le dock, sinon le héro ; haut depuis le dock rend le focus au héro et relance sa lecture

#### Scenario: remontée depuis les apps
- **WHEN** haut est pressé sur la première rangée d'apps
- **THEN** si À suivre est placé avant, sa dernière carte visitée, sinon sa première carte prend le focus sans défilement vers le héro ; sinon la remontée vers le dock s'applique

#### Scenario: position après les applications
- **WHEN** À suivre est placé après les apps
- **THEN** bas depuis leur dernière rangée, tuile « Ajouter une application » comprise, atteint À suivre, bas à son bord ne fait rien, haut revient à la dernière rangée d'apps

#### Scenario: carte focusée disparue
- **WHEN** une carte disparaît, notamment par synchronisation du compte, panne, déconnexion ou retrait local
- **THEN** sa suivante, sinon précédente prend le focus sans changer la position verticale ; les sources restantes ne provoquent pas de retour forcé au héro

#### Scenario: rangée devenue vide
- **WHEN** la rangée devenue vide ou masquée portait le focus ou la dernière carte visitée
- **THEN** la première tuile d'app si elle était avant les apps, la dernière si elle était après reçoit le focus ; sans app, la tuile « Ajouter une application » si elle est présente, sinon le héro

#### Scenario: retour depuis une app
- **WHEN** l'utilisateur revient après ouverture depuis À suivre, carte ou menu
- **THEN** la position verticale de grille est restaurée et le contenu ouvert revient premier et focusé selon sa clé, même avec un autre épisode ; s'il a disparu le repli part de sa position à l'ouverture ; la rangée revient à son début pour un contenu retrouvé

#### Scenario: retour depuis la grille
- **WHEN** Retour est pressé dans la grille
- **THEN** la page revient au héro en une seule animation continue et le héro reprend focus et lecture

#### Scenario: continuité de l'animation
- **WHEN** haut, bas ou Retour est pressé pendant un défilement
- **THEN** l'animation repart de sa position et de sa vitesse courantes vers la nouvelle cible, sans saut ni arrêt intermédiaire

#### Scenario: défilement en rafale
- **WHEN** une flèche est maintenue dans la grille ou À suivre
- **THEN** la rangée ou la page atteint chaque nouvelle cible au rythme des touches sans prendre de retard sur le focus, et le panneau Top Shelf ne s'ouvre qu'une fois le focus posé

#### Scenario: cohabitation avec la Top Shelf
- **WHEN** À suivre a le focus
- **THEN** aucun Top Shelf n'est ouvert ; il reste lié aux apps

#### Scenario: couches inactives
- **WHEN** une zone ou un contexte est inactif
- **THEN** ses éléments ne prennent pas le focus ; gauche/droite restent dans la zone active et une surcouche de suivi active isole son propre focus selon watch-tracking

#### Scenario: retour depuis le héro
- **WHEN** une app ouverte par le parcours de suivi depuis le héro rend la main
- **THEN** le héro retrouve son contexte et le programme encore admissible, sinon son voisin ou le fallback ; aucune restauration ne force la grille

#### Scenario: proposition non bloquante
- **WHEN** Terminé ou Annuler est proposé au retour
- **THEN** l'origine conserve son focus ; Haut (engrenage) puis Droite depuis le héro, ou Retour, Haut puis Droite depuis la grille atteignent le composant ; OK valide son action, Gauche, Haut ou Retour rendent l'engrenage, Droite et Bas ne font rien ; aucun quatrième palier n'est créé ; le composant reste compact en bas à droite dans la zone sûre, adapté au contenu, avec fond et bordure transparents floutés du composant de modale existant

#### Scenario: taille des modales du suivi
- **WHEN** le suivi ouvre une modale, notamment un état vide ou indisponible
- **THEN** elle réutilise le composant de modale existant et sa matière glass transparente floutée ; sa taille épouse le contenu et les actions avec les retraits du composant, sans grande réserve vide ni panneau opaque de substitution

**Détails.** — Le home reste une page continue, héro/dock puis grille, sans fondu ni saut dans la traversée, avec durée/courbe de Focus tvOS. Première entrée : titre de la première section en haut et première ligne dessous. Retour : position et élément laissés, pas une descente d'un écran imposée. La disparition d'un élément suit Repli du focus des cartes. Les contrôles du suivi n'annulent ni ces positions ni l'isolation des zones inactives.

### Requirement: Persistance de la grille
L'ordre des apps, les épinglages et les apps ajoutées par l'utilisateur SHALL être persistés localement (DataStore) et restaurés au démarrage ; les apps TV nouvellement installées s'ajoutent à la fin par ordre alphabétique.

#### Scenario: réorganisation
- **WHEN** l'utilisateur choisit « Déplacer » sur une tuile de la grille puis presse les flèches (gauche/droite : une case, haut/bas : une rangée, par insertion), OK pour valider
- **THEN** la tuile suit le focus avec un liseré de déplacement, un rappel des touches s'affiche, l'ordre est persisté et conservé après redémarrage

#### Scenario: annulation
- **WHEN** l'utilisateur presse Retour pendant un déplacement
- **THEN** l'ordre d'avant le déplacement est restauré

#### Scenario: déplacement vers la fin
- **WHEN** l'app déplacée occupe la dernière place d'app et que droite ou bas est pressé
- **THEN** elle garde cette place ; la tuile « Ajouter une application », si elle est présente, reste après elle

### Requirement: Focus d'une app disparue
Quand l'app focusée disparaît du dock ou de la grille (app cachée, retirée du dock ou de la grille, désinstallée), le focus SHALL passer à la tuile voisine à la même position dans la zone. La tuile « Ajouter une application » SHALL compter comme une autre, qu'elle soit voisine ou qu'elle disparaisse elle-même. Si la zone devient vide, le focus SHALL revenir au héro. Les autres règles de focus restent celles de « Navigation 3 paliers ».

#### Scenario: tuile au milieu
- **WHEN** l'app focusée disparaît alors qu'une tuile la suivait dans la zone
- **THEN** cette tuile, qui prend sa position, reçoit le focus ; le focus ne retombe ni sur la première tuile ni hors de la zone

#### Scenario: dernière tuile
- **WHEN** l'app focusée était la dernière tuile de la zone et qu'il en reste d'autres
- **THEN** la tuile précédente prend le focus

#### Scenario: zone vidée
- **WHEN** l'app focusée était la seule de sa zone (dernière app du dock retirée, dernière app de la grille désinstallée sans autre app à ajouter)
- **THEN** le héro reprend le focus et Retour répond à nouveau, de la même façon pour la grille et pour le dock

#### Scenario: dernière app enlevée de la grille
- **WHEN** l'app focusée, seule dans la grille, est cachée ou retirée de la grille
- **THEN** la tuile « Ajouter une application », présente ou apparue par ce choix, prend le focus à sa position

#### Scenario: zone inactive
- **WHEN** la dernière tuile visitée d'une zone disparaît pendant que l'utilisateur est dans une autre zone
- **THEN** le focus ne change pas de zone ; au retour dans la zone, la tuile voisine à la même position prend le focus

**Détails.** — Repli du focus des cartes : Si la carte focusée ou dernière visitée disparaît et que d'autres restent, le focus SHALL aller à celle qui prend sa position, ou à la précédente si c'était la dernière. Une rangée vide ou masquée SHALL appliquer « Focus d'une app disparue » à la grille entière, Up Next comprise. Cas « disparition d'une carte ou rangée » : quand le contenu change pendant l'affichage ou avant le retour, « carte focusée disparue », « carte laissée disparue avant le retour » et « rangée devenue vide » de « Navigation 3 paliers » déterminent le focus.

## ADDED Requirements

### Requirement: Désinstaller une application
« Désinstaller » SHALL être la dernière action du menu d'une app, ouvert depuis la grille, le dock ou les réglages. OK SHALL fermer le menu et ouvrir la demande de confirmation d'Android, sans confirmation propre à SygixOs, sans Tsuyu et sans débogage. La tuile SHALL disparaître seulement quand l'app n'est plus installée, quelle que soit la réponse rendue par Android.

#### Scenario: demande d'Android
- **WHEN** l'utilisateur choisit « Désinstaller » dans le menu d'une app qu'il a installée
- **THEN** le menu se ferme et Android demande de confirmer la désinstallation de cette app ; rien n'est supprimé avant cette confirmation

#### Scenario: désinstallation acceptée
- **WHEN** l'utilisateur confirme et qu'Android supprime l'app
- **THEN** sa tuile quitte la grille et le dock, et le focus suit « Focus d'une app disparue » dans la zone d'où le menu a été ouvert, ou « Catégorie « Applications » » de settings s'il l'a été depuis les réglages

#### Scenario: demande annulée
- **WHEN** l'utilisateur annule la demande d'Android ou presse Retour
- **THEN** l'app reste installée, sa tuile garde sa place et reprend le focus, et SygixOs n'affiche aucun message

#### Scenario: désinstallation refusée par Android
- **WHEN** Android ne peut pas désinstaller l'app, par exemple parce qu'elle administre l'appareil
- **THEN** Android affiche lui-même la raison ; au retour, la tuile est toujours là, avec le focus, sans second message de SygixOs

#### Scenario: app du système
- **WHEN** le menu s'ouvre sur une app installée avec la TV, mise à jour ou non
- **THEN** « Désinstaller » est grisée avec la raison « Application du système » ; elle reste focusable et OK n'y fait rien

#### Scenario: demande impossible à ouvrir
- **WHEN** la TV n'a pas d'écran de désinstallation ou refuse de l'ouvrir
- **THEN** le message court « Impossible de désinstaller <app> » s'affiche, la tuile garde le focus et SygixOs reste utilisable

#### Scenario: suppression terminée après le retour
- **WHEN** l'utilisateur revient sur SygixOs avant la fin de la désinstallation
- **THEN** la tuile reste affichée jusqu'à la disparition de l'app, puis « Focus d'une app disparue » s'applique ; si le focus est ailleurs, il ne bouge pas

**Détails.** — La demande porte sur l'utilisateur Android en cours : une app encore installée pour un autre profil y reste, et sa tuile disparaît de ce profil seulement. L'épinglage, la place et l'ajout éventuel d'une app désinstallée sont conservés pour une réinstallation, comme son masquage (settings, « Cacher une application »). Désinstaller Tsuyu suit « États de Tsuyu » de tsuyu-access, sans avertissement supplémentaire.

### Requirement: Retour d'une demande de désinstallation
Au retour de la demande d'Android, SygixOs SHALL retrouver l'écran laissé : même zone, même défilement et même tuile focusée, ou l'élément prévu par « Focus d'une app disparue » si l'app n'est plus là. Ce retour ne SHALL pas, de lui-même, ramener au héro, lancer une vidéo qui ne jouait pas, afficher l'écran de démarrage ni proposer de marquer un programme comme vu. Si Android a tué SygixOs pendant la demande, le retour est un démarrage normal.

#### Scenario: retour dans la grille
- **WHEN** la demande ouverte depuis une rangée profonde de la grille est annulée
- **THEN** la même rangée est affichée à la même hauteur, la même tuile a le focus et aucune vidéo du héro n'est lue

#### Scenario: retour dans le dock
- **WHEN** la demande ouverte depuis une app du dock est annulée
- **THEN** cette tuile du dock a le focus et le héro montre le même programme ; sa vidéo ne joue que si elle jouait avant la demande, selon « Préchargement et mémoire », scénario « retour au premier plan après libération »

#### Scenario: retour dans les réglages
- **WHEN** la demande ouverte depuis une ligne d'« Applications » dans les réglages est annulée
- **THEN** les réglages sont toujours ouverts sur cette catégorie, à la même hauteur, et la même ligne a le focus

#### Scenario: Home pendant la demande
- **WHEN** l'utilisateur presse Home pendant la demande de confirmation d'Android
- **THEN** l'app reste installée et SygixOs s'affiche comme après Retour, avec le focus sur la même tuile ou la même ligne des réglages ; un second appui sur Home suit « Touche Home avec SygixOs au premier plan »

### Requirement: Ajouter une application à la grille
Une app à ajouter SHALL être une app installée, absente de la grille et du dock, à icône ordinaire ou cachée, SygixOs exclu. La tuile « Ajouter une application » SHALL être dans la grille si et seulement s'il en existe une, en direct. Au style des autres, avec une icône + et ce texte dessous, elle SHALL rester la dernière et ne SHALL pas pouvoir être déplacée, épinglée ni cachée. OK SHALL ouvrir « Panneau d'ajout d'applications ».

#### Scenario: présence en direct
- **WHEN** toutes les apps installées sont dans la grille, que l'une est cachée ou retirée, ou qu'une app sans icône TV est installée, puis que cette app est ajoutée, réaffichée ou désinstallée
- **THEN** la tuile est absente, apparaît, puis disparaît, sans déplacer le défilement, ni le focus s'il est ailleurs

#### Scenario: première image
- **WHEN** SygixOs démarre, ses apps TV et à icône ordinaire ayant été lues à un démarrage précédent
- **THEN** la tuile est présente ou absente dès la première image de la grille, sans apparaître après coup

#### Scenario: place de la tuile
- **WHEN** la grille contient 4, 5 puis 6 apps et qu'une app est à ajouter
- **THEN** la tuile est la cinquième de la première rangée, puis seule sur la deuxième, puis la deuxième de la deuxième rangée

#### Scenario: focus de la tuile
- **WHEN** la tuile a le focus
- **THEN** elle suit « Focus tvOS », garde son icône et son texte sans ouvrir le panneau Top Shelf ; un lecteur d'écran annonce « Ajouter une application » une seule fois

#### Scenario: appui long sur la tuile
- **WHEN** OK est maintenu puis relâché sur la tuile
- **THEN** ni menu ni panneau ne s'ouvre et la tuile garde le focus

#### Scenario: grille sans app
- **WHEN** la grille n'a aucune app et qu'une règle donne le focus à sa première app
- **THEN** la tuile le reçoit si elle est présente ; sinon la grille n'a aucun élément focusable et le focus reste ou revient au héro

### Requirement: Panneau d'ajout d'applications
Le panneau de verre « Ajouter une application » SHALL s'ouvrir sur les apps à ajouter, déjà connues, par ordre alphabétique de la langue affichée. Chaque ligne SHALL montrer l'icône, le nom, et « Non prévue pour la TV » ou « Cachée » ; la ligne focusée SHALL montrer « Ajouter » à droite. OK SHALL mettre l'app dans la grille aussitôt, le panneau restant ouvert tant qu'une app reste à ajouter.

#### Scenario: ouverture
- **WHEN** l'utilisateur presse OK sur « Ajouter une application », dans la grille ou dans les réglages
- **THEN** le panneau affiche son titre, « Applications installées qui ne sont pas dans la grille. Celles non prévues pour la TV peuvent demander une souris. », la liste et l'aide « OK : ajouter · Retour : fermer » ; la première app a le focus

#### Scenario: ajout
- **WHEN** OK est pressé sur une ligne « Non prévue pour la TV », puis sur une ligne « Cachée »
- **THEN** la première app est enregistrée en fin de grille, la seconde n'est plus cachée et revient à sa place habituelle ; chaque ligne quitte la liste et celle qui prend sa position a le focus, sinon la précédente

#### Scenario: navigation dans la liste
- **WHEN** l'utilisateur parcourt une liste plus haute que le panneau
- **THEN** haut et bas suivent les lignes sans boucle, la ligne focusée reste entièrement visible et gauche ou droite ne fait rien

#### Scenario: recherche dans le panneau
- **WHEN** « Recherche d'une application » (search-field) s'applique au panneau
- **THEN** le champ est au-dessus de la liste, la première app garde le focus à l'ouverture, haut depuis elle atteint le champ et gauche depuis le champ ne fait rien ; le panneau garde la même hauteur pendant la recherche, et un ajout garde le texte

#### Scenario: aide du panneau
- **WHEN** le focus passe du champ au bouton micro puis à une ligne, sans texte puis avec un texte
- **THEN** l'aide indique « OK : écrire », « OK : dicter » puis « OK : ajouter », suivie de « Retour : fermer » sans texte et de « Retour : effacer la recherche » avec un texte ; pendant une dictée, elle est « Retour : arrêter la dictée »

#### Scenario: fermeture par Retour
- **WHEN** Retour ferme le panneau
- **THEN** depuis la grille, la plus récente des apps ajoutées ou réaffichées depuis l'ouverture et encore dans la grille est visible avec le focus, sinon la tuile « Ajouter une application » ; depuis les réglages, le bouton « Ajouter une application » a le focus

#### Scenario: plus rien à ajouter
- **WHEN** la dernière app à ajouter est ajoutée, même avec un texte de recherche, ou désinstallée ailleurs
- **THEN** le panneau se ferme de lui-même ; depuis la grille, le focus suit « fermeture par Retour », ou « Focus d'une app disparue » pour la tuile si rien n'a été ajouté ; depuis les réglages, il suit « panneau fermé de lui-même » de settings ; une recherche sans résultat ne ferme jamais le panneau

#### Scenario: choix non enregistré
- **WHEN** l'enregistrement d'un ajout échoue
- **THEN** la ligne reste dans la liste avec le focus, « Votre choix n'a pas pu être enregistré » et « Réessayez avec OK. » s'affichent au-dessus de la liste jusqu'au prochain ajout enregistré

#### Scenario: app installée ou désinstallée pendant l'affichage
- **WHEN** une app est installée, mise à jour ou désinstallée pendant que le panneau est ouvert, y compris quand SygixOs est en arrière-plan
- **THEN** seule sa ligne apparaît, change ou disparaît ; le focus reste sur sa ligne, ou passe à celle qui en prend la position, sinon à la précédente ; une app TV installée va directement dans la grille, sans ligne

#### Scenario: Home depuis le panneau
- **WHEN** la touche Home atteint SygixOs pendant que le panneau est ouvert
- **THEN** le panneau se ferme comme une surcouche de « Touche Home avec SygixOs au premier plan », réglages compris s'il en vient, et les ajouts déjà faits sont conservés

### Requirement: Applications ajoutées
Une app ajoutée SHALL se comporter comme une app TV dans la grille, le dock et les listes d'applications de SygixOs, et s'ouvrir par son activité ordinaire. L'ajout SHALL survivre au redémarrage de la TV et à la mise à jour, la désactivation ou la réinstallation de l'app ; seul un retrait de la grille par l'utilisateur SHALL l'effacer.

#### Scenario: place d'une app ajoutée
- **WHEN** une app est ajoutée, sans ordre choisi par l'utilisateur, avec un ordre choisi, ou après l'installation d'une app TV absente de cet ordre
- **THEN** elle prend la dernière place des apps, avant la tuile « Ajouter une application » s'il y en a une, les autres apps gardent la leur, et elle peut ensuite être déplacée et épinglée

#### Scenario: ouverture d'une app ajoutée
- **WHEN** OK est pressé sur la tuile d'une app ajoutée
- **THEN** son activité ordinaire s'ouvre ; en cas d'échec, le message d'ouverture impossible des autres apps s'affiche

#### Scenario: retirer de la grille
- **WHEN** l'utilisateur choisit « Retirer de la grille » dans le menu d'une app ajoutée, ou désactive son switch dans les réglages
- **THEN** l'app quitte aussitôt la grille et le dock sans être désinstallée ni cachée, et le panneau d'ajout la propose de nouveau ; depuis la grille ou le dock, le focus suit « Focus d'une app disparue » ; un nouvel ajout la remet en fin de grille, non épinglée, hors reprise par le même switch (settings, « Catégorie « Applications » »)

#### Scenario: réinstallation d'une app ajoutée
- **WHEN** une app ajoutée est désinstallée puis réinstallée
- **THEN** elle revient dans la grille, à sa place et dans le dock si elle y était épinglée ; si sa place n'est plus connue, elle revient à la fin

#### Scenario: icône TV déclarée plus tard
- **WHEN** une mise à jour d'une app ajoutée déclare une icône TV
- **THEN** la grille garde une seule tuile, à la même place et avec le même épinglage ; son menu propose « Cacher » à la place de « Retirer de la grille » et « Non prévue pour la TV » disparaît de sa ligne dans les réglages

**Détails.** — Une app est ajoutée ou cachée, jamais les deux : l'ajouter efface son masquage, la cacher efface son ajout. Une app cachée dont une mise à jour retire l'icône TV est « Non prévue pour la TV » dans le panneau d'ajout et n'est plus dans le groupe « Cachées » des réglages ; l'ajouter la met en fin de grille. Une app ajoutée suit « Apps sources » de settings et figure parmi les applications proposées pour une touche de la télécommande ou un choix de lecteur, selon les règles de chaque liste.

### Requirement: Mise à jour de la grille par application
Un changement qui concerne une seule app (installation, mise à jour, désactivation, désinstallation, ajout, retrait), qu'elle soit dans la grille ou à ajouter, SHALL mettre à jour ses seuls éléments : tuile, place dans le dock, ligne des listes ouvertes. Les autres tuiles, leur image, le défilement et le focus ne SHALL pas changer, hors « Focus d'une app disparue ». Aucune lecture ne SHALL bloquer l'affichage.

#### Scenario: app mise à jour
- **WHEN** l'app focusée est mise à jour
- **THEN** sa tuile reste affichée à sa place avec le focus pendant toute la mise à jour, et seuls son nom et son image sont relus

#### Scenario: app installée
- **WHEN** une app TV est installée pendant que la grille est affichée
- **THEN** sa tuile apparaît selon « Persistance de la grille », sans déplacer le focus ni relire les autres apps

#### Scenario: ajout sans relecture des programmes
- **WHEN** une app est ajoutée à la grille ou en est retirée
- **THEN** ni le héro, ni À suivre, ni les images des autres apps ne sont relus

#### Scenario: lecture d'une app en échec
- **WHEN** Android signale un changement d'une app encore installée dont la lecture échoue
- **THEN** sa tuile ou sa ligne garde ses dernières informations connues et reste utilisable

#### Scenario: lecture des apps à ajouter en échec
- **WHEN** la liste des apps à icône ordinaire ne peut pas être lue
- **THEN** la dernière liste connue est gardée ; sans liste connue, seules les apps cachées sont à ajouter ; la grille s'affiche sans attendre ni montrer d'erreur

#### Scenario: langue affichée modifiée
- **WHEN** la langue affichée change
- **THEN** les noms de toutes les apps sont relus ; l'ordre choisi, les épinglages et le focus sont conservés

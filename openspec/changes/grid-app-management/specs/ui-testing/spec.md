# Spec Delta

## MODIFIED Requirements

### Requirement: Navigation D-pad des trois zones
La navigation héro, dock et grille, À suivre et titres compris, SHALL rester testée par key events physiques en Compose à taille TV. Les sources du compte SHALL être simulées indépendamment du TV Provider ; menus, propositions et retours de suivi SHALL ne pas changer les trois paliers.

#### Scenario: descente
- **WHEN** bas est pressé depuis le héro avec dock et À suivre en tête
- **THEN** le focus passe au dock, à la première carte sous section-title-upnext puis aux apps sous section-title-apps

#### Scenario: descente sans dock
- **WHEN** le dock est vide
- **THEN** bas atteint directement la première carte puis les apps

#### Scenario: descente depuis le dock
- **WHEN** bas est pressé depuis le dock
- **THEN** la première carte de la première entrée en grille reçoit le focus

#### Scenario: descente sans rangée Up Next
- **WHEN** la rangée est réellement masquée (désactivée ou sans contenu affichable de toutes les sources)
- **THEN** la première tuile d'app prend le focus, le titre À suivre est absent et Applications est en haut

#### Scenario: titres de section
- **WHEN** chaque position de rangée est parcourue au D-pad
- **THEN** les titres sont dans l'ordre réglé, jamais focusables, entièrement visibles au-dessus de leur première ligne ; le premier titre est aligné en haut de grille

#### Scenario: remontée
- **WHEN** haut est pressé depuis la première rangée d'apps
- **THEN** À suivre reprend le focus s'il est avant les apps, puis dock et héro ; masqué, il est sauté

#### Scenario: position après les applications
- **WHEN** À suivre est après les apps
- **THEN** dock mène aux apps, leur dernière rangée mène à À suivre, son bord bas reste sans boucle et haut revient à la dernière rangée d'apps

#### Scenario: retour au héro
- **WHEN** Retour est pressé depuis la grille
- **THEN** le héro reprend le focus

#### Scenario: retour dans la grille à la position laissée
- **WHEN** le test quitte la grille depuis une carte À suivre non initiale, redescend, puis recommence depuis une tuile d'une rangée d'apps profonde
- **THEN** à chaque redescente la carte puis la tuile reprend le focus à la même position à l'écran qu'avant la sortie

#### Scenario: carte focusée disparue
- **WHEN** le test retire une carte au milieu puis à la fin
- **THEN** la suivante puis la précédente reçoit le focus dans zone-upnext

#### Scenario: restauration au retour d'une app
- **WHEN** le test ouvre une quatrième carte puis revient avec le même contenu, un épisode suivant ou son absence
- **THEN** position verticale conservée ; contenu retrouvé premier, focusé et aligné sur la marge gauche, sinon repli à la position de la carte ouverte ou précédente

#### Scenario: rangée devenue vide
- **WHEN** un rechargement ou retour vide la rangée pour chaque position réglée
- **THEN** rangée et titre disparaissent, focus à la première app avant, dernière app après, sinon « add-app-tile » si elle existe, sinon héro

#### Scenario: états de la rangée
- **WHEN** les états locaux et du compte sont variés indépendamment
- **THEN** squelette initial, maintien local valide, erreur locale et vide suivent leurs contrats ; refus TV n'efface pas le compte et panne du compte ne masque pas les apps

#### Scenario: structure des cartes
- **WHEN** le test compose les cartes locales à taille TV avec au moins cinq items, dont un épisode CONTINUE avec image, un film, un item sans image et un item sans icône d'app, puis parcourt une rangée de huit cartes
- **THEN** chaque `upnext-card-<key>` a une largeur (contenu − 3 × `Dimens.GridSpacing`) / 4 et un ratio 16:9, quatre cartes entières depuis la marge gauche et cinquième dépassant le bord droit ; `upnext-card-badge-<key>` est présent sauf sans icône, `upnext-card-progress-<key>` seulement pour l'item en cours, `upnext-card-placeholder-<key>` seulement sans image ; l'épisode porte deux nœuds texte (série et « SxxEyy · titre d'épisode »), le film un seul, sans texte d'action ni nom d'app ; droite jusqu'à la cinquième la rend entière, puis jusqu'à la huitième aligne son bord droit sans zoom à `Dimens.ScreenMarginH`, symétriquement au bord gauche initial ; aucune assertion de pixel

#### Scenario: squelette et carte d'erreur
- **WHEN** la rangée locale passe du chargement à l'erreur sans autre source prête
- **THEN** `upnext-skeleton` contient cinq nœuds de la taille d'une carte, chacun avec deux barres et aucun focusable ; en erreur `upnext-error` est un nœud unique de la taille d'une carte, focusable, portant « Impossible de charger » et « OK pour réessayer » sous `section-title-upnext`

#### Scenario: menu Ouvrir avec
- **WHEN** l'appui long est simulé sans compte connecté sur une carte locale, avec une seule source puis plusieurs
- **THEN** `upnext-menu` montre vignette, titre et « Ouvrir avec… », une entrée `upnext-menu-entry-<package>` par source dans l'ordre, première focusée puis `upnext-menu-remove` juste après la dernière ; Bas depuis la dernière app atteint Retirer et Bas depuis Retirer ne fait rien ; OK ouvre l'app et ferme le menu, Retour ferme et rend la carte ; valider Retirer ferme, persiste le masquage, retire aussi la seconde carte de même série d'une autre app et donne le focus à la suivante sinon précédente

#### Scenario: réglage de position
- **WHEN** le test ouvre Écran d'accueil, ouvre Position d'À suivre, change de valeur et valide, recommence avec Retour puis laisse la liste ouverte pendant un passage en arrière-plan/premier plan
- **THEN** `settings-home-screen` montre titre « Écran d'accueil », description, `setting-upnext-visible` avant `setting-upnext-position` avec valeur courante et chevron ; la liste contient exactement les deux `setting-upnext-position-<VALUE>` dans l'ordre, valeur courante focusée et seule cochée, rectangle sous le contrôle et dans le volet droit ; Haut/Bas sans boucle, Gauche/Droite sans effet ; OK ferme, restaure le contrôle, persiste et replace titre/rangée au home ; Retour ferme sans modifier ni quitter les réglages, le cycle arrière-plan ferme aussi et restaure le contrôle sans changer la valeur ; liste fermée Haut atteint la visibilité, Gauche `settings-category-HOME_SCREEN`, Retour ferme ; rectangle de chaque ligne identique avec/sans focus, pilule sans zoom et aucune assertion de pixel

#### Scenario: réglage de visibilité
- **WHEN** Afficher À suivre est désactivé puis réactivé
- **THEN** titre et rangée disparaissent et sont sautés, désactivation conservée après redémarrage ; Bas atteint Position toujours focusable/modifiable, sans état grisé, avec même rectangle et même liste qu'activé ; une position modifiée pendant la désactivation s'applique au titre et à la rangée dès réactivation ; Haut/Droite sur la visibilité ne font rien, Gauche rend `settings-category-HOME_SCREEN` et Retour ferme les réglages

#### Scenario: aucune app TV détectée
- **WHEN** le catalogue d'apps est vide
- **THEN** Applications est absent, le message existant est centré et « add-app-tile », si elle existe, est la seule tuile focusable de la section ; À suivre dépend de toutes ses sources

#### Scenario: tests existants de la transition héro ↔ grille
- **WHEN** les tests de transition sans À suivre s'exécutent
- **THEN** ils gardent Afficher À suivre désactivé, de sorte que leurs premières tuiles désignent toujours les apps

#### Scenario: sources indépendantes et propositions
- **WHEN** le test refuse READ_TV_LISTINGS avec compte accessible, puis fait échouer le compte avec apps accessibles
- **THEN** les contenus de la source encore accessible sont navigables ; une proposition ou Annuler ne vole pas leur focus ; Haut puis Droite depuis le héro, ou Retour, Haut puis Droite depuis la grille l'atteignent ; Gauche, Haut ou Retour rendent l'engrenage

#### Scenario: ouverture depuis le héro
- **WHEN** le test choisit un lecteur depuis le héro puis ouvre la même série depuis À suivre et inversement
- **THEN** la préférence est commune ; le retour restaure le bon contexte et le signal de lecture vise le contenu demandé, pas un épisode suivant affiché entre-temps

#### Scenario: rafale de touches
- **WHEN** le test envoie 8 touches répétées (`repeatCount` croissant) vers le bas dans la grille et les catégories des réglages, puis vers la droite dans À suivre, en n'avançant l'horloge que de 50 ms entre deux touches (rythme d'une touche maintenue, plus court que toute animation)
- **THEN** l'élément visé par la dernière touche a le focus, apparaît déjà soulevé ou en pilule, et la position de défilement est déjà celle de sa cible, sans attendre la fin d'une animation

### Requirement: Couverture du style tvOS
Le style tvOS accueil/menu/réglages SHALL être testé à taille TV (`@Config(qualifiers = "fr-w960dp-h540dp-xhdpi")`) par assertions sémantiques, positions et couleurs calculées, sans captures, avec des testTags stables pour la capsule, le héro, le dock, les tuiles, le menu et les lignes de réglages.

#### Scenario: tuile focusée sans débordement
- **WHEN** une tuile de la grille, puis une tuile du dock prend le focus et l'animation se termine
- **THEN** le rectangle agrandi de la tuile focusée ne recoupe celui d'aucune tuile voisine et reste entièrement dans l'écran, et dans « dock-glass » pour une tuile du dock

#### Scenario: aucun nom sur les tuiles
- **WHEN** une tuile de la grille a le focus
- **THEN** aucun nœud de l'accueil n'affiche le nom d'une app de la grille

#### Scenario: tuiles des bords entières
- **WHEN** le focus passe sur les tuiles des quatre coins de la grille, puis sur la première et la dernière tuile d'un dock de 6 apps
- **THEN** à chaque fois le rectangle visible de la tuile agrandie (découpé par ses conteneurs) est égal à son rectangle complet, entièrement dans l'écran, et dans « dock-glass » pour une tuile du dock

#### Scenario: taille fixe du dock
- **WHEN** le dock contient 1, 3 puis 6 apps
- **THEN** toutes les tuiles du dock ont la même largeur et la même hauteur dans les trois cas, plus petites que celles d'une tuile de la grille, et « dock-glass » est centré horizontalement

#### Scenario: dock plein
- **WHEN** le menu contextuel d'une app de la grille est ouvert alors que le dock contient 6 apps, puis 5
- **THEN** avec 6 apps, « menu-action-pin » est focalisé mais désactivé, « menu-dock-full » est affiché et OK n'appelle pas l'épinglage ; avec 5, l'action est active, sans message, et OK épingle ; la limite et la conservation des épinglages enregistrés sont vérifiées par des tests JUnit du domaine

#### Scenario: capsule
- **WHEN** l'accueil affiche le héro
- **THEN** « hero-clock » et « settings-gear » sont dans « hero-capsule », à droite de l'écran ; haut depuis le héro donne le focus à « settings-gear », jamais à « hero-clock » ; gauche et droite depuis l'engrenage le laissent focusé ; bas le rend au héro ; Retour, avec un programme ouvrable, donne le focus à « hero-open »

#### Scenario: heure mise à jour
- **WHEN** la source de l'heure émet une nouvelle valeur
- **THEN** « hero-clock » affiche la nouvelle valeur, et la recomposition qui suit ne lit que cet état et ne touche que quelques scopes (observateur de composition), le reste de l'accueil n'étant pas recomposé ; le format 12 ou 24 h suit le réglage du système (test JUnit de la source)

#### Scenario: pilules des réglages sans zoom
- **WHEN** une catégorie, une ligne d'« Apps sources », une ligne d'« Applications », « Ajouter une application » ou « Tout réafficher » prend le focus
- **THEN** son rectangle à l'écran est identique à celui qu'elle avait sans le focus

#### Scenario: héro sans progression
- **WHEN** le héro affiche un programme ouvrable avec progression, puis un programme ouvrable sans progression
- **THEN** l'écart vertical entre le bas de « hero-progress » et le haut de « hero-open » dans le premier cas est égal à l'écart entre le bas de « hero-metadata » et le haut de « hero-open » dans le second, et « hero-metadata » ne contient pas de ligne vide sous un titre d'une ligne

#### Scenario: menu contextuel lisible
- **WHEN** les couleurs du panneau du menu contextuel et de sa pilule de focus sont composées sur un arrière-plan blanc (pire cas, sans compter le voile)
- **THEN** le contraste du texte blanc sur le panneau et celui du texte sombre sur la pilule atteignent chacun au moins 4,5:1 ; et dans l'accueil, à l'ouverture du menu, la première action « menu-action-<action> » a le focus, bas passe à l'action suivante, placée sous la première ; le menu n'a que les actions de « Grille d'apps » (launcher-shell), sans « Fermer »

#### Scenario: écran au repos
- **WHEN** l'accueil est laissé sans touche, l'horloge de test avancée de plusieurs secondes, après chacune de ces situations : héro sur le dégradé animé du repli, dock focusé sur ce héro, grille focusée après la descente, grille atteinte depuis un héro dont le poster était affiché, poster du héro après la fin de son Ken Burns, panneau Top Shelf à une affiche après la fin de son Ken Burns, dégradé du repli après son passage, héro à deux programmes entre la fin du Ken Burns (10 s) et le changement de visuel (12 s)
- **THEN** dans les deux premières, aucune recomposition n'a lieu (le dégradé ne modifie que le dessin) ; dans les autres, aucun état Compose n'est modifié : le Ken Burns et le dégradé s'arrêtent à la sortie du héro et après leur unique passage

#### Scenario: reprise du Ken Burns
- **WHEN** le visuel du héro, puis l'affiche du panneau Top Shelf, change après la fin du passage du visuel précédent
- **THEN** le Ken Burns repart sur le nouveau visuel (des états Compose sont de nouveau modifiés)

#### Scenario: vignette des réglages
- **WHEN** la vignette d'une ligne d'app des réglages est composée pour une app avec bannière TV, puis pour une app sans bannière
- **THEN** la première montre « app-banner-<package> » sans icône, la seconde « app-icon-<package> » sans bannière

#### Scenario: coins concentriques
- **WHEN** les tests JUnit des jetons du design system s'exécutent
- **THEN** pour chaque couple imbriqué déclaré (dock et tuile, capsule et engrenage, menu et pilule, menu et vignette, ligne des réglages et vignette), rayon extérieur = rayon intérieur + marge, et les rayons valent ceux de « Thème » ; le coin du fond du code QR est égal à sa marge blanche et aucun module ne tombe dans un coin arrondi

#### Scenario: marges réelles
- **WHEN** le dock, la capsule, le menu contextuel et une ligne d'app des réglages sont composés à la taille d'une TV
- **THEN** l'écart mesuré entre le bord de la surface extérieure et celui de la surface intérieure (« dock-glass » et « app-tile-<package> », « hero-capsule » et « settings-gear », « menu-glass » et « menu-action-<action> » ou « menu-thumbnail », « apps-row-<package> » et « app-thumbnail-<package> ») est la marge déclarée du couple, et la capsule mesure 36 dp de haut

#### Scenario: navigation dans la grille
- **WHEN** dans une grille de 25 apps, le focus passe d'une tuile à sa voisine de droite, puis à la rangée suivante, ou qu'un visuel d'une autre app devient vérifié (chaque recomposition d'une tuile est comptée par une source de bannières de test)
- **THEN** seules des tuiles des rangées qui contiennent la tuile qui perd ou prend le focus sont recomposées, et aucune tuile ne l'est quand un visuel devient vérifié

#### Scenario: focus qui passe
- **WHEN** le focus traverse trois tuiles en moins de 0,5 s chacune, puis reste sur la dernière
- **THEN** la préparation du panneau Top Shelf n'est demandée que pour la dernière tuile, 0,5 s après que le focus s'y est posé

**Détails.** — Sélecteurs du style du héro : Les tags SHALL être « hero-capsule », « hero-clock », « settings-gear », « dock-glass », « hero-open », « hero-metadata », « hero-progress », « hero-poster », « hero-header », « hero-header-label », « hero-source-icon », « hero-details », « hero-progress-bar », « hero-remaining ». Cas « assertions de style du héro » : quand « Couverture du style tvOS » vérifie le héro, ces sélecteurs identifient les surfaces et métadonnées sans capture d'image. — Sélecteurs du style des apps et menus : Les tags SHALL être « app-menu », « menu-glass », « menu-thumbnail », « menu-dock-full », « move-banner », préfixes « app-banner-<package> », « app-icon-<package> », « app-tile-<package> », « app-tile-art-<package> » (visuel transformé au focus), « app-thumbnail-<package> », « menu-action-<action> », « settings-category-<CATEGORY> », « source-row-<package> », « apps-row-<package> », « apps-add », « apps-unhide-all ». Cas « assertions du menu et des apps » : quand « Couverture du style tvOS » vise une app, un menu ou réglage, ces sélecteurs identifient les éléments et le visuel des tuiles avec ses transformations de focus.

### Requirement: Sélecteurs de l'écran d'accueil
Les écrans 8.2/8.4/8.8/8.10–8.15/8.17–8.21 et 9.1–9.16 et la ligne des réglages SHALL exposer des testTags stables, utilisés par les tests Compose TV à la place du texte ou de la position, pour vérifier ordre, focus, D-pad, états, fermeture définitive et synthèse settings. Les écrans Tsuyu SHALL suivre leurs sélecteurs.

#### Scenario: ordre et focus initial
- **WHEN** le test compose l'accueil avec le parcours à afficher, rien n'étant fait, sans Tsuyu disponible, puis avec Tsuyu disponible
- **THEN** « setup-panel » est affiché par-dessus « zone-hero » ; « setup-mascot » est à gauche de « setup-title » ; sans Tsuyu, « setup-choice-auto » puis « setup-choice-manual » sont affichés de haut en bas avec les états « À configurer » et « À faire » et « setup-choice-auto » a le focus ; avec Tsuyu, « setup-choice-tsuyu », « setup-choice-auto » puis « setup-choice-manual » sont affichés et « setup-choice-tsuyu » a le focus ; « setup-hint » est à gauche de « setup-later »

#### Scenario: navigation
- **WHEN** le test presse bas quatre fois, haut quatre fois, puis gauche et droite sur 9.1, puis gauche et droite sur 8.4, 8.8, 8.11 et 8.17, puis haut et bas sur 9.11
- **THEN** sur 9.1 le focus suit « setup-choice-tsuyu », « setup-choice-auto », « setup-choice-manual », « setup-later » sans boucle et gauche et droite ne changent rien ; sur les écrans à deux boutons, gauche et droite passent d'un bouton à l'autre sans boucle ; sur 9.11, haut et bas passent de « setup-more-keep » à « setup-more-disable » sans boucle ; « zone-hero », « zone-dock », « hero-capsule » et « settings-gear » ne prennent jamais le focus tant que « setup-panel » est affiché

#### Scenario: guide du débogage en deux temps
- **WHEN** le double déclare les options pour les développeurs masquées, puis affichées, puis le débogage activé
- **THEN** « setup-debug-step-1-state » et « setup-debug-step-2-state » affichent « À faire » et « setup-debug-open » ouvre « À propos » ; puis « setup-debug-step-1-state » affiche « Fait » et « setup-debug-open » ouvre les options pour les développeurs ; puis l'écran suivant de la façon choisie s'affiche sans touche pressée

#### Scenario: mascotte
- **WHEN** le test affiche chacun des écrans 8.2, 8.4, 8.8, 8.10 à 8.17 et 9.1 à 9.16
- **THEN** « setup-mascot » existe sur les panneaux du parcours et n'existe pas dans « confirm-disable », « confirm-restore » ni « setup-details » ; « setup-step-counter » existe sur les écrans d'étape de la configuration automatique ouverts depuis la première page et n'existe pas ailleurs

#### Scenario: page Par autorisations
- **WHEN** le test ouvre « setup-manual » sur un appareil avec gestionnaire d'auto-démarrage du constructeur sans écran retenu, l'option de démarrage activée et la superposition manquante
- **THEN** « setup-manual-home », « setup-manual-boot », « setup-manual-overlay », « setup-manual-vendor-boot » puis « setup-manual-tip » et « setup-manual-finish » sont affichés de haut en bas ; « setup-manual-vendor-boot-state » affiche « Indisponible » ; « setup-manual-tip » n'est pas focalisable ; la première ligne qui n'est pas « Fait » a le focus

#### Scenario: états affichés
- **WHEN** le test compose une ligne dans chacun des états qui la concernent, avec et sans le focus
- **THEN** « <ligne>-state » affiche le libellé ; « <ligne>-icon-done », « <ligne>-icon-running » ou « <ligne>-icon-problem » existe selon le type d'« État de ligne » (`launcher-shell`), et aucun pour un état neutre ; l'icône a la couleur du texte, qui finit au même bord droit avec ou sans elle ; en « Indisponible » et « Indisponible sur cette TV », la ligne prend le focus et OK n'ouvre rien

#### Scenario: ordre des contrôles de la catégorie
- **WHEN** le test ouvre la catégorie « Écran d'accueil » des réglages
- **THEN** « setting-upnext-visible », « setting-upnext-position », « setting-launcher-group » et « setting-launcher-guide » sont affichés de haut en bas ; « setting-upnext-visible » a le focus ; « setting-launcher-group » n'est pas focalisable ; aucun des anciens testTags n'existe

#### Scenario: panneau depuis les réglages
- **WHEN** le test presse OK sur « setting-launcher-guide », puis Retour
- **THEN** « launcher-panel » s'affiche par-dessus « settings-home-screen » avec « launcher-panel-relaunch » focalisé ; après Retour, il n'existe plus, les réglages sont toujours affichés, « setting-launcher-guide » a le focus et le drapeau du parcours automatique n'est pas modifié

#### Scenario: synthèse de la ligne des réglages
- **WHEN** le test affiche « Écran d'accueil » avec rien de fait, puis la voie automatique active, puis la voie par autorisations en partie, puis bloquée
- **THEN** « setting-launcher-guide-state » et « setting-launcher-guide-detail » affichent « À configurer » et « Automatique : à configurer · Par autorisations : à faire », « Actif » (avec « setting-launcher-guide-icon-done ») et « Automatique : actif · Par autorisations : non utilisée », « En partie » et « Automatique : à configurer · Par autorisations : en partie », « Bloqué » (avec « setting-launcher-guide-icon-problem ») et « Automatique : à configurer · Par autorisations : bloquée »

**Détails.** — Cadre du parcours testé : Les tags communs SHALL être « setup-panel » (voile/panneau), « setup-mascot », « setup-step-counter » (Étape X sur N), « setup-title », « setup-description », « setup-hint ». La mascotte SHALL être absente des dialogues/détails ; le compteur absent de la première page, « setup-manual », détails, dialogues, panneau et écrans ouverts depuis lui. Cas « éléments présents selon l'écran » : quand un écran de parcours est testé, les scénarios de mascotte et de repère de « Sélecteurs de l'écran d'accueil » suivent launcher-shell ; « setup-details » et « setup-manual » n'ont pas de compteur ; la synthèse suit « Réglages du launcher système » de settings. — Sélecteurs des étapes : Les choix, le guide et l'autorisation ADB SHALL exposer les tags par écran ci-dessous. Les erreurs SHALL exposer « setup-error », « setup-error-title » et « setup-error-detail ». Les tags de la séquence SHALL inclure « setup-progress », « setup-step-boot », « setup-step-home », « setup-step-verify » et « setup-step-stock ». Cas « choix et guide » : quand les écrans 8.2/9.1 et 9.2/9.3/8.10 sont testés, les choix exposent « setup-choice-tsuyu », « setup-choice-auto », « setup-choice-manual », « setup-later » ; le guide « setup-debug », « setup-debug-step-1 », « setup-debug-step-2 », « setup-debug-open », « setup-debug-back ». Cas « autorisation ADB » : quand 8.4/8.11 est testé, les tags sont « setup-authorize », « setup-authorize-step-1 », « setup-authorize-step-2 », « setup-authorize-status », « setup-authorize-continue », « setup-authorize-retry », « setup-authorize-back ». — Sélecteurs des résultats : Les résultats effectif, secours, dernier choix et échec SHALL exposer les tags ci-dessous, en conservant leurs scénarios d'ordre, focus et fermeture de « Sélecteurs de l'écran d'accueil ». Cas « succès et dernier choix » : quand 9.13 ou 9.11 est testé, 9.13 expose « setup-done », « setup-done-tip », « setup-done-repair », « setup-done-details », « setup-done-finish » ; 9.11 expose « setup-more », « setup-more-keep », « setup-more-disable ». Cas « secours et échec » : quand 9.12 ou 8.12 est testé, 9.12 expose « setup-fallback », « setup-fallback-home », « setup-fallback-overlay », « setup-fallback-boot », « setup-fallback-repair », « setup-fallback-tip », « setup-fallback-details », « setup-fallback-finish » ; 8.12 expose « setup-failed », « setup-failed-close », « setup-failed-retry ». — Sélecteurs des panneaux et dialogues : Autorisations, détails, panneau Launcher et confirmations SHALL exposer les tags ci-dessous. Les réglages SHALL exposer « setting-launcher-group » et « setting-launcher-guide ». Chaque ligne SHALL ajouter « <ligne>-title », « <ligne>-detail » et « <ligne>-state », et une seule icône, « <ligne>-icon-done », « <ligne>-icon-running » ou « <ligne>-icon-problem », si son état n'est pas neutre. Cas « autorisations et détails » : quand 8.13 ou 8.14/9.16 est testé, 8.13 expose « setup-manual », « setup-manual-home », « setup-manual-boot », « setup-manual-overlay », « setup-manual-vendor-boot », « setup-manual-tip », « setup-manual-finish » ; les détails exposent « setup-details », « setup-details-item-<réglage> », « setup-details-close ». Cas « panneau et confirmations » : quand 9.14/9.15/8.21 ou les dialogues 8.8/8.17 sont testés, le panneau expose « launcher-panel », « launcher-panel-auto », « launcher-panel-tsuyu », « launcher-panel-manual », « launcher-panel-relaunch », « launcher-panel-replace », « launcher-panel-restore » ; les dialogues exposent « confirm-disable » / « confirm-restore » et chacun « <dialogue>-title », « <dialogue>-text », « <dialogue>-accept », « <dialogue>-cancel ». — Sélecteurs retirés du parcours : Les anciens tags « onboarding-* », « setting-home-role », « setting-boot-start », « setting-accessibility-home », « launcher-overlay-* », « setup-debug-status » et « setup-more-home » ne SHALL plus exister. Cas « absence des anciens sélecteurs » : quand les tests du parcours recherchent les anciens tags, ils ne correspondent à aucun élément, les sélecteurs des écrans actuels servant aux assertions.

### Requirement: Couverture du parcours avec Tsuyu
Le parcours avec Tsuyu et la réparation automatique (`tsuyu-access`, `launcher-shell`) SHALL être couverts en JUnit et en tests Compose à la taille d'une TV (`w960dp-h540dp-xhdpi`), sans réseau, sans Tsuyu réel ni connexion ADB réelle. Des doubles contrôlés SHALL fournir la source des releases de Tsuyu, le téléchargement, l'installateur du système, la présence et la version de Tsuyu, l'API Shizuku, le service lancé par Tsuyu, le numéro de démarrage et le test du port.

#### Scenario: installation vérifiée
- **WHEN** le double de téléchargement rend successivement un fichier de mauvaise taille, de mauvaise empreinte, d'un autre paquet, signé par un autre certificat, puis un fichier conforme
- **THEN** les quatre premiers sont supprimés sans appel à l'installateur et affichent « tsuyu-install-error » avec la cause attendue ; seul le dernier est transmis à l'installateur

#### Scenario: parcours complet avec Tsuyu
- **WHEN** le test choisit « setup-choice-tsuyu », débogage désactivé et Tsuyu absent, puis simule le retour avec le débogage activé, l'installation réussie, Tsuyu démarré et l'autorisation accordée
- **THEN** « setup-debug », « tsuyu-install », « tsuyu-start », « tsuyu-authorize » puis « setup-progress » s'affichent dans cet ordre avec « setup-step-counter » de « Étape 1 sur 5 » à « Étape 5 sur 5 », et aucune connexion ADB de SygixOs n'est ouverte

#### Scenario: port injoignable avant le téléchargement
- **WHEN** le double du port déclare le port injoignable au retour du guide du débogage, sur le parcours avec Tsuyu
- **THEN** aucun téléchargement n'est demandé et la première page 8.2 s'affiche

#### Scenario: tout par OK
- **WHEN** le test, avec des doubles qui reproduisent la TV de référence (vérification négative de l'écran d'accueil), ne presse que OK sur chaque écran de SygixOs et simule l'acceptation des écrans d'Android et de Tsuyu
- **THEN** le dernier écran est « setup-fallback » avec « setup-fallback-repair », aucune désactivation n'a été envoyée et « confirm-disable » ne s'est jamais affiché

#### Scenario: autorisation refusée puis plus demandée
- **WHEN** le double de l'API Shizuku refuse l'autorisation, puis indique que Tsuyu ne présentera plus de demande
- **THEN** « tsuyu-authorize-retry » est focalisé après le premier refus, puis « tsuyu-authorize-skip » remplace « tsuyu-authorize-retry » ; aucune opération n'est envoyée

#### Scenario: réparation automatique
- **WHEN** le double déclare Tsuyu « Actif », le service de la touche Home posé par SygixOs activé mais non connecté au terme de l'attente, puis le simule de nouveau au retour au premier plan suivant du même démarrage, puis après un nouveau démarrage
- **THEN** une seule réparation est envoyée par démarrage, dans l'ordre autorisation du constructeur puis retrait et remise du service, les autres services conservés, et elle est enregistrée pour « setup-details »

#### Scenario: réparation interdite
- **WHEN** le double déclare le service désactivé par l'utilisateur, ou l'accueil d'origine réactivé, ou Tsuyu « Arrêté »
- **THEN** aucune opération privilégiée n'est envoyée

#### Scenario: Tsuyu arrêté pendant la connexion
- **WHEN** le double de Tsuyu s'arrête pendant une activation du service, puis pendant une configuration, et que le test presse OK sur la ligne de « Télécommande »
- **THEN** la ligne est « Démarrer Tsuyu », « remote-add » affiche « Nécessite Tsuyu », OK ouvre « tsuyu-start » sans ouvrir Tsuyu, et la voie automatique reste « À configurer »

#### Scenario: Tsuyu actif qui ne répond pas
- **WHEN** le double de Tsuyu reste « Actif » mais ne répond pas à une configuration, depuis la première page puis depuis le panneau
- **THEN** « setup-error-title » affiche « Configuration interrompue » sur la page de départ, entière à l'écran, focus inchangé, puis disparaît à l'essai suivant et à la réouverture

#### Scenario: états de Tsuyu dans le panneau
- **WHEN** le test affiche « launcher-panel » avec Tsuyu absent et une release connue, puis absent sans release, puis installé arrêté, non autorisé, en version d'API 12, actif, puis, le port injoignable, absent, arrêté et actif
- **THEN** « launcher-panel-tsuyu-state » affiche « À installer », la ligne n'existe pas, puis « Arrêté », « À autoriser », « À mettre à jour », « Actif » avec « launcher-panel-tsuyu-icon-done », puis « Indisponible sur cette TV », « Arrêté » et « Actif »

## REMOVED Requirements

### Requirement: Couverture du volet Applications cachées
**Reason**: l'exigence « Applications cachées » de settings est remplacée par « Catégorie « Applications » » et « Contenus retirés dans « Écran d'accueil » ».
**Migration**: « Couverture de la catégorie « Applications » » et « Couverture des contenus retirés d'À suivre » reprennent chaque cas encore valable, avec leurs sélecteurs.

## ADDED Requirements

### Requirement: Sélecteurs des applications de la grille
Les éléments de désinstallation, d'ajout, de recherche et de gestion des applications SHALL exposer des testTags stables, avec des paquets fictifs dans les tests.

#### Scenario: sélection par tag
- **WHEN** un test cible un de ces éléments
- **THEN** il utilise, en plus des tags existants : dans la grille et le menu, « menu-action-uninstall », « menu-uninstall-system » pour la raison affichée, « menu-action-remove » et « add-app-tile » ; dans le panneau, « add-app-panel », « add-app-write-error », « add-app-row-<package> », « add-app-action-<package> » et « add-app-help » ; dans les réglages, « settings-category-APPS », « apps-pane », « apps-add », « apps-group-hidden », « apps-unhide-all », « apps-show-more », « apps-group-grid », « apps-row-<package> », « apps-switch-<package> » ; dans l'un et l'autre, « search-field », « search-text » pour le texte, l'indication ou le message affiché, « search-mic » et « search-no-result »

### Requirement: Couverture de la désinstallation
La désinstallation SHALL être testée avec un double d'Android qui enregistre la demande et décide de la présence de l'app, sans émulateur, réseau ni attente réelle, à la taille TV et sans dépendre de l'ordre des tests.

#### Scenario: demande et issues
- **WHEN** le test choisit « menu-action-uninstall » depuis la grille, le dock, puis une ligne des réglages, et que le double annule, supprime l'app, la supprime après le retour, ou refuse d'ouvrir la demande
- **THEN** une seule demande est faite pour le bon paquet ; la tuile ou la ligne garde le focus dans le premier cas, sa voisine le prend dans le deuxième, à la disparition seulement dans le troisième, et le quatrième affiche le message en gardant le focus

#### Scenario: app du système grisée
- **WHEN** le menu s'ouvre sur une app du système, puis sur une app du système mise à jour
- **THEN** « menu-action-uninstall » est la dernière action, focusable, avec « menu-uninstall-system », et OK ne fait aucune demande

#### Scenario: retour sans changement d'écran
- **WHEN** l'activité passe en pause puis revient, puis est arrêtée puis revient, avec une demande ouverte depuis une rangée profonde, depuis le dock et depuis une ligne des réglages, par Retour puis par la touche Home
- **THEN** zone, défilement et focus sont ceux d'avant ; le lecteur vidéo de test ne reçoit aucune demande depuis la grille et, depuis le dock, au plus celle du programme déjà affiché ; ni l'écran de démarrage ni une proposition de suivi n'apparaît

### Requirement: Couverture de l'ajout d'applications
La tuile et le panneau d'ajout SHALL être testés à la taille TV avec une source d'apps de test, une horloge virtuelle et un stockage temporaire propre à chaque test ; les règles de présence, de place, de conservation et de retrait SHALL être testées sans interface.

#### Scenario: présence de la tuile
- **WHEN** la source contient une app TV visible, une épinglée, une cachée, une cachée désinstallée, une app ajoutée, une app à icône ordinaire et SygixOs, puis que le test ajoute, réaffiche, cache, retire, installe et désinstalle
- **THEN** seules l'app cachée installée et l'app à icône ordinaire sont à ajouter au départ, et « add-app-tile » existe exactement quand une app est à ajouter, y compris à la première image rendue depuis le cache ; sans app dans la grille ni dock, bas depuis le héro lui donne le focus

#### Scenario: place et appui long
- **WHEN** le test affiche 4, 5 puis 6 apps, maintient OK sur « add-app-tile », puis déplace la dernière app vers la droite et vers le bas
- **THEN** la tuile est toujours la dernière, l'appui long n'ouvre rien, relâchement compris, et l'app déplacée ne la dépasse pas

#### Scenario: dernière tuile disparue
- **WHEN** la dernière app, focusée, est cachée, retirée puis désinstallée, avec d'autres apps puis seule, avec et sans autre app à ajouter, et que « add-app-tile », focusée, disparaît à son tour
- **THEN** le focus va à la tuile qui prend la position, sinon à la précédente, sinon au héro, et Haut, Bas et Retour répondent

#### Scenario: ajouts dans le panneau
- **WHEN** le test ajoute une app au milieu de la liste, puis la dernière ligne, et que l'app de la ligne focusée est désinstallée
- **THEN** la ligne suivante, sinon la précédente, a le focus, et « add-app-action-<package> » n'existe que sur elle

#### Scenario: fermeture et focus
- **WHEN** le test ferme par Retour après un ajout, puis sans ajout, puis vide la liste par un ajout, avec et sans texte de recherche, puis par une désinstallation, depuis la grille et depuis « apps-add »
- **THEN** « add-app-panel » disparaît à chaque fois et le focus suit « Panneau d'ajout d'applications » et « panneau fermé de lui-même » ; un filtre sans résultat le laisse ouvert

#### Scenario: Home panneau ouvert
- **WHEN** le test ajoute une app puis envoie la touche Home, panneau ouvert depuis la grille, puis depuis les réglages
- **THEN** « add-app-panel » et les réglages disparaissent, le héro a le focus et l'app ajoutée est dans la grille

#### Scenario: conservation des ajouts
- **WHEN** le test ajoute une app sans ordre enregistré, avec un ordre enregistré, puis après l'installation d'une app TV absente de cet ordre, relit le stockage, met à jour, désactive, désinstalle puis réinstalle une app ajoutée et épinglée, lui donne une icône TV, puis la retire de la grille et l'ajoute de nouveau
- **THEN** place, épinglage, unicité de la tuile et action du menu suivent « Applications ajoutées » de launcher-shell à chaque étape

#### Scenario: mise à jour ciblée
- **WHEN** le test compte les lectures au démarrage, puis pendant l'installation, la mise à jour et la désinstallation d'une app, un ajout, un retrait, un changement d'image et un changement de langue, puis fait échouer une lecture, avec puis sans liste connue
- **THEN** toutes les apps sont lues une fois au démarrage et une fois au changement de langue, la seule app concernée pour un changement de paquet, aucune sinon ; aucun ajout ni retrait ne relit le héro ou À suivre ; après un échec, la dernière liste connue reste, sinon seules les apps cachées sont à ajouter

#### Scenario: échec d'enregistrement
- **WHEN** le stockage de test refuse d'écrire pendant un ajout, puis l'accepte
- **THEN** « add-app-write-error » est affiché et la ligne reste avec le focus, puis le message et la ligne disparaissent

### Requirement: Couverture de la recherche et de la dictée
Le champ SHALL être testé à la taille TV dans le panneau d'ajout et dans la catégorie « Applications », avec un double du service de reconnaissance, de la permission, du focus audio et du focus de la fenêtre, et une horloge virtuelle. Aucun test ne SHALL utiliser un micro, le réseau, un vrai service ou une attente réelle.

#### Scenario: seuil et navigation
- **WHEN** chaque liste s'ouvre avec 7 apps, puis 8, que leur nombre change, et que le test presse chaque flèche sur « search-field » et « search-mic », sans puis avec un texte
- **THEN** « search-field » est absent puis présent et le reste ; chaque flèche déplace le focus comme prévu par « navigation du champ » et l'écran qui porte le champ, sans déplacer le curseur

#### Scenario: filtre
- **WHEN** le test écrit lettre par lettre un nom sans ses accents ni ses majuscules, puis un texte sans résultat, presse Retour deux fois, depuis le champ, le bouton puis une ligne, et fait disparaître la seule ligne trouvée, focusée
- **THEN** les lignes suivent chaque lettre, « search-no-result » cite le texte, le premier Retour efface et donne le focus au champ, le second ferme l'écran, et le champ prend le focus de la ligne disparue ; « add-app-panel » garde son rectangle et « add-app-help » suit chaque état

#### Scenario: clavier du système
- **WHEN** « search-field » prend le focus, puis reçoit OK, puis un texte entier en une fois, comme celui d'un clavier qui dicte
- **THEN** le clavier n'est demandé qu'à OK, le filtre est celui d'un texte frappé, et aucune permission n'est demandée

#### Scenario: dictée
- **WHEN** le double est prêt, rend deux textes provisoires puis un résultat final, avec une demande venue de « search-mic », puis de la touche de recherche
- **THEN** « search-text » montre « Parlez maintenant… » puis chaque texte, la liste suit, « search-mic » a le focus et indique l'écoute jusqu'au résultat, et les deux demandes donnent les mêmes états

#### Scenario: fins de l'écoute
- **WHEN** l'écoute finit par un second OK, Retour, un déplacement du focus, la fermeture de l'écran, une pause de l'activité, la perte de focus de la seule fenêtre du champ, 10 secondes virtuelles, un silence ou une erreur, avec puis sans texte provisoire
- **THEN** à chaque fois le double est détruit une seule fois, le focus audio est rendu et le texte déjà reconnu reste ; sans texte, « search-text » montre le message prévu après un silence, une erreur ou le délai, et aucun message sinon

#### Scenario: permission
- **WHEN** le double de la permission l'accorde, la refuse une première fois, puis une seconde
- **THEN** l'écoute démarre sans second appui dans le premier cas ; à chaque refus, le même message s'affiche, « search-mic » a le focus et le clavier s'ouvre toujours

#### Scenario: touche de recherche consommée ou non
- **WHEN** l'appui, les répétitions et le relâchement de la touche de recherche sont envoyés dans le panneau et dans les réglages, avec un champ, sans champ, sans service de reconnaissance, puis dans un menu ouvert au-dessus de la catégorie qui a un champ
- **THEN** tous sont consommés dans le premier cas et une seule écoute démarre ; aucun ne l'est dans les autres ; sans service, « search-mic » n'existe pas et droite depuis « search-field » ne fait rien

#### Scenario: langue et manifeste
- **WHEN** l'interface et la TV ont la même langue, puis deux langues différentes, dans chacune des cinq langues, et que le manifeste fusionné est lu
- **THEN** la langue envoyée suit « langue de la dictée » ; le manifeste déclare la permission du micro, le micro comme non obligatoire et la recherche des services de reconnaissance

### Requirement: Couverture de la catégorie « Applications »
La catégorie « Applications » des réglages SHALL être couverte par des tests Compose à la taille TV (`@Config(qualifiers = "fr-w960dp-h540dp-xhdpi")`), avec des données déterministes ; l'ordre des lignes et la reprise d'une app enlevée SHALL être testés sans interface.

#### Scenario: contenu et focus initial
- **WHEN** la catégorie est ouverte avec des apps cachées, TV, épinglée et ajoutée, puis avec un seul groupe, sans app à ajouter, sous le seuil de recherche, puis sans app installée
- **THEN** le champ, « apps-add », les intertitres et les lignes suivent l'ordre spécifié, chaque élément sans objet est absent, et droite donne le focus au premier contrôle présent, ou le laisse sur « settings-category-APPS »

#### Scenario: recherche
- **WHEN** cinq apps sont cachées et que le test cherche une app repliée, une app de la grille, puis un texte sans résultat, bascule une ligne trouvée, ouvre son menu, puis change de catégorie et revient
- **THEN** seules les apps trouvées et leur intertitre sont rendus, sans « apps-unhide-all » ni « apps-show-more », avec « apps-add » au-dessus ; la ligne basculée reste, et le champ est vide au retour

#### Scenario: enlever puis reprendre
- **WHEN** le test presse OK sur une app TV épinglée puis sur une app ajoutée et déplacée, presse OK de nouveau, la retire puis l'ajoute par le panneau, puis refait le premier appui, quitte la catégorie et la rouvre
- **THEN** l'app sort de la grille et du dock avec sa ligne en place, revient par le switch à la même place avec la même épingle, par le panneau en fin de grille sans épingle, puis, la catégorie rouverte, l'app TV est dans « Cachées » et l'app ajoutée est absente ; dock rempli entre-temps, l'app revient sans épingle

#### Scenario: groupe des cachées
- **WHEN** cinq apps, quatre, puis une seule sont cachées, que le test déplie le groupe, enlève une app de « Dans la grille », valide « apps-unhide-all », change de catégorie et revient
- **THEN** trois lignes et le libellé prévu sont rendus, la quatrième a le focus après le dépliage, toutes les apps du groupe reviennent sans que lignes ni focus bougent, l'app enlevée reste hors de la grille, et « apps-unhide-all » n'existe pas pour une seule app

#### Scenario: menu d'une ligne
- **WHEN** le test maintient OK sur une app TV, une app ajoutée, une app du système et une app au switch désactivé, choisit chaque action, puis Retour
- **THEN** le menu a les actions prévues dans l'ordre, sans « Déplacer », le relâchement ne bascule rien, « Cacher » et « Retirer de la grille » laissent la ligne en place, et le focus revient à la ligne

#### Scenario: éléments apparus ou disparus
- **WHEN** un switch réaffiche la dernière app à ajouter, puis la recache, une app TV est installée, et l'app de la ligne focusée est désinstallée jusqu'à vider le volet, sur une liste plus haute que l'écran
- **THEN** « apps-add » disparaît et ne revient qu'à la prochaine entrée ; le focus reste sur la ligne, à la même hauteur à l'écran, puis suit la position dans le volet, jusqu'à « settings-category-APPS »

#### Scenario: longue liste, bords et retour
- **WHEN** le test parcourt une liste plus haute que l'écran dans les deux sens, presse haut et bas aux bords, droite, gauche puis droite, puis Retour
- **THEN** l'élément focusé est toujours affiché, les bords et droite ne déplacent rien, gauche rend « settings-category-APPS », droite rend le premier contrôle avec les lignes conservées, et Retour ferme les réglages

#### Scenario: échec d'enregistrement
- **WHEN** le stockage de test refuse d'écrire pendant une bascule puis pendant « apps-unhide-all »
- **THEN** les switches montrent les valeurs enregistrées, le message est affiché une fois par essai et le focus ne bouge pas

### Requirement: Couverture des contenus retirés d'À suivre
Le groupe « Retirés d'À suivre » de la catégorie « Écran d'accueil » SHALL être couvert à la taille TV, avec des contenus déterministes.

#### Scenario: place et navigation
- **WHEN** deux contenus sont retirés à des instants différents
- **THEN** « hidden-group-upnext » est sous « setting-visual-motion » et au-dessus de « Launcher système », les « hidden-content-row-<clé> » (clé sérialisée) vont du retrait le plus récent au plus ancien, « hidden-content-action-<clé> » n'existe que sur la ligne focusée, et le D-pad traverse le groupe dans les deux sens sans s'arrêter sur un intertitre

#### Scenario: réafficher jusqu'au dernier
- **WHEN** le test presse OK sur une ligne du milieu, puis sur la dernière, puis sur la seule restante
- **THEN** chaque contenu quitte l'ensemble persisté, le focus va à la ligne suivante, puis à la précédente, puis à « setting-visual-motion », et « hidden-group-upnext » n'existe plus

#### Scenario: limite et dépliage
- **WHEN** quatre contenus sont retirés et que le test valide « hidden-show-more-upnext », change de catégorie et revient
- **THEN** trois lignes et « Afficher l'autre » sont rendues, la quatrième a le focus après le dépliage, et le groupe est replié au retour

#### Scenario: aucun contenu
- **WHEN** aucun contenu n'est retiré
- **THEN** « hidden-group-upnext » n'existe pas et bas depuis « setting-visual-motion » atteint la ligne de « Launcher système »

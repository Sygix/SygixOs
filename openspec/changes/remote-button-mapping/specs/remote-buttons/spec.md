# Spec Delta

## Purpose

Faire marcher chaque touche de la télécommande dès l'installation, y compris quand l'accueil Google TV est désactivé, et laisser l'utilisateur leur donner une autre action, dans SygixOs comme dans toutes les applications.

## ADDED Requirements

### Requirement: Fonction d'origine par défaut
Sans choix de l'utilisateur, une touche SHALL garder la fonction que la TV lui donne, dans SygixOs et dans toutes les applications. SygixOs SHALL alors laisser l'événement au système sans le consommer ni ajouter d'action, sauf « Remappage par défaut ».

#### Scenario: bouton d'application non réglé
- **WHEN** l'utilisateur presse le bouton Netflix sans l'avoir réglé, dans SygixOs ou dans une autre application, et que la TV sait le traiter
- **THEN** la TV ouvre Netflix comme sans SygixOs, une seule fois

#### Scenario: touche utilisée par une application
- **WHEN** une application au premier plan utilise une touche non réglée, par exemple une touche de couleur ou Chaîne +
- **THEN** l'application la reçoit normalement

#### Scenario: service non connecté
- **WHEN** le service de SygixOs n'est pas activé, est bloqué ou a été arrêté
- **THEN** toutes les touches, réglées ou non, gardent leur fonction d'origine dans les autres applications, sans erreur affichée

### Requirement: Identité d'une touche
Une touche SHALL être reconnue par son code Android et, quand il apporte une information, son code matériel : deux boutons de même code Android et de codes matériels différents sont deux touches. Une touche que SygixOs connaît, par la table du firmware ou par sa liste, SHALL rester une seule touche quel que soit son code matériel, affichée ou non dans la liste. Une touche sans aucun code distinctif ne SHALL jamais être réglée ni remappée.

#### Scenario: deux boutons au même code Android
- **WHEN** une télécommande envoie le même code Android, inconnu de SygixOs, pour deux boutons, avec deux codes matériels différents
- **THEN** chacun se règle séparément, et régler l'un ne change pas l'autre

#### Scenario: touche connue ajoutée par un appui
- **WHEN** l'utilisateur ajoute par un appui une touche que SygixOs connaît, avant ou après la désactivation de l'accueil d'origine
- **THEN** la liste ne montre qu'une ligne pour cette touche, et le réglage de cette ligne s'applique à l'appui

#### Scenario: code matériel sans information
- **WHEN** le code matériel est nul ou celui que Linux donne à toute touche inconnue (240)
- **THEN** seul le code Android identifie la touche

#### Scenario: touche impossible à distinguer
- **WHEN** ni le code Android ni le code matériel ne distinguent la touche
- **THEN** elle n'est pas réglable, et la règle « Touches non réglables signalées » s'applique

### Requirement: Fonction d'origine reconnue
SygixOs SHALL déduire la fonction d'origine d'une touche de la table des touches du firmware, qui associe une touche à l'application qui la traite, puis de sa liste de touches connues par marque. Sans information, il SHALL afficher « Fonction d'origine » et ne SHALL rien supposer.

#### Scenario: application connue
- **WHEN** la table associe une touche à une application installée et activée, autre que l'accueil d'origine ou un composant connu pour lui renvoyer les touches
- **THEN** la touche est affichée avec le nom de cette application, suivi de « d'origine »

#### Scenario: touche confiée à l'accueil d'origine
- **WHEN** la table confie à l'accueil d'origine, directement ou par un relais, une touche connue comme le bouton d'une application
- **THEN** la touche est affichée avec le nom de cette application, pas celui de l'accueil

#### Scenario: touche inconnue
- **WHEN** une touche ajoutée par l'utilisateur n'est ni dans la table ni dans la liste connue
- **THEN** elle est affichée avec « Fonction d'origine », et elle garde cette fonction tant qu'elle n'est pas réglée

#### Scenario: application introuvable
- **WHEN** la table cite une application dont Android ne permet pas à SygixOs de connaître l'état, pour une touche qui n'est pas un bouton d'application ou de TV connu
- **THEN** la touche est affichée avec « Fonction d'origine » et n'est ni remappée ni signalée « Sans effet »

#### Scenario: table illisible
- **WHEN** la table ne peut pas être lue
- **THEN** la liste connue sert seule, les touches ajoutées par l'utilisateur restent réglables et aucune erreur ne bloque les réglages

### Requirement: Remappage par défaut
Quand l'accueil d'origine est désactivé, une touche sans choix dont l'application est désactivée, absente ou connue pour renvoyer la touche à cet accueil SHALL recevoir l'action équivalente si elle est disponible : réglages Android pour Réglages, TV en direct pour Guide, « Choix de la source » pour Source et TV, l'application du bouton pour un bouton d'application connu et installé. Sinon elle SHALL rester au système et être signalée « Sans effet ».

#### Scenario: touche Réglages
- **WHEN** l'accueil Google TV est désactivé, que la touche Réglages n'est pas réglée et que l'utilisateur la presse dans SygixOs ou dans une autre application
- **THEN** les réglages Android s'ouvrent, que la télécommande envoie le code Réglages ou le code de notification utilisé par plusieurs marques

#### Scenario: touche Guide
- **WHEN** l'accueil Google TV est désactivé, que la touche Guide n'est pas réglée et que la TV accepte l'ouverture de la TV en direct
- **THEN** la touche ouvre la TV en direct, sur le guide si l'application de TV le permet

#### Scenario: touche Source
- **WHEN** l'accueil Google TV est désactivé et que la touche Source, non réglée, était traitée par lui
- **THEN** « Choix de la source » s'ouvre, dans SygixOs comme dans une autre application

#### Scenario: touche Source gérée par la TV
- **WHEN** l'application du constructeur qui affiche son propre panneau de sources est installée et activée
- **THEN** SygixOs laisse la touche Source au système, et un seul panneau s'ouvre

#### Scenario: bouton d'application connu
- **WHEN** l'accueil Google TV est désactivé et que l'utilisateur presse un bouton dont le code est connu pour la marque de la TV, l'application étant installée
- **THEN** cette application s'ouvre, une seule fois, même si un composant encore actif de la TV était censé traiter la touche ; un bouton TV connu ouvre de même la TV en direct

#### Scenario: relais encore actif
- **WHEN** l'accueil Google TV est désactivé et que la TV confie Réglages ou Source à un composant actif connu pour les renvoyer à cet accueil
- **THEN** la touche est remappée comme si ce composant était désactivé

#### Scenario: sans équivalent
- **WHEN** une touche n'est plus traitée et qu'aucune action équivalente n'est disponible
- **THEN** l'événement est laissé au système et la touche est « Sans effet », prête à être réglée ; pressée dans SygixOs, le service étant connecté, un message court indique qu'elle n'a plus d'effet et se règle dans « Télécommande »

#### Scenario: accueil Google TV actif ou rétabli
- **WHEN** l'accueil d'origine est actif, ou redevient actif
- **THEN** aucune touche n'est remappée par défaut et chacune a sa fonction d'origine, au plus tard au retour suivant dans SygixOs

#### Scenario: affichage
- **WHEN** une touche est remappée par défaut
- **THEN** elle s'affiche et se modifie comme une touche réglée par l'utilisateur ; aucun texte ne la distingue ni ne dit que SygixOs l'a choisie

#### Scenario: fonction d'origine choisie
- **WHEN** l'utilisateur choisit « Fonction d'origine » pour une touche remappée par défaut ou « Sans effet »
- **THEN** elle est laissée au système, sans remappage ni message, jusqu'à un autre choix ou « Rétablir toutes les touches »

#### Scenario: choix prioritaire
- **WHEN** l'utilisateur a choisi une action pour une touche sans effet
- **THEN** c'est cette action qui s'exécute, avant comme après le rétablissement de l'accueil Google TV

### Requirement: Autre application de touches
Android donne chaque appui à tous les services qui filtrent les touches, sans leur dire si l'un d'eux a agi. Quand le service d'une autre application installée par l'utilisateur est activé et peut les filtrer, SygixOs SHALL suspendre le remappage par défaut et tout message « Sans effet », et n'agir que sur Home et les touches réglées dans SygixOs. Il SHALL reprendre seul quand ce service s'arrête.

#### Scenario: bouton déjà réglé dans l'autre application
- **WHEN** une autre application de touches donne au bouton Netflix une application, que ce bouton n'est pas réglé dans SygixOs et que l'utilisateur le presse, l'accueil Google TV étant désactivé
- **THEN** seule l'action de l'autre application s'exécute : SygixOs n'ouvre pas Netflix et n'affiche aucun message

#### Scenario: touche réglée dans SygixOs
- **WHEN** l'autre application est active et qu'une touche réglée dans SygixOs, et là seulement, est pressée
- **THEN** l'action choisie dans SygixOs s'exécute une fois

#### Scenario: autre application arrêtée
- **WHEN** l'utilisateur désactive le service de l'autre application ou la désinstalle
- **THEN** le remappage par défaut reprend à l'appui suivant, sans ouvrir SygixOs ; il est suspendu de la même façon si le service est de nouveau activé

#### Scenario: service fourni avec la TV
- **WHEN** le seul autre service qui filtre les touches appartient au système, comme un lecteur d'écran préinstallé
- **THEN** le remappage par défaut continue

#### Scenario: ajout d'une touche
- **WHEN** l'utilisateur presse pendant l'ajout une touche que l'autre application traite aussi, et que celle-ci ouvre une application par-dessus SygixOs
- **THEN** la touche est reconnue ; au retour dans SygixOs, le choix de son action est ouvert

### Requirement: Choix de la source
SygixOs SHALL ouvrir le panneau de sources de la TV s'il existe, sinon le sien : « TV en direct » si la TV a une application de TV, puis les entrées HDMI dans l'ordre donné par la TV, puis les autres entrées physiques. Une entrée SHALL porter le nom donné par l'utilisateur dans la TV, sinon celui de l'appareil branché, sinon celui du port ; le port SHALL rester affiché à droite d'un autre nom.

#### Scenario: ouverture et choix
- **WHEN** le panneau de SygixOs s'ouvre par-dessus une application et que l'utilisateur presse OK sur une entrée
- **THEN** la TV affiche cette entrée et le panneau se ferme, sans passer par l'accueil

#### Scenario: navigation D-pad
- **WHEN** le panneau est ouvert
- **THEN** la première entrée a le focus ; haut et bas parcourent la liste sans boucler ; gauche et droite ne font rien ; Retour ferme le panneau et rend l'application précédente telle quelle

#### Scenario: chargement et panneau vide
- **WHEN** les entrées ne sont pas encore lues, puis que la TV n'en déclare aucune
- **THEN** le panneau affiche « Chargement… », puis « Aucune source trouvée » avec le bouton « Fermer » focalisé

#### Scenario: lecture en échec
- **WHEN** la lecture des entrées échoue ou dépasse 3 secondes
- **THEN** le panneau affiche « Les sources n'ont pas pu être lues » avec « Fermer » et « Réessayer », qui a le focus ; gauche et droite passent de l'un à l'autre sans boucler

#### Scenario: Home ou Source, panneau ouvert
- **WHEN** l'utilisateur presse Home, ou de nouveau la touche qui a ouvert le panneau
- **THEN** Home ferme le panneau et ouvre l'accueil de SygixOs ; la touche ferme le panneau et rend l'application précédente

#### Scenario: entrée masquée ou appareil branché
- **WHEN** l'utilisateur a masqué une entrée dans la TV, ou qu'un appareil s'annonce derrière un port HDMI
- **THEN** l'entrée masquée est absente, et le port n'a qu'une ligne, au nom de l'appareil, ou au nom du port si plusieurs appareils s'annoncent derrière lui

#### Scenario: ouverture refusée
- **WHEN** la TV refuse d'ouvrir l'entrée choisie
- **THEN** le panneau reste ouvert avec « Cette TV ne permet pas d'ouvrir cette source » et la ligne garde le focus

#### Scenario: source branchée ou débranchée
- **WHEN** la liste des entrées change pendant que le panneau est ouvert
- **THEN** elle se met à jour sans déplacer le focus ; si la ligne focalisée disparaît, la plus proche le prend

### Requirement: Action choisie appliquée partout
Une touche réglée SHALL exécuter l'action choisie et elle seule, que SygixOs ou une autre application soit au premier plan. L'action SHALL partir au relâchement non annulé, une fois par appui ; un appui long SHALL valoir un appui court. L'appui, ses répétitions et son relâchement SHALL être retirés au système et à l'application.

#### Scenario: bouton Netflix donné à une autre application
- **WHEN** le bouton Netflix est réglé sur une autre application et que l'utilisateur le presse pendant une vidéo dans une troisième
- **THEN** l'application choisie s'ouvre et Netflix ne s'ouvre à aucun moment

#### Scenario: appui maintenu
- **WHEN** l'utilisateur maintient une touche réglée puis la relâche
- **THEN** l'action s'exécute une seule fois, au relâchement

#### Scenario: relâchement annulé
- **WHEN** le système annule l'appui en cours
- **THEN** l'événement est retiré et aucune action ne s'exécute

#### Scenario: choix modifié pendant un appui
- **WHEN** le choix d'une touche change entre son appui et son relâchement
- **THEN** le relâchement suit la décision prise à l'appui : ni l'application ni le système ne reçoivent un relâchement sans appui

#### Scenario: relâchement jamais reçu
- **WHEN** le service s'arrête entre l'appui et le relâchement
- **THEN** l'action ne s'exécute pas et l'appui suivant de la même touche est traité normalement

#### Scenario: SygixOs trop occupé pour répondre
- **WHEN** l'appui arrive au service si tard qu'Android l'a déjà donné à la TV
- **THEN** la TV garde cet appui en entier et l'action choisie ne s'exécute pas : jamais deux actions pour un appui

### Requirement: Touches jamais retardées
Tant que le service filtre les touches, SygixOs SHALL répondre à Android pour chacune sans attendre son interface, une lecture, un réglage en cours d'enregistrement ni l'action choisie. Un appui court SHALL rester un seul appui pour l'application au premier plan, SygixOs compris. Les réponses SHALL suivre l'ordre des touches.

#### Scenario: interface occupée
- **WHEN** SygixOs est au premier plan, son interface figée plus longtemps que le délai de répétition d'Android, et l'utilisateur presse brièvement Bas, une touche réglée puis Home
- **THEN** Android reçoit chaque réponse pendant que l'interface est figée ; ensuite, le focus n'est descendu que d'une ligne, l'action de la touche réglée n'est partie qu'une fois et l'accueil de SygixOs s'affiche

#### Scenario: réglages modifiés pendant une rafale
- **WHEN** des appuis rapides se suivent pendant que des choix changent, qu'une manette se connecte ou que SygixOs change de plan
- **THEN** chaque relâchement a la même réponse que son appui, et chaque appui retiré au système lance une seule action

### Requirement: Volume maintenu et manettes préservés
Volume + et −, pressés ou maintenus, SHALL se comporter avec le remappage comme sans SygixOs, dans toutes les applications ; seule exception, les appuis très rapprochés. SygixOs SHALL ne filtrer les touches que si une touche est à traiter, que l'aide des touches (`tsuyu-access`) est connectée et qu'aucune manette ne l'est. Il ne SHALL jamais arrêter le filtrage si SygixOs n'est pas l'écran d'accueil effectif (« État de l'écran d'accueil » de `launcher-shell`), ni pendant l'ajout d'une touche.

#### Scenario: rien à traiter
- **WHEN** aucune touche n'est réglée, remappée par défaut ni « Sans effet », et que SygixOs est l'écran d'accueil effectif
- **THEN** le service ne filtre aucune touche et Volume maintenu défile comme sans SygixOs

#### Scenario: appuis très rapprochés
- **WHEN** le service filtre les touches et que des appuis courts sur Volume sont séparés de moins de 150 ms
- **THEN** Android retient ces appuis et le volume peut avancer par sauts ; il finit à la même valeur que sans SygixOs

#### Scenario: touches sans effet seulement
- **WHEN** les seules touches à signaler sont « Sans effet »
- **THEN** le service ne filtre que pendant que SygixOs est au premier plan

#### Scenario: volume maintenu
- **WHEN** des touches ont une action et que l'utilisateur presse puis maintient Volume + ou −, sur l'accueil ou pendant une vidéo
- **THEN** un appui avance d'un cran ; un maintien défile dès le premier appui, au même rythme que sans SygixOs, et s'arrête au relâchement

#### Scenario: aide des touches perdue
- **WHEN** l'aide des touches s'arrête, même pendant un maintien
- **THEN** le volume s'arrête de défiler, le filtrage est suspendu, chaque touche garde sa fonction d'origine et « Télécommande » montre l'état de Tsuyu ; tout reprend seul quand l'aide est de nouveau connectée

#### Scenario: appui en cours
- **WHEN** l'aide des touches s'arrête ou une manette se connecte pendant qu'une touche traitée est enfoncée
- **THEN** le filtrage n'est suspendu qu'après son relâchement : l'action s'exécute une fois et le système ne reçoit aucun relâchement seul

#### Scenario: manette connectée puis déconnectée
- **WHEN** une manette de jeu est connectée
- **THEN** aucun de ses boutons, Home exceptée, n'est traité comme une touche de télécommande ; le filtrage est suspendu, les jeux reçoivent ses boutons normalement, « Télécommande » indique que les touches sont en pause, et il reprend à la déconnexion

#### Scenario: télécommande qui s'annonce comme un joystick
- **WHEN** la télécommande déclare un joystick sans déclarer de boutons de manette
- **THEN** elle est traitée comme une télécommande et ses touches restent réglables

#### Scenario: Home dépend du service
- **WHEN** SygixOs n'est pas l'écran d'accueil effectif, ou que cet état n'est pas encore connu
- **THEN** le filtrage est permanent et Home ouvre toujours SygixOs, comme avant ce change ; sans l'aide des touches, seule Home est traitée

#### Scenario: écran d'accueil changé hors de SygixOs
- **WHEN** un autre écran d'accueil devient effectif pendant que le filtrage est arrêté
- **THEN** il reprend au plus tard au réveil de la TV, au changement d'état d'une application ou au retour dans SygixOs suivant

### Requirement: Actions proposées
SygixOs SHALL proposer pour chaque touche : la fonction d'origine, ouvrir une application installée, un écran de SygixOs, reprendre la lecture, une fonction de la TV ou ne rien faire. Une fonction que la TV n'accepte pas SHALL être absente de la liste, jamais affichée puis en échec.

#### Scenario: applications
- **WHEN** l'utilisateur choisit « Ouvrir une application »
- **THEN** toutes les applications de la grille sont proposées, y compris les applications cachées, dans l'ordre alphabétique de la langue affichée

#### Scenario: écran de SygixOs
- **WHEN** une touche réglée sur un écran de SygixOs est pressée, dans SygixOs ou dans une autre application
- **THEN** SygixOs passe au premier plan, ferme réglages et surcouches comme Home, puis « Accueil » suit « Touche Home avec SygixOs au premier plan » de `launcher-shell`, « À suivre » montre la rangée avec le focus sur son premier programme, « Applications » montre la grille avec le focus sur sa première application et « Réglages » s'ouvre sur sa première catégorie

#### Scenario: À suivre masquée ou vide
- **WHEN** la rangée À suivre est désactivée dans les réglages, vide ou en erreur
- **THEN** une touche réglée sur « À suivre » ouvre l'accueil ; désactivée dans les réglages, « À suivre » n'est plus proposé

#### Scenario: SygixOs pas encore lancé
- **WHEN** la touche est pressée alors que SygixOs n'est pas ouvert ou affiche son écran de démarrage
- **THEN** l'écran de démarrage se poursuit, puis la demande s'exécute une seule fois

#### Scenario: reprendre la lecture
- **WHEN** une touche est réglée sur « Reprendre la lecture » et pressée
- **THEN** le premier programme d'À suivre s'ouvre selon « Ouverture d'un item » de `up-next`, dans SygixOs comme dans une autre application ; si la rangée est désactivée, vide, en erreur ou pas chargée après 3 secondes, SygixOs s'ouvre sur l'accueil

#### Scenario: fonctions de la TV
- **WHEN** l'utilisateur choisit « Fonction de la TV »
- **THEN** la liste contient, parmi les réglages Android, « Choix de la source », chaque entrée HDMI sous le nom de « Choix de la source », la TV en direct, la veille, lecture/pause, muet et l'assistant, uniquement celles que la TV accepte

#### Scenario: ne rien faire
- **WHEN** une touche réglée sur « Ne rien faire » est pressée
- **THEN** rien ne se passe, dans SygixOs comme dans les autres applications

### Requirement: Action devenue impossible
Quand la cible d'une action choisie n'existe plus (application désinstallée ou désactivée, source disparue), la touche SHALL reprendre son action par défaut (fonction d'origine ou remappage par défaut) et les réglages SHALL signaler la cible absente. Le choix SHALL être conservé et s'appliquer de nouveau si la cible revient. Un échec d'ouverture d'une cible présente SHALL afficher un message, jamais un échec silencieux.

#### Scenario: application désinstallée
- **WHEN** l'application choisie pour une touche est désinstallée et que l'utilisateur presse la touche
- **THEN** la touche exécute son action par défaut, et sa ligne affiche « Application absente »

#### Scenario: application réinstallée
- **WHEN** cette application est de nouveau installée
- **THEN** la touche l'ouvre, sans nouveau réglage

#### Scenario: ouverture refusée
- **WHEN** la cible existe mais que le système refuse de l'ouvrir
- **THEN** le message d'échec d'ouverture d'une application de l'accueil s'affiche et l'application au premier plan reste en place

### Requirement: Touches non réglables signalées
La croix directionnelle, OK, Retour et Home ne SHALL jamais être réglables, pour que SygixOs reste utilisable. Une touche que la TV garde pour elle, comme Volume +, Volume −, Marche/arrêt, l'assistant ou d'autres selon la marque, ne SHALL pas être présentée comme réglable. Pressée pendant l'ajout d'une touche, une touche non réglable SHALL être signalée avec sa raison.

#### Scenario: touche de navigation
- **WHEN** l'utilisateur presse la croix ou OK pendant l'ajout d'une touche
- **THEN** l'écran indique que cette touche sert à naviguer et ne se règle pas, et l'attente reprend pour 10 secondes ; Retour annule l'ajout et Home ferme les réglages

#### Scenario: volume
- **WHEN** l'utilisateur presse Volume + ou − pendant l'ajout d'une touche
- **THEN** le volume change et l'écran indique que la TV garde les touches de volume, puis l'attente reprend pour 10 secondes

#### Scenario: touche traitée par la TV
- **WHEN** une touche pressée pendant l'ajout ouvre un écran de la TV ou met la TV en veille sans que SygixOs la reçoive
- **THEN** au retour dans SygixOs, l'écran indique que la TV garde cette touche pour elle et propose « Réessayer » et « Fermer »

#### Scenario: touche impossible à distinguer
- **WHEN** la touche pressée n'a aucun code distinctif
- **THEN** l'écran indique que la TV ne permet pas de la reconnaître, et l'attente reprend pour 10 secondes

#### Scenario: télécommande d'un autre appareil par HDMI
- **WHEN** une touche arrive par HDMI-CEC, depuis la télécommande d'un autre appareil
- **THEN** elle garde sa fonction et ne peut pas être ajoutée, parce qu'Android ne la montre à aucun service d'accessibilité

#### Scenario: aucune touche reçue
- **WHEN** 10 secondes passent sans qu'aucune touche n'arrive
- **THEN** l'écran explique que la TV garde certaines touches pour elle, selon la marque, et propose « Réessayer » et « Fermer »

#### Scenario: choix enregistré sur une touche non réglable
- **WHEN** un choix enregistré vise la croix, OK, Retour ou Home, quelle qu'en soit l'origine
- **THEN** il est ignoré et la touche garde son rôle

### Requirement: Ajout d'une touche par appui
SygixOs SHALL permettre de choisir une touche en la pressant. Pendant cette attente, SygixOs étant au premier plan, la touche pressée SHALL être retirée au système, même avec une manette connectée : sa fonction d'origine ne s'exécute pas. L'attente SHALL être bornée à 10 secondes et s'arrêter si SygixOs quitte le premier plan.

#### Scenario: touche reçue
- **WHEN** l'utilisateur presse une touche réglable pendant l'attente
- **THEN** le choix de l'action de cette touche s'ouvre, que la touche soit déjà dans la liste ou non, et elle reste dans la liste ensuite

#### Scenario: touche sans nom
- **WHEN** la touche pressée n'a pas de nom connu
- **THEN** elle est ajoutée sous « Touche <numéro> » et reste reconnue après un redémarrage de la TV

#### Scenario: SygixOs quitte le premier plan
- **WHEN** SygixOs passe en arrière-plan pendant l'attente
- **THEN** l'attente s'arrête aussitôt et les touches retrouvent leur comportement normal ; une touche déjà reconnue suit « Autre application de touches »

### Requirement: Choix conservés
Les choix et les touches ajoutées SHALL être conservés sur la TV après un redémarrage, une mise à jour ou l'arrêt de SygixOs, et s'appliquer dès que le service est connecté. Une modification SHALL s'appliquer à l'appui suivant. Un choix illisible SHALL être ignoré sans perdre les autres.

#### Scenario: redémarrage
- **WHEN** la TV redémarre et que le service se connecte, sans ouvrir SygixOs
- **THEN** les touches réglées exécutent leur action

#### Scenario: appui avant la lecture des choix
- **WHEN** une touche est pressée avant que les choix soient lus
- **THEN** elle garde sa fonction d'origine, sans attente

#### Scenario: tout rétablir
- **WHEN** l'utilisateur confirme « Rétablir toutes les touches »
- **THEN** tous les choix sont effacés, chaque touche retrouve son action par défaut, et les touches ajoutées restent dans la liste

#### Scenario: choix illisible
- **WHEN** un choix enregistré ne peut pas être interprété, par exemple après un retour à une version antérieure
- **THEN** cette touche retrouve son action par défaut et les autres choix restent actifs

#### Scenario: fichier des choix endommagé
- **WHEN** l'ensemble des choix enregistrés est illisible
- **THEN** toutes les touches retrouvent leur action par défaut, et de nouveaux choix peuvent être enregistrés aussitôt

### Requirement: Service nécessaire
Le remappage SHALL demander Tsuyu « Actif », pour garder le volume intact, et le service d'accessibilité de SygixOs, déjà utilisé pour Home. Tsuyu étant « Actif » et l'accueil d'origine désactivé, SygixOs SHALL activer ce service une fois. Sinon il SHALL expliquer son rôle et son effet sur Home avant l'activation demandée par l'utilisateur. Sans Tsuyu « Actif », chaque touche SHALL garder sa fonction d'origine et les choix SHALL être conservés.

#### Scenario: activation après la désactivation de l'accueil d'origine
- **WHEN** SygixOs vient de désactiver l'accueil d'origine
- **THEN** « service des touches après la désactivation » de « Désactivation de l'accueil d'origine » (`launcher-shell`) s'applique

#### Scenario: accueil déjà désactivé avant la mise à jour
- **WHEN** SygixOs s'ouvre pour la première fois après la mise à jour, SygixOs étant l'écran d'accueil effectif, l'accueil d'origine désactivé et le service absent, sans que SygixOs l'ait déjà activé auparavant
- **THEN** avec Tsuyu « Actif », le service est activé sans rien afficher ; sinon rien n'est activé et « Télécommande » propose Tsuyu

#### Scenario: activation avec Tsuyu
- **WHEN** Tsuyu est « Actif » et que l'utilisateur presse OK sur l'activation
- **THEN** le service est ajouté sans retirer les autres, son état est relu et la liste des touches s'affiche quand il est connecté, sans écran système

#### Scenario: sans Tsuyu
- **WHEN** Tsuyu n'est pas « Actif »
- **THEN** aucune touche n'est remappée ni signalée « Sans effet », le volume et Home restent comme sans ce change, et « Télécommande » suit « Tsuyu nécessaire » de `settings`

#### Scenario: activation par Tsuyu en échec
- **WHEN** l'activation par Tsuyu échoue, dépasse son délai, ou que le service activé ne se connecte pas dans un délai borné
- **THEN** l'échec est affiché et OK réessaie par Tsuyu, sans ouvrir les réglages d'Android ; si le service se connecte ensuite, la liste des touches s'affiche

#### Scenario: activation enregistrée
- **WHEN** SygixOs a activé son service lui-même
- **THEN** « Détails des modifications » (`launcher-shell`) le liste, et la réparation automatique de `tsuyu-access` le couvre s'il a été activé par Tsuyu

#### Scenario: service désactivé plus tard
- **WHEN** l'utilisateur désactive le service dans Android
- **THEN** SygixOs ne le réactive jamais de lui-même, même après une mise à jour, conserve les choix et propose de nouveau l'activation dans « Télécommande »

#### Scenario: service retiré par Android
- **WHEN** Android retire le service pendant une mise à jour de SygixOs
- **THEN** « Réparation automatique » de `tsuyu-access` le remet et les choix sont conservés ; sans Tsuyu, « Télécommande » propose de nouveau l'activation

#### Scenario: texte du service dans Android
- **WHEN** l'utilisateur ouvre le service dans les réglages d'accessibilité
- **THEN** il s'appelle « SygixOs : touches de la télécommande » et sa description dit « Ouvre SygixOs avec la touche Home et applique les actions de Réglages › Télécommande. Ne lit jamais l'écran et n'enregistre aucun appui. Facultatif : une fois désactivé, chaque touche retrouve son comportement habituel. »

### Requirement: Confidentialité des touches
SygixOs ne SHALL ni enregistrer, ni journaliser, ni transmettre les appuis. Il SHALL seulement comparer chaque touche aux touches qui ont une action, et ne garder que la touche ajoutée volontairement. Il ne SHALL lire le contenu d'aucun écran.

#### Scenario: saisie dans une autre application
- **WHEN** l'utilisateur saisit un code ou un mot de passe avec la télécommande dans une autre application
- **THEN** l'application le reçoit et SygixOs n'en garde aucune trace, ni en mémoire après l'événement, ni sur la TV, ni dans les journaux

# Spec Delta

## MODIFIED Requirements

### Requirement: Retour Home par le service d'accessibilité
Le service SHALL ramener l'accueil sur Home après activation par l'utilisateur, par la configuration automatique de secours ou, une fois, l'accueil d'origine étant désactivé (« Service nécessaire » de `remote-buttons`), autres services conservés. Hors ces cas SygixOs ne SHALL pas l'activer ; après refus, reproposition seulement dans Réglages. Filtrant les touches, il SHALL consommer tous les événements Home et ouvrir au relâchement non annulé ; sinon rien n'est consommé.

#### Scenario: activation par l'utilisateur
- **WHEN** l'utilisateur valide « Ouvrir SygixOs avec la touche Home »
- **THEN** les réglages d'accessibilité du système s'ouvrent, selon « activation à la main et paramètres restreints » de « Opérations privilégiées limitées » ; au retour au premier plan, la ligne affiche « Fait » seulement si le système déclare le service activé et qu'il est connecté

#### Scenario: activation par la configuration automatique
- **WHEN** la configuration automatique active le service comme réglage de secours
- **THEN** le service est ajouté à la liste des services activés sans retirer les autres, l'état est relu, et la ligne « Touche Home » de « SygixOs garde la main » (9.12) n'est « Fait » que si le service est connecté

#### Scenario: service refusé
- **WHEN** l'utilisateur revient des réglages d'accessibilité sans avoir activé le service, ou ferme le parcours sans l'ouvrir
- **THEN** la ligne affiche « À faire », SygixOs reste utilisable et aucune nouvelle proposition ne s'affiche automatiquement, à ce lancement comme aux suivants

#### Scenario: touche Home, SygixOs en arrière-plan
- **WHEN** le service est connecté, que SygixOs est en arrière-plan et que l'utilisateur presse Home
- **THEN** le service consomme l'appui et le relâchement, l'accueil du constructeur ne s'affiche à aucun moment, et SygixOs revient au premier plan sur son accueil dès le relâchement, selon les règles de retour existantes (« Écran de démarrage », scénario « retour sur le launcher »)

#### Scenario: touche Home, SygixOs au premier plan
- **WHEN** le service est connecté, que SygixOs est au premier plan et que l'utilisateur presse Home
- **THEN** la touche est consommée et SygixOs applique « Touche Home avec SygixOs au premier plan »

#### Scenario: appui long sur Home
- **WHEN** le service est connecté et que l'utilisateur maintient la touche Home (répétitions ou maintien au-delà du délai d'appui long)
- **THEN** tous les événements sont consommés, aucun comportement système d'appui long ne s'applique, et SygixOs s'ouvre au relâchement comme pour un appui court

#### Scenario: relâchement annulé
- **WHEN** le système annule l'appui sur Home en cours (relâchement marqué annulé)
- **THEN** l'événement est consommé et SygixOs n'est pas ouvert

#### Scenario: filtrage arrêté ou suspendu
- **WHEN** SygixOs est l'écran d'accueil effectif et que le filtrage est arrêté ou suspendu selon « Volume maintenu et manettes préservés » de `remote-buttons`
- **THEN** le service laisse Home au système, qui ouvre SygixOs avec les mêmes règles

#### Scenario: signal Home absent
- **WHEN** l'appareil ne transmet aucune touche Home au service, même connecté
- **THEN** le service reste livré, ne lit aucun contenu de fenêtre, ne demande aucune ouverture et laisse le comportement système inchangé

#### Scenario: service désactivé ou arrêté
- **WHEN** l'utilisateur désactive le service dans les réglages système, ou que le système l'arrête
- **THEN** aucune touche n'est consommée, l'appui sur Home suit le comportement du système, aucune erreur n'est affichée, et au retour au premier plan la ligne affiche « À faire » (désactivé) ou suit le scénario « service bloqué » (activé mais arrêté)

#### Scenario: service non lié au lancement
- **WHEN** après un redémarrage complet, le gestionnaire d'auto-démarrage du constructeur a empêché la liaison du service activé, et que l'utilisateur lance SygixOs
- **THEN** la ligne affiche « En attente… » pendant l'attente bornée, puis « Bloqué » si le service ne s'est pas connecté ; SygixOs ne demande aucune nouvelle liaison et ne modifie ni ses composants, ni le service, ni les réglages du système

#### Scenario: service bloqué
- **WHEN** le service est activé dans les réglages du système mais n'est toujours pas connecté au terme de l'attente bornée
- **THEN** la ligne affiche « Bloqué » avec son explication, reste focalisable, et OK ouvre les réglages d'accessibilité du système ; la voie par autorisations est « Bloquée » ; quand le système relie de nouveau le service, la ligne affiche « Fait » au retour au premier plan

**Détails.** — Filtrage de Home : Le service SHALL traiter Home, et les touches réglées ou remappées selon `remote-buttons`, par `AccessibilityService.onKeyEvent`, sans lire les fenêtres ni conserver aucun appui. Connecté et filtrant, il SHALL consommer appui, répétitions et relâchement pour les soustraire au système/launcher constructeur, et ouvrir aussitôt au relâchement non annulé, appui long comme court. Inactif/arrêté, il ne consomme rien. Il SHALL être livré même sans signal Home sur l'appareil, sans action alors. Cas « événements de touche » : quand Home est reçu ou absent, les scénarios de touches et de signal absent de « Retour Home par le service d'accessibilité » s'appliquent ; SygixOs reste utilisable sans le service. — État du service Home : Activé mais non connecté au lancement ou au retour au premier plan, le service SHALL être attendu pendant un délai borné sans tentative de liaison par SygixOs. La ligne SHALL refléter activation, connexion, attente et disponibilité des réglages, avec les libellés ci-dessous ; « Bloqué » dure jusqu'à connexion ou désactivation. Cas « présentation de la ligne du service » : quand l'état est relu, activé/connecté affiche « Fait », non activé « À faire », détail « OK : ouvre le réglage Android correspondant » ; réglages ouverts ou attente non conclue affiche « En attente… » ; délai écoulé activé/non connecté affiche « Bloqué », détail « Cette TV bloque ce réglage. Utilisez la configuration automatique. » ; réglages impossibles à ouvrir affiche « Indisponible », raison « Les réglages d'accessibilité ne peuvent pas s'ouvrir sur cette TV ».

### Requirement: Désactivation de l'accueil d'origine
La désactivation SHALL venir seulement de 9.11 ou du panneau Launcher, après confirmation et garde-fous relus (accès prêt, configuration terminée, activité HOME activée, un composant actif et modifiable). Elle SHALL désactiver les composants un par un puis vérifier l'écran d'accueil effectif ; un échec ou une vérification négative SHALL les remettre à leur état par défaut dans l'ordre inverse, sans laisser la TV sans accueil actif.

#### Scenario: confirmation
- **WHEN** l'utilisateur presse OK sur « Désactiver l'accueil Google TV » en 9.11
- **THEN** le dialogue 8.8 s'affiche, sans mascotte, avec « Annuler » focalisé ; aucun composant n'est modifié avant OK sur « Désactiver »

#### Scenario: annulation
- **WHEN** l'utilisateur presse « Annuler » ou Retour dans 8.8 ouvert depuis 9.11
- **THEN** le dialogue se ferme, rien n'est modifié et 9.11 a le focus sur « Désactiver l'accueil Google TV »

#### Scenario: désactivation réussie
- **WHEN** l'utilisateur presse « Désactiver », que chaque composant actif est désactivé et que SygixOs est ensuite l'écran d'accueil effectif
- **THEN** l'écran « SygixOs est votre écran d'accueil » s'affiche et l'état relu de chaque composant est « désactivé par l'utilisateur »

#### Scenario: service des touches après la désactivation
- **WHEN** la désactivation réussit, que Tsuyu est « Actif » et que le service d'accessibilité de SygixOs n'est pas activé
- **THEN** SygixOs l'active par le même accès, sans retirer les autres services, et l'enregistre dans « Détails des modifications » ; une activation en échec ne remet pas en cause la désactivation : le succès s'affiche et « Télécommande » propose l'activation

#### Scenario: remplacement depuis le panneau
- **WHEN** Tsuyu est « Actif », que l'utilisateur presse « Remplacer complètement l'accueil Google TV » puis « Désactiver » et que la désactivation réussit
- **THEN** aucun écran du débogage n'est affiché, le panneau revient avec « Configuration automatique » « Active », « Rétablir l'accueil Google TV » affiché et focalisé, et sans « Remplacer complètement l'accueil Google TV »

#### Scenario: désactivation partielle annulée
- **WHEN** la désactivation d'un composant échoue ou dépasse son délai, ou que SygixOs n'est pas l'écran d'accueil effectif après la désactivation
- **THEN** les composants désactivés par cette opération sont remis à leur état par défaut dans l'ordre inverse, l'état est relu, aucun succès n'est affiché, et les réglages de secours sont posés depuis 9.11, ou l'encadré « L'accueil Google TV n'a pas pu être désactivé » s'affiche depuis le panneau

#### Scenario: appareil pas encore configuré
- **WHEN** la configuration initiale de l'appareil n'est pas terminée
- **THEN** 9.11 n'est pas affiché, « Remplacer complètement l'accueil Google TV » n'est pas proposé et aucune désactivation n'est exécutée

**Détails.** — Confirmation de désactivation : Seules la ligne « Désactiver l'accueil Google TV » en 9.11 et l'action « Remplacer complètement l'accueil Google TV » SHALL ouvrir 8.8. « Annuler » SHALL être focusé, puis « Désactiver », aide « Retour : annuler » ; gauche/droite sans boucle, haut/bas sans effet. Retour/Annuler SHALL rendre l'écran et le focus ouvrants sans modification. Cas « avertissement explicite » : quand « Désactiver l'accueil Google TV ? » s'affiche, le texte est « SygixOs deviendra l'écran d'accueil. Selon la TV, des fonctions de l'accueil Google TV peuvent disparaître : réglages rapides, appui long sur Home, choix du profil. Avec Tsuyu, il active aussi son service d'accessibilité pour gérer les touches de la télécommande. Rétablissez-le dans Réglages › Écran d'accueil, et avant de désinstaller SygixOs. ». — Garde-fous de désactivation : Juste avant l'opération, SygixOs SHALL relire : accès prêt, configuration initiale de la TV terminée, activité HOME SygixOs déclarée et activée, au moins un composant d'origine actif/modifiable. Toute condition non tenue SHALL empêcher toute désactivation. Cas « appareil pas encore prêt » : quand une condition manque, « appareil pas encore configuré » de « Désactivation de l'accueil d'origine » et les garde-fous de p7-default-launcher D6 empêchent l'opération. — Séquence de désactivation : Selon p7-default-launcher D6, les composants actifs SHALL être désactivés un par un dans l'ordre de l'ensemble, chacun relu, puis HOME effectif vérifié. La progression SHALL être « Configuration en cours » avec ligne « Accueil Google TV ». Succès depuis 9.11 : résultat effectif ; depuis panneau : états recalculés, focus « Rétablir l'accueil Google TV ». Cas « opération réussie » : quand tous les composants et l'accueil effectif sont confirmés, « désactivation réussie » et « remplacement depuis le panneau » de « Désactivation de l'accueil d'origine » s'appliquent. — Annulation d'une désactivation échouée : Échec, délai ou HOME non confirmé SHALL remettre par défaut les composants touchés par cette opération, dans l'ordre inverse, puis relire. Depuis 9.11, les secours SHALL suivre ; depuis panneau, 8.12 SHALL afficher l'échec, sans laisser la TV sans accueil activé. Cas « retour arrière de l'opération » : quand la désactivation échoue depuis le panneau, l'encadré dit « L'accueil Google TV n'a pas pu être désactivé », détail « Il est resté actif et rien d'autre n'a changé. Vérifiez l'accès, puis réessayez. » ; le scénario « désactivation partielle annulée » de « Désactivation de l'accueil d'origine » reste applicable.

### Requirement: Détails des modifications
« Détails » des écrans de succès/secours SHALL ouvrir « Ce que SygixOs a modifié » (8.14/9.16), sans mascotte. Le panneau SHALL suivre les scénarios ci-dessous : lignes non focusables des réglages réellement modifiés avec états relus, accueil Google TV toujours, Tsuyu et réparations selon les cas, aide « Retour : fermer » et bouton « Fermer » focalisé rendant le focus à « Détails ».

#### Scenario: détails après les réglages de secours
- **WHEN** l'utilisateur presse OK sur « Détails » sur « SygixOs garde la main » sans Tsuyu
- **THEN** 8.14 liste « Démarrage automatique », « Écran d'accueil », « Superposer aux autres applications » et « Touche Home » à l'état « Fait », et « Accueil Google TV » à l'état « Inchangé » ; « Fermer » a le focus et rend le focus à « Détails »

#### Scenario: détails avec Tsuyu
- **WHEN** l'utilisateur presse OK sur « Détails » après une configuration par Tsuyu installé par SygixOs, une réparation ayant eu lieu
- **THEN** 9.16 liste aussi « Tsuyu » « Fait » et « Réparations automatiques » « Active » avec la date et le réglage de la dernière réparation

#### Scenario: détails après désactivation
- **WHEN** l'utilisateur presse OK sur « Détails » sur « SygixOs est votre écran d'accueil » après une désactivation sans Tsuyu
- **THEN** 8.14 liste « Démarrage automatique », « Écran d'accueil » et « Accueil Google TV » « Désactivé à votre demande », sans les réglages de secours, avec en plus « Touche Home » « Fait » si SygixOs a activé son service après la désactivation

**Détails.** — Lignes des modifications : Le panneau SHALL montrer les réglages réellement modifiés, l'accueil Google TV toujours, Tsuyu seulement installé par SygixOs et les réparations si configuration via Tsuyu. Les lignes SHALL être non focusables avec états relus, selon les détails ci-dessous, sans prétendre que d'autres réglages ont changé. Cas « contenu du panneau de détails » : quand « Ce que SygixOs a modifié » est affiché, la description est « Rien d'autre n'a été touché. « Rétablir l'accueil Google TV » ne concerne que l'accueil ; les autorisations se retirent dans les paramètres Android. » ; les lignes sont « Démarrage automatique » / « La TV laisse SygixOs démarrer avec elle », « Écran d'accueil » / « SygixOs défini comme écran d'accueil d'Android », « Superposer aux autres applications » / « Permet à SygixOs de s'ouvrir au démarrage de la TV », « Touche Home » / « Le service de SygixOs reconnaît les touches de la télécommande, jamais l'écran ». Cas « accueil et réparations dans les détails » : quand les lignes d'accueil ou Tsuyu sont présentes, « Accueil Google TV » dit « Toujours actif : désactivé seulement si vous le choisissez » avec « Inchangé », sinon « Désactivé à votre demande » avec « Fait » ; « Tsuyu » dit « Installé par SygixOs : il garde l'accès au débogage » avec « Fait » ; « Réparations automatiques » dit « Dernière : <date> · <réglage> » ou « Aucune pour l'instant », « Active » si Tsuyu « Actif », sinon « Arrêtée ».

### Requirement: Page Par autorisations
La page 8.13 SHALL afficher les lignes dans l'ordre suivant : touche Home, démarrage à l'allumage, superposition si requise, démarrage automatique si le constructeur en déclare un, puis « Bon à savoir ». OK SHALL ouvrir le réglage Android correspondant sans activation implicite ; au retour, états relus et focus sur la ligne ouvrante. Chaque ligne SHALL montrer à droite son état réel, jamais une réussite supposée. Navigation et bouton « Terminé » SHALL suivre les scénarios ci-dessous.

#### Scenario: ouverture de la page
- **WHEN** l'utilisateur presse OK sur « Par autorisations (sans débogage) » sur une TV sans gestionnaire d'auto-démarrage du constructeur, rien n'étant fait
- **THEN** la page 8.13 s'affiche avec « Ouvrir SygixOs avec la touche Home » et « Ouvrir SygixOs à l'allumage » à « À faire », sans « Autoriser le démarrage automatique », puis « Bon à savoir » et « Terminé » ; la première ligne a le focus

#### Scenario: retour d'un réglage Android
- **WHEN** l'utilisateur a ouvert un réglage Android depuis une ligne puis revient dans SygixOs
- **THEN** le panneau 8.13 est toujours affiché, l'état de la ligne est relu (plus jamais « En attente… » d'un écran fermé) et la ligne a le focus

#### Scenario: service toujours désactivé au retour
- **WHEN** l'utilisateur revient du réglage Android ouvert par « Ouvrir SygixOs avec la touche Home » et que le service est toujours désactivé
- **THEN** la ligne reste « À faire » et son détail devient « Si SygixOs se décoche tout seul, utilisez la configuration automatique. » ; le détail habituel revient quand le service est activé ou que la page est fermée

#### Scenario: écran du constructeur
- **WHEN** l'appareil a un gestionnaire d'auto-démarrage du constructeur et déclare un écran retenu
- **THEN** « Autoriser le démarrage automatique » est affichée après « Ouvrir SygixOs à l'allumage » et OK ouvre cet écran

#### Scenario: réglage du constructeur indisponible
- **WHEN** l'appareil a un gestionnaire d'auto-démarrage du constructeur sans écran retenu, comme la TV de référence
- **THEN** « Autoriser le démarrage automatique » est affichée « Indisponible » avec la raison « Pas de réglage sur cette TV : seule la configuration automatique peut l'autoriser », reste focalisable, et OK n'ouvre rien

#### Scenario: service activé par SygixOs
- **WHEN** l'accueil d'origine est désactivé, que SygixOs a activé son service pour les touches et que l'utilisateur n'a rien autorisé lui-même
- **THEN** « Par autorisations » reste « Non utilisée » dans le panneau et la ligne des réglages, même si la TV bloque ensuite le service ; « Télécommande » montre alors « À faire »

**Détails.** — Lignes de la page Par autorisations : 8.13 SHALL afficher Home, allumage, permission de démarrage conditionnelle puis autorisation constructeur si détectée (D8). Sans action, la page ne SHALL rien activer. Après les lignes, « Bon à savoir » non focusable, aide « Retour : fermer » et « Terminé » SHALL être présents. Cas « texte de la page » : quand « Par autorisations » s'affiche, sa description est « Pour chaque ligne, OK ouvre le réglage Android à changer. Activez SygixOs, puis revenez ici : l'état se met à jour tout seul. » ; les lignes sont « Ouvrir SygixOs avec la touche Home », « Ouvrir SygixOs à l'allumage », « Autoriser l'ouverture au démarrage » si option activée et superposition manquante, et « Autoriser le démarrage automatique » si gestionnaire détecté ; « Bon à savoir » dit « Sur certaines TV, après un redémarrage complet, l'accueil Google TV peut reprendre la main ; SygixOs vous le signale. ». Cas « ligne du constructeur » : quand le gestionnaire de démarrage constructeur est détecté, avec écran retenu, le détail est « OK : ouvre l'écran de démarrage automatique de la TV », « À faire » jusqu'à une ouverture observée après sa consultation puis « Fait » ; sans écran, « Indisponible » explique « Pas de réglage sur cette TV : seule la configuration automatique peut l'autoriser ». — Navigation des autorisations : Focus initial SHALL être première ligne non « Fait », sinon « Terminé ». Haut/bas SHALL parcourir les lignes focusables puis Terminé sans boucle ; gauche/droite sans effet. États à droite : « À faire », « En attente… » dans Android/vérification, « Fait », « Bloqué » pour Home seulement, « Indisponible » avec raison à la place du détail, focusable et OK sans effet. Cas « déplacement et retour système » : quand la page est parcourue ou Android est fermé, « ouverture de la page » et « retour d'un réglage Android » de « Page Par autorisations » gardent le panneau et restaurent la ligne ouvrante. — État de la voie par autorisations : Sur la première page et le panneau Launcher, la voie SHALL être « Active » si toutes les lignes affichées/disponibles sont « Fait », « Bloquée » si Home est « Bloqué », « En partie » si au moins une est faite, « Non utilisée » si aucune faite et voie automatique active, sinon « À faire ». Quand la voie automatique est « Active », une ligne posée par SygixOs lui-même (« Détails des modifications ») SHALL ne compter dans aucun de ces états : la synthèse décrit ce que l'utilisateur a autorisé. Cas « synthèse de la voie » : quand les états des autorisations sont relus, la première page et le panneau affichent cette synthèse sans modifier les réglages ni contourner un refus.

### Requirement: Rétablissement de l'accueil d'origine
OK sur « Rétablir l'accueil Google TV », accès prêt, SHALL ouvrir le dialogue de confirmation ; confirmé, il SHALL remettre les composants désactivés à leur état par défaut dans l'ordre inverse, puis redéfinir l'écran d'accueil précédent s'il est encore actif, sinon celui de Google TV, le tout relu. Autorisations et Tsuyu SHALL rester inchangés, le service d'accessibilité aussi sauf « service activé pour les touches ». Succès et échec SHALL suivre les scénarios ci-dessous.

#### Scenario: rétablissement réussi
- **WHEN** l'utilisateur presse « Rétablir » et que les composants sont remis à leur état par défaut et l'écran d'accueil précédent redéfini
- **THEN** le panneau revient sans « Rétablir l'accueil Google TV », « Relancer la configuration » a le focus et la voie automatique n'est plus « Active » si aucun réglage de secours n'est en place

#### Scenario: service activé pour les touches
- **WHEN** le rétablissement réussit et que SygixOs avait activé son service seulement parce que l'accueil d'origine était désactivé
- **THEN** si l'utilisateur n'a réglé aucune touche, SygixOs retire son service, garde les autres, et Home ouvre de nouveau l'accueil Google TV ; sinon le service reste et Home ouvre encore SygixOs ; un retrait en échec ne remet pas en cause le rétablissement

#### Scenario: rétablissement par Tsuyu
- **WHEN** Tsuyu est « Actif », le débogage n'ayant pas été réactivé par l'utilisateur depuis la configuration
- **THEN** OK sur « Rétablir l'accueil Google TV » affiche directement 8.17, sans écran du débogage ni fenêtre système

#### Scenario: rétablissement annulé
- **WHEN** l'utilisateur presse « Annuler » ou Retour dans 8.17
- **THEN** rien n'est modifié et « Rétablir l'accueil Google TV » a le focus

#### Scenario: sans écran d'accueil précédent relevé
- **WHEN** l'accueil d'origine a été désactivé par la procédure ADB du README et qu'aucun écran d'accueil précédent n'a été relevé
- **THEN** les composants sont remis à leur état par défaut ; si le système n'a pas réattribué l'écran d'accueil et que SygixOs l'est encore, l'accueil Google TV le redevient

#### Scenario: écran d'accueil précédent plus actif
- **WHEN** l'écran d'accueil précédent relevé a été désinstallé ou désactivé avant le rétablissement
- **THEN** l'accueil Google TV redevient l'écran d'accueil si SygixOs l'est encore ; un autre écran d'accueil choisi entre-temps par l'utilisateur est gardé

#### Scenario: échec du rétablissement
- **WHEN** la remise à l'état par défaut d'un composant échoue ou dépasse son délai
- **THEN** l'encadré « L'accueil Google TV n'a pas pu être rétabli » s'affiche avec « Réessayer » focalisé et l'état relu, sans succès supposé

**Détails.** — Confirmation du rétablissement : Le dialogue 8.17 SHALL demander « Rétablir l'accueil Google TV ? », proposer « Annuler » et « Rétablir » focalisé, aide « Retour : annuler », avec navigation de 8.8. Son texte SHALL expliquer la portée exacte du rétablissement. Cas « texte du dialogue » : quand le dialogue de rétablissement est affiché, il dit « L'accueil Google TV sera réactivé et redeviendra l'écran d'accueil. Les autres réglages faits par SygixOs restent en place : si son service reste activé, la touche Home ouvrira encore SygixOs. » ; « rétablissement annulé » de « Rétablissement de l'accueil d'origine » préserve la TV. — Opération de rétablissement : Confirmé, le rétablissement SHALL remettre par défaut les composants désactivés par l'utilisateur dans l'ordre inverse de l'ensemble ; si l'accueil précédent relevé est encore actif, le redéfinir ; sinon, si SygixOs est encore l'écran d'accueil, choisir l'accueil Google TV. Tout SHALL être relu avant le résultat, sans toucher les autres réglages, hors « service activé pour les touches ». Cas « avec ou sans accueil précédent » : quand l'utilisateur confirme le rétablissement, « rétablissement réussi », « rétablissement par Tsuyu », « sans écran d'accueil précédent relevé », « écran d'accueil précédent plus actif » et « échec du rétablissement » de « Rétablissement de l'accueil d'origine » s'appliquent.

### Requirement: Opérations privilégiées limitées
ADB intégré et Tsuyu SHALL n'exécuter que les opérations/arguments fixes de p7-default-launcher D2 et la levée des paramètres restreints vers SygixOs, son service ou l'ensemble fermé de l'accueil d'origine ; toute autre cible est refusée. Aucune commande externe ni révocation d'autorisation ne SHALL être exécutée. Les autres services SHALL être conservés ; celui de SygixOs n'est retiré que selon les scénarios. Hors séquence, seule l'aide des touches (`tsuyu-access`) SHALL rester ouverte.

#### Scenario: cible refusée
- **WHEN** une opération est demandée avec un paquet ou un composant hors du paquet SygixOs et de l'ensemble fermé
- **THEN** elle est refusée sans être envoyée, par l'ADB intégré comme par Tsuyu, et l'échec est rapporté

#### Scenario: service d'accessibilité ajouté
- **WHEN** la configuration active le service d'accessibilité de SygixOs alors que d'autres services sont activés
- **THEN** la liste relue contient les autres services inchangés et celui de SygixOs

#### Scenario: service refusé par les paramètres restreints
- **WHEN** Android bloque les paramètres restreints pour SygixOs, installé hors du Play Store, et retire donc son service dès qu'il est activé
- **THEN** l'activation et la réparation lèvent d'abord ce blocage pour SygixOs seul, puis activent le service ; elles ne réussissent que si le service est encore dans la liste une seconde après ; sans blocage lu, rien n'est modifié

#### Scenario: activation à la main et paramètres restreints
- **WHEN** l'utilisateur presse OK sur « Ouvrir SygixOs avec la touche Home » alors que le service n'est pas activé
- **THEN** avec Tsuyu « Actif », SygixOs lève d'abord ce blocage pour lui seul, sans activer le service, puis ouvre les réglages d'accessibilité ; si Tsuyu tarde ou échoue, ils s'ouvrent quand même après une courte attente ; sans Tsuyu « Actif », ils s'ouvrent aussitôt

#### Scenario: service relié par la réparation
- **WHEN** la réparation automatique retire puis remet le service de SygixOs
- **THEN** la liste relue après l'opération contient les autres services inchangés et celui de SygixOs

#### Scenario: service retiré au rétablissement
- **WHEN** le rétablissement de l'accueil d'origine retire le service de SygixOs
- **THEN** la liste relue contient les autres services inchangés, sans celui de SygixOs

#### Scenario: fin de séquence
- **WHEN** une séquence ou une réparation se termine, réussie, en échec ou par délai
- **THEN** la connexion au débogage est fermée, ou le service des opérations lancé par Tsuyu est arrêté ; l'aide des touches, distincte, continue

**Détails.** — Clé et connexion ADB locale : L'ADB SHALL se connecter au bouclage sur le port réseau de l'appareil seulement, après action explicite dans le parcours, puis fermer à la fin de la séquence. La paire de clés propre à SygixOs SHALL être générée à la première connexion, conservée en stockage privé, autorisée dans « Autoriser le débogage USB ? » et ne jamais sortir de l'appareil. Cas « autorisation et fermeture » : quand le parcours utilise l'ADB intégré, « clé déjà autorisée » de « Accès par le débogage » et « fin de séquence » de « Opérations privilégiées limitées » s'appliquent sans connexion à un autre appareil. — Conservation des services et accès privilégiés : Les autres services d'accessibilité activés SHALL être conservés. Retirer puis remettre celui de SygixOs ne SHALL être permis que pour la réparation automatique de tsuyu-access, et le retirer que pour « service retiré au rétablissement ». Aucune connexion privilégiée ni service SygixOs lancé par Tsuyu, sauf l'aide des touches, ne SHALL rester ouvert hors séquence utilisateur ou réparation automatique. Cas « service et fin de séquence » : quand une opération privilégiée touche le service ou se termine, « service d'accessibilité ajouté », « service relié par la réparation » et « fin de séquence » de « Opérations privilégiées limitées » s'appliquent.

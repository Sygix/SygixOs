# Design

## Context

Voir `proposal.md` pour la motivation. Points de départ dans le code (v0.6.1) :

- `HomeAccessibilityService` demande déjà le filtrage des touches et ne laisse passer que Home dans `HomeKeyFilter`, une classe pure avec un seul appui en cours.
- `AccessibilityConnection` publie la connexion du service ; `AccessibilityCheck` gère l'attente et l'état « Bloqué ».
- `HomeOperations.enableAccessibility()` ajoute le service par Tsuyu ou l'ADB local, sans retirer les autres.
- `enabled_accessibility_services` contient le nom exact du composant : le renommer ou le déplacer désactiverait le service chez les utilisateurs à jour.

La TV de référence et sa télécommande ne sont pas disponibles pendant le développement. Le comportement d'Android 14 décrit ici a été vérifié ou mesuré sur l'émulateur Android TV 14 quand il s'y prête ; ce qui dépend d'une marque se confirme avec la version candidate.

### Chemin d'une touche

| Fait | Conséquence |
|---|---|
| Ordre : premier tri du système, service d'accessibilité, touches globales et raccourcis, application | Consommer une touche globale dans le service empêche sa fonction d'origine |
| Marche/arrêt, veille, assistant et assistant vocal sont retirés par le premier tri | Ils n'atteignent jamais le service |
| Volume + et − sont traités par le système avant le service ; Muet lui arrive | Volume non réglable, Muet réglable |
| Une touche globale part vers le composant de la table `global_keys`, jamais vers l'application au premier plan | Composant désactivé : la touche ne fait plus rien |
| Une app ordinaire lit cette table dans les ressources du framework ; elle ne voit l'état d'une application que si celle-ci est du système, a une tuile ou est déclarée par son nom | L'essentiel du remappage est faisable sans accès privilégié ; « introuvable » ne veut pas dire « absente » |
| Une touche de la table et le code 83 n'arrivent jamais à l'application au premier plan, même sans traitement possible | Réglages, Source et les boutons d'applications ne se remappent que par le service, dans SygixOs aussi |
| Le système agit sur un relâchement reçu seul (Home s'ouvre, une touche globale est diffusée) | Le filtrage ne s'arrête jamais pendant un appui |
| Passé 500 ms sans réponse, l'événement part à la TV, et la réponse tardive est ignorée | Aucune lecture disque ni appel lent dans `onKeyEvent` ; une réponse trop tardive ne lance aucune action |
| L'application au premier plan ne reçoit le relâchement qu'après la réponse du service ; 400 ms après l'appui, Android fabrique des répétitions | Une réponse retardée transforme un appui court en plusieurs : elle ne dépend jamais du thread de l'interface |
| `AccessibilityService.onBind`, non modifiable, livre tous les rappels du service sur l'exécuteur rendu par `getMainExecutor()` ; code identique d'Android 14 à 16 | Le service choisit le thread de ses rappels en redéfinissant cette méthode publique |
| `InputDevice.hasKeys` répond oui à presque tout pour les claviers virtuels de la TV | Inutilisable pour savoir quels boutons existent |
| `input keyevent` contourne le filtre des services | Les essais sur émulateur passent par `uinput`, jamais par `input keyevent` |

### Touches qui meurent quand l'accueil d'origine est désactivé

| Touche | Code Android | Marques |
|---|---|---|
| Réglages | 83 (`NOTIFICATION`) | TCL, Thomson, Hisense, Haier, Sharp et six autres |
| Réglages | 176 (`SETTINGS`), 4077 (TCL) | Google TV, TCL |
| Source | 178 (`TV_INPUT`), 170 (`TV`) | TCL, Thomson, Google ; Thomson, Google |
| TV en direct | 4001 | TCL |
| YouTube | 190 (`BUTTON_3`), 4065 (TCL) | TCL, Thomson, Hisense, JVC, Xiaomi ; TCL |
| Netflix | 191 (`BUTTON_4`), 4062 (TCL), 193 (Xiaomi) | Thomson, JVC ; TCL ; Xiaomi |
| Prime Video | 195 (`BUTTON_8`), 4099 (TCL), 194 (Xiaomi), 1503 et 295 (Hisense) | Thomson ; TCL ; Xiaomi ; Hisense |
| Disney+ | 193 (`BUTTON_6`), 1562 et 607 (Hisense) | Thomson ; Hisense |
| Tubi | 1561 et 606 | Hisense |

- Sur une Google TV 14 Thomson, Source, Réglages, YouTube, Netflix, Prime Video et Disney+ ne font plus rien une fois l'accueil Google TV désactivé.
- Sur la plupart des TCL, Source continue de marcher : le firmware ouvre son propre panneau (`com.tcl.suspension`), parfois avant même le service d'accessibilité. Ouvrir le nôtre en plus afficherait deux panneaux.
- Le même code a un sens différent selon la marque (193), et certaines télécommandes envoient le même code pour plusieurs boutons, distingués par le seul code matériel (Sony : 196 pour trois applications). Le code matériel 240 veut dire « inconnu » et ne distingue rien.
- Un composant actif peut n'être qu'un relais : `com.realtek.globalkeyhandler` et `com.realtek.advancesetting` (TV à puce Realtek, dont une Thomson) et `com.mediatek.tv.service` pour la touche 176 renvoient des touches à l'accueil Google TV. Celui-ci désactivé, elles ne font plus rien alors que le composant reste actif.
- Le bouton TV des TCL envoie 4001, puis le firmware fabrique une touche Guide que le service ne reçoit sans doute pas. Sur certains modèles, le composant actif qui reçoit 4001 ne fait rien.
- Sur quelques TV à puce Realtek, les boutons d'applications n'entrent jamais dans le circuit des touches d'Android : aucun service ne les voit. Ils suivent « Touches non réglables signalées ».
- La télécommande vocale de plusieurs TCL déclare un joystick : `SOURCE_JOYSTICK` seul ne désigne pas une manette.

### Volume maintenu

Dès qu'un service filtre les touches, Android traite Volume avant de créer les répétitions : un maintien n'avance que d'un cran, sauf si la télécommande répète elle-même. Mesuré sur l'émulateur, pressions au niveau du noyau, volume de 3 au départ et 15 au maximum :

| Situation | Appui | Maintien de 2,5 s | Appui puis maintien |
|---|---|---|---|
| Sans service | 3 → 4 | 3 → 15 en 0,76 s | 3 → 15 |
| Filtre seul | 3 → 4 | 3 → 4 | 3 → 5 |
| Filtre et aide des touches | 3 → 4 | 3 → 15 en 0,75 s | 3 → 15 |
| Filtre seul, télécommande qui répète elle-même | 3 → 4 | 3 → 15 | – |

Une seconde application qui filtre donne les mêmes résultats qu'une seule, et l'aide rend alors aussi le maintien normal. La version actuelle a déjà ce défaut chez les utilisateurs dont Home dépend du service ; l'aide le corrige quand Tsuyu est « Actif ».

## Goals / Non-Goals

**Goals:**
- Décision pure et immédiate pour chaque événement, entièrement testable en JUnit.
- Ne rien intercepter tant que ce n'est pas nécessaire : une erreur de SygixOs ne doit jamais casser une touche qui marchait.
- Aucune règle qui suppose une seule marque.

**Non-Goals:**
- Faire passer une action de touche par le shell. Un seul ajout aux commandes privilégiées : lire et lever les paramètres restreints (`ACCESS_RESTRICTED_SETTINGS`) pour SygixOs. Sans cela, Android retire le service d'une application installée hors du Play Store dès qu'il est activé, par Tsuyu comme à la main.
- Lire les fenêtres pour connaître l'application au premier plan.

## Decisions

### 1. Laisser passer plutôt que remplacer
Sans choix, une touche dont l'application d'origine est active n'est pas interceptée. La fonction d'origine garde ainsi ses particularités et une erreur dans notre table ne peut rien casser.

Alternative écartée : enregistrer d'office « Netflix → Netflix » et tout intercepter. Le résultat visible est le même, mais chaque touche dépendrait du service.

### 2. Un service inchangé, une règle pure
`HomeAccessibilityService` garde son nom et son paquet et ne fait que traduire `KeyEvent`. `HomeKeyFilter` devient `RemoteKeyFilter` (domaine) :
- entrée : touche, appareil, sens, répétition, annulation ;
- état : un appui en cours **par touche et par appareil**, avec la décision prise à l'appui, oublié quand le filtrage s'arrête ;
- sortie : consommé ou non, et l'action à lancer au relâchement.

Home reste une règle intégrée, avec le premier plan relevé à l'appui comme aujourd'hui. Un appui vieux de plus de 400 ms (`eventTime` comparé à l'horloge) est laissé en entier à la TV, sans action ; si seul le relâchement est en retard, il est retiré au système, sans action ; les événements d'une manette sont ignorés, Home exceptée ; Home garde sa règle actuelle, où ouvrir SygixOs deux fois est sans effet.

**Un thread pour les touches.** `KeyThread` (données) est le seul thread ajouté, créé à la première liaison du service ou à l'ouverture de « Télécommande », de priorité affichage, endormi tant qu'aucune touche n'arrive. `HomeAccessibilityService.getMainExecutor()` rend son exécuteur : Android y livre les touches dans l'ordre, et la réponse en part aussitôt, même si l'interface est figée.
- `RemoteKeys`, `RemoteKeyFilter`, `KeyFiltering` et `KeyCapture` vivent sur ce seul thread, sans verrou. Le reste de l'application ne leur donne que des valeurs immuables déjà calculées (`StateFlow`), et `RemoteViewModel` leur demande de commencer ou d'arrêter l'ajout d'une touche sans les appeler directement.
- La pause du filtre et `setServiceInfo` se font sur ce thread, entre deux touches, donc dans l'ordre des appuis.
- La connexion passe par ce thread, puis par celui de l'interface pour l'état affiché, la fenêtre de messages et la veille. La déconnexion, annoncée par Android sur le thread de l'interface, y retire aussitôt ces trois éléments, suit ensuite le même chemin, et les retire une seconde fois : une connexion encore en attente ne peut pas rester après elle.
- Si une version d'Android livrait ses rappels sur un autre thread, celui-ci confierait la touche au thread des touches et attendrait sa décision : même résultat, mais avec le retard possible d'aujourd'hui.

Alternatives écartées : le service dans un autre processus (mémoire en plus, réglages et état du premier plan à partager entre processus) ; retirer le filtre quand SygixOs est au premier plan (Home et les touches que la TV garde pour elle n'arriveraient plus) ; alléger seulement l'interface (toute image longue ferait revenir le défaut).

Alternative écartée : traiter aussi les touches dans `MainActivity` quand le service est absent. Les touches sans effet n'y arrivent pas (tableau ci-dessus), et deux chemins pour une même touche risquent deux actions.

### 3. Identité d'une touche
`RemoteKey(keyCode, scanCode)`. Le code matériel est ignoré s'il vaut 0 ou 240. La recherche se fait sur le couple exact, puis sur le code Android sans code matériel. « Ajouter une touche » ramène une touche connue (table du firmware ou `KnownKeys`) à son code Android seul, même si elle n'est pas affichée : le code matériel ne sert qu'aux codes que SygixOs ne connaît pas, sans quoi deux lignes du même nom se partageraient un bouton. `KEYCODE_UNKNOWN` sans code matériel utile n'est pas une touche. La croix, OK (`DPAD_CENTER`, `ENTER`, `NUMPAD_ENTER`), Retour et Home sont exclus dans le type lui-même : un choix enregistré ne peut pas les viser. Les noms des touches courantes sont des ressources dans les cinq langues ; les autres s'appellent « Touche <numéro> ».

### 4. Fonction d'origine et remappage par défaut
`FirmwareKeyTable` lit la ressource `global_keys` par les ressources de l'application, qui voient les mêmes surcouches que le système, et rend touche → composant, ou un échec. `KnownKeys` est la liste des touches connues ci-dessus : code, marque éventuelle, rôle. `OriginResolver` (pur) les combine avec l'état des paquets :

| Accueil d'origine | Table | Touches connues | Résultat |
|---|---|---|---|
| actif | – | – | d'origine, nommée si possible ; jamais remappée |
| désactivé | composant actif | application ou TV en direct, connue pour la marque | remappée si un équivalent est disponible, sauf si le composant est cette application |
| désactivé | relais connu actif | Réglages ou Source | comme un composant désactivé |
| désactivé | autre composant actif | – | d'origine, nommée par l'application |
| désactivé | composant désactivé, ou absent alors que son paquet est déclaré | rôle connu | remappée si un équivalent est disponible, sinon sans effet |
| désactivé | composant désactivé, ou absent alors que son paquet est déclaré | – | équivalent par le code (Réglages, Guide, Source, TV), sinon sans effet |
| désactivé | composant introuvable, paquet non déclaré | application ou TV en direct, connue pour la marque | remappée si un équivalent est disponible |
| désactivé | composant introuvable, paquet non déclaré | – | « Fonction d'origine », rien n'est remappé |
| désactivé | touche absente ou table illisible | rôle connu | remappée si un équivalent est disponible, sinon non listée |
| désactivé | touche absente ou table illisible | – | « Fonction d'origine », rien n'est remappé |

Remapper un bouton d'application qui marchait encore est sans effet visible : la même application s'ouvre. Pour Réglages et Source, remplacer un panneau du constructeur se verrait, d'où la liste fermée des relais. Un code dont le sens varie dans une même marque, comme 193 chez Xiaomi (Netflix ou YouTube), n'est remappé que si la table prouve que la touche est morte. Le rôle des relais Realtek pour Réglages et Source est une déduction, à confirmer avec la version candidate. Source n'est remappée sans preuve de la table que sur les marques connues, et Guide seulement avec cette preuve : confiée à un relais actif, elle reste au système, rien ne montrant qu'un relais la renvoie à l'accueil.

Une touche remappée par défaut a la même décision, la même ligne et le même panneau qu'une touche réglée : l'interface ne reçoit que l'action, sans son origine. « Fonction d'origine » est donc un choix enregistré, différent de l'absence de choix, qui seule permet le remappage par défaut.

Un rôle propre à une marque ne vaut que si `Build.BRAND` ou `Build.MANUFACTURER` la désigne. Source est laissée au système quand un panneau de constructeur connu (`com.tcl.suspension`) est actif ou d'état inconnu. Le manifeste déclare dans `<queries>`, par leur nom, les paquets de TV et de constructeur connus, et un intent par fonction de la décision 8 qui dépend d'une résolution : `VIEW_INPUTS`, assistant, programmes et chaînes de TV. Déclarer l'action `GLOBAL_BUTTON` ne servirait à rien : Android ignore les actions protégées pour la visibilité.

Une marque ajoutée plus tard est une ligne de `KnownKeys` et son test, sans autre code.

**Autre application de touches.** Android envoie un appui à chaque service qui filtre, puis le retire au système si l'un d'eux l'a pris ; aucun ne connaît la réponse des autres. Remapper par défaut une touche déjà réglée ailleurs lancerait donc deux applications. Si la liste des services devient illisible, la dernière application connue est gardée ; sans lecture réussie, aucune n'est supposée. `OtherKeyApps` lit `AccessibilityManager.getEnabledAccessibilityServiceList` : service d'un autre paquet, hors applications du système, avec la capacité de filtrer les touches. La capacité sert plutôt que l'indicateur courant, qu'une application peut retirer un instant, comme SygixOs. `AccessibilityServicesStateChangeListener` signale les changements, sans relecture périodique. `OriginResolver` rend alors « laissée à une autre application » à la place de « remappée » ou « sans effet ».

Alternatives écartées : ne suspendre que les boutons d'applications (Source ou Réglages peuvent aussi être réglés ailleurs) ; attendre pour voir si une application s'ouvre (délai à chaque appui, et réponse incertaine).

### 5. Une décision par touche, déjà prête
`RemoteButtons` (graphe de l'application) combine choix, table, état des paquets et cibles disponibles en un `StateFlow<Map<RemoteKey, RemoteDecision>>` démarré au premier besoin du service ou des réglages. `onKeyEvent` lit sa valeur, sans attendre. Un changement de paquet ne recalcule que les touches qui le concernent. Avant la première valeur, seule Home est traitée.

### 6. Filtrage et aide des touches
`KeyFiltering` (domaine) décide si le service filtre, première règle vraie :
1. le filtre est actif et un appui traité est en cours : oui, jusqu'à son relâchement ou l'extinction de l'écran ;
2. Home dépend du service, ou un ajout est en cours : oui ;
3. aide des touches non connectée, ou manette connectée : non ;
4. une touche a une action, ou est « Sans effet » avec SygixOs au premier plan : oui ;
5. sinon : non.

Un appui reçu après l'arrêt du filtre est laissé à la TV : son relâchement n'arriverait plus au service.

Home dépend du service tant que SygixOs n'est pas l'écran d'accueil effectif au sens de `launcher-shell`, inconnu compris. Android ne prévient pas d'un changement d'écran d'accueil : cet état est relu à la connexion du service, à chaque changement de paquet, au réveil de la TV, au retour dans SygixOs et avant chaque suspension.

Le service applique la décision en retirant ou remettant `FLAG_REQUEST_FILTER_KEY_EVENTS`, et fixe ses indicateurs à chaque connexion : un indicateur retiré le reste après une réactivation. Les manettes sont suivies par `InputManager`. Une manette déclare à la fois `SOURCE_GAMEPAD` et `SOURCE_JOYSTICK` et n'est pas virtuelle.

L'aide des touches est le seul service utilisateur de Tsuyu consacré à la télécommande ; garder Volume maintenu est sa première fonction. Une autre fonction liée aux touches s'y ajouterait par une classe, sans second service ni second lecteur ; rien n'est écrit d'avance pour cela. Elle reste distincte de `PrivilegedOpsService`, qui exécute des opérations fixes puis s'arrête, et partage avec lui la liaison à Tsuyu. Elle est lancée quand une touche a une action ou est « Sans effet », ou que Home dépend du service, et s'arrête 10 secondes après le dernier besoin : un choix retiré puis remis ne la relance pas. Elle lit les périphériques d'entrée, ignore dès la lecture tout ce qui n'est pas Volume + ou −, et, le filtre étant actif, demande au système les crans suivants d'un maintien par l'appel qu'il utilise lui-même (`AudioService.handleVolumeKey`). Elle se tait si la télécommande répète elle-même. Elle ne reçoit de SygixOs que « filtre actif ou non » et ne lui rend que son état. Elle meurt avec le processus de SygixOs.

Alternatives écartées : suspendre le filtre après un changement de volume (le premier maintien reste cassé) ; lire toutes les touches par l'aide, sans filtre (elle verrait tous les appuis, et une touche encore traitée par la TV ferait deux actions) ; capturer la télécommande et la recréer (elle ne répondrait plus si l'aide se fige).

### 7. Stockage
Un fichier DataStore `remote_buttons`, une entrée par touche (`key:<code>[:<code matériel>]`), valeur courte : `app:<paquet>`, `screen:<nom>`, `resume`, `tv:<fonction>[:<id de source>]`, `none`, `origin`, ou `listed` pour une touche ajoutée sans choix. Une valeur inconnue est ignorée, pas effacée. Un fichier endommagé repart vide pour ce fichier seulement (`ReplaceFileCorruptionHandler`), comme dans Tsuyu.

Alternatives écartées : le fichier `launcher` (tout le reste de l'accueil le relit à chaque écriture) et un document JSON unique (un choix illisible ferait perdre les autres).

### 8. Exécution des actions
`RemoteActionRunner` (données) exécute hors du thread d'entrée, délai borné, échec signalé par le texte d'ouverture existant, dans une petite fenêtre posée par le service (`TYPE_ACCESSIBILITY_OVERLAY`, ni focalisable ni touchable, 3,5 s). Android 14 supprime le toast d'une application sans autorisation de notification quand une autre est au premier plan ; le toast ne sert que si le service n'est pas connecté.

Les écrans de SygixOs et la reprise de la lecture passent par `MainActivity`, qui peut ne pas exister encore. La demande est lue à la création comme à `onNewIntent`, gardée jusqu'à la fin de l'écran de démarrage, puis consommée une seule fois : une activité recréée (langue, processus restauré) ne la rejoue pas. La reprise attend la rangée À suivre 3 secondes au plus.

| Action | Moyen | Disponible si |
|---|---|---|
| Application | intent de lancement Leanback, sinon standard | paquet installé et activé |
| Écran de SygixOs | `LauncherSystemIntents`, avec l'écran demandé en extra, protégé par le jeton du processus comme aujourd'hui | toujours ; À suivre si la rangée est affichée |
| Reprendre la lecture | ouverture existante d'un item d'À suivre, par `MainActivity` | toujours ; accueil si la rangée est vide |
| Réglages Android | `Settings.ACTION_SETTINGS` | intent résolu |
| Choix de la source | `VIEW_INPUTS` vers une application système active, sinon `SourcesActivity` | un panneau système ou au moins une entrée |
| Entrée HDMI | décision 9 | entrée déclarée par la TV |
| TV en direct | `ACTION_VIEW` sur les programmes, sinon sur les chaînes de `TvContract` | intent résolu |
| Veille | `GLOBAL_ACTION_LOCK_SCREEN` | action annoncée par `getSystemActions()` |
| Lecture/pause | `AudioManager.dispatchMediaKeyEvent` | toujours |
| Muet | `AudioManager.adjustVolume(ADJUST_TOGGLE_MUTE)` | volume non fixe |
| Assistant | `ACTION_VOICE_COMMAND`, sinon `ACTION_ASSIST` | intent résolu |

### 9. Panneau des sources
`TvSources` (données) lit `TvInputManager` : entrées physiques non masquées, entrées HDMI triées par identifiant (le numéro de port n'est lisible que par le système), un appareil CEC seul sur son port en donne le nom, le choix enregistré visant toujours le port, dont l'identifiant reste quand l'appareil disparaît, nom de l'utilisateur puis de l'appareil puis du port. L'état « branché » n'est pas affiché : plusieurs TV déclarent tous les ports branchés. L'ouverture passe par `ACTION_VIEW` sur `TvContract.buildChannelUriForPassthroughInput(id)`, de type `vnd.android.cursor.item/channel`, adressée à l'application de TV système quand il y en a une : sinon une app tierce capable de lire ces adresses fait apparaître un sélecteur Android.

`SourcesActivity` est une activité transparente à part, pas un écran de `MainActivity` : elle s'ouvre par-dessus une vidéo et se ferme sans repasser par l'accueil. Elle a sa propre tâche Android (`taskAffinity` vide, absente des récents) et se ferme à l'arrêt : dans la tâche de SygixOs, l'accueil apparaîtrait derrière elle. Elle ne compte pas comme SygixOs au premier plan pour Home. Elle réutilise les composants de panneau du design system.

### 10. Ajout d'une touche et touches non réglables
`KeyCapture` est armé pour 10 secondes à la demande du ViewModel et désarmé à la fermeture, au passage en arrière-plan ou à la connexion perdue. Armé, il produit un résultat : touche réglable (consommée), navigation (transmise, pour que Retour annule et que Home ferme les réglages), sans code distinctif, volume (vu par la diffusion système), prise par la TV (SygixOs perd le premier plan sans avoir reçu de touche), délai dépassé. Chaque résultat a son message. Le panneau est une fenêtre à part : la page des réglages intercepte Gauche et Retour.

Le panneau d'une touche affiche ses deux codes. Sans TV sous la main, c'est ce qu'un testeur envoie pour qu'une marque soit ajoutée à `KnownKeys`.

### 11. Interface
Les nouveaux écrans sont d'abord dessinés dans la maquette Penpot, avec les composants, styles et espacements du design system existant ; un composant manquant y est ajouté avant d'être utilisé. L'interface n'est codée qu'après validation de la maquette par le propriétaire.

La catégorie est une section de réglages indépendante avec son propre ViewModel (`RemoteViewModel`). Lignes, panneaux et dialogues réutilisent les composants communs issus du groupe 4 de `code-refactor` ; cette partie ne commence qu'après lui.

### 12. Activation du service
`DefaultLauncherController` gagne une opération « activer le service », sous le même verrou que les autres séquences : deux séquences partagent l'accès privilégié, que la première terminée referme. Elle enregistre `SetupStep.ACCESSIBILITY` si SygixOs a réellement modifié le réglage, et une étape à part, `SetupStep.SERVICE_REPAIR`, si c'est par Tsuyu : la réparation automatique couvre alors ce service, sans changer les lignes « avec Tsuyu » et « sans Tsuyu », et l'étape disparaît avec lui. Elle est appelée :
- par « Télécommande », Tsuyu étant « Actif » ; en échec, OK réessaie par Tsuyu : cette page n'ouvre jamais les réglages d'Android. L'activation n'y réussit qu'une fois le service connecté, attendu quelques secondes sans garder ni le verrou ni l'accès à Tsuyu ;
- par `disable()` après la vérification réussie, Tsuyu étant « Actif », sans passer par l'état d'erreur de la séquence ;
- une fois au retour au premier plan, si SygixOs est l'écran d'accueil effectif, l'accueil d'origine désactivé, le service absent et Tsuyu « Actif » : avec un autre launcher choisi, Home doit continuer d'ouvrir celui-ci.

Une valeur du fichier `launcher` retient que cette activation automatique a été tentée, et si elle a réussi. Elle empêche de réactiver un service que l'utilisateur a retiré, et dit à `restore()` de le retirer si aucune touche n'est réglée. Un service absent au retour au premier plan efface cette réussite, sauf si une mise à jour a pu le retirer : s'il est remis ensuite à la main, il appartient à l'utilisateur. Un service déjà posé par une version précédente puis retiré n'est pas réactivé. Le retrait est la première moitié de `rebindAccessibility()`, déjà admise par la liste fermée des commandes.

Tsuyu qui s'arrête ou ne répond pas pendant la connexion est un accès perdu, pas une connexion impossible : cet état ne décrit que le port de débogage de la TV. La ligne « Tsuyu » et « Télécommande » ne disent donc « Indisponible » que pour un Tsuyu absent ou à mettre à jour, qui a besoin de ce port ; un Tsuyu arrêté, à autoriser ou actif garde son propre état. La voie automatique, elle, reste « Indisponible sur cette TV » après un port trouvé fermé, même avec Tsuyu installé, tant que Tsuyu n'est pas « Actif » ; le choix avec Tsuyu revient dès que Tsuyu répond, autorisé ou non. Si Tsuyu est toujours « Actif » mais n'a pas répondu, la page de départ affiche « Configuration interrompue ». SygixOs ne démarre pas Tsuyu : « Démarrer Tsuyu » est un guide, dont le bouton ouvre l'application.

Un service retiré par Android n'est pas un service désactivé par l'utilisateur. Mettre SygixOs à jour depuis un fichier remet les paramètres restreints, et Android retire aussitôt le service ; une mise à jour par SygixOs lui-même ou un redémarrage gardent tout. SygixOs retient donc l'installation (date de mise à jour du paquet) dans laquelle il a vu son service activé pour la dernière fois, à la main ou par Tsuyu. Le service manquant au retour au premier plan :
- même installation : l'utilisateur l'a désactivé ; la trace est effacée, sans appel à Tsuyu, et SygixOs ne le réactive jamais ;
- installation mise à jour depuis : `repair()` lit les paramètres restreints par Tsuyu s'il est déjà « Actif », sinon attend un prochain retour au premier plan ; SygixOs ne lance jamais Tsuyu.

Cette lecture ne retient qu'un refus explicite, celui qu'écrit l'installation depuis un fichier :
- refusés : Android a retiré le service ; SygixOs lève le blocage et le remet, avec les mêmes limites et la même trace que les autres réparations ;
- permis ou valeur par défaut : l'utilisateur l'a désactivé ; la trace est effacée et SygixOs ne le réactive jamais.

La levée elle-même reste plus large : elle traite aussi une valeur par défaut qui refuse.

Le fichier `launcher` fait partie de la sauvegarde d'Android. Une trace plus ancienne que la première installation du paquet vient d'une installation précédente : elle est ignorée.

L'essai est noté avant la lecture, avec le démarrage de la TV et l'installation : un essai manqué n'est repris qu'après l'un ou l'autre.

Limite : si l'utilisateur désactive le service et met SygixOs à jour depuis un fichier sans repasser par SygixOs entre les deux, rien ne distingue ce cas d'un retrait par Android. Il en va de même s'il le désactive juste après une mise à jour, avant d'ouvrir SygixOs, alors que les paramètres restreints étaient déjà refusés. SygixOs remet alors le service une fois ; désactivé de nouveau, il le reste.

Les versions candidates 0.7.0 ne gardaient pas cette trace. `SetupStep.SERVICE_REPAIR` seul ne suffit pas à la remplacer : il reste quand l'utilisateur désactive le service. Seul compte comme vu activé le service activé au remplacement de l'accueil d'origine et jamais vu absent depuis ; il compte comme vu à la première installation du paquet, donc jamais sur une installation neuve.

Dans `PrivilegedShell`, activer et relier le service passent par la même écriture : lever les paramètres restreints, écrire la liste, puis la relire une seconde après. « Par autorisations » laisse l'utilisateur activer le service dans Android : Tsuyu étant « Actif », le même blocage est levé juste avant d'ouvrir Accessibilité, avec une attente bornée pour que la fenêtre s'ouvre toujours.

Dans « Par autorisations », la voie automatique étant « Active », les réglages présents dans « Détails des modifications » ne comptent plus : sans cela, la voie passerait à « En partie », puis « Bloquée », sans que l'utilisateur ait rien autorisé.

### 13. Livraison
Une version candidate est publiée dès que tout passe sur l'émulateur. Ses notes demandent aux testeurs, par marque, une courte liste de boutons à presser et les codes de ceux qui ne marchent pas. La version stable attend le retour du propriétaire sur la TV de référence.

## Risks / Trade-offs

- [L'aide des touches dépend d'un appel interne d'Android] → absent ou refusé, elle se déclare indisponible, rien n'est filtré et « Télécommande » le dit.
- [Une version d'Android ne livre plus ses rappels par `getMainExecutor()`] → les touches marchent encore, avec un retard possible quand l'interface est occupée ; à vérifier à chaque nouvelle version d'Android.
- [Appuis très rapprochés sur Volume, à partir d'environ 7 par seconde] → limite d'Android, acceptée : quand un service filtre les touches, Android retient chaque appui de volume 150 ms pour guetter la combinaison Marche + Volume, et un nouvel appui relance l'attente. Le volume avance alors par sauts et sa valeur finale est juste. SygixOs ne peut pas annuler les appuis retenus : en appliquer un plus tôt le compterait deux fois.
- [L'aide garde un processus ouvert] → mémoire et repos mesurés avant la version candidate ; arrêtée quand aucune touche n'a d'action.
- [Le remappage dépend de Tsuyu] → choix assumé pour ne jamais gêner le volume ; dit dans « Télécommande » et dans le README.
- [Un modèle dont les codes ne sont pas connus] → la touche reste réglable à la main, et ses codes sont affichés pour être signalés.
- [Le panneau du constructeur s'ouvre en plus du nôtre] → liste des panneaux connus, à compléter avec les retours ; la touche Source reste réglable sur « Ne rien faire » ou la fonction d'origine.
- [La même touche réglée dans SygixOs et dans une autre application lance deux actions] → Android ne permet pas de le savoir ; « Télécommande » nomme l'autre application et demande de régler la touche dans une seule des deux.
- [Une touche réglée ne répond plus si le service est arrêté par la TV] → la touche retrouve sa fonction d'origine ; « Réparation automatique » (Tsuyu) et l'état « Bloqué » existent déjà.
- [Home passe à SygixOs quand le service est activé pour les touches] → dit avant l'activation ; le rétablissement de l'accueil Google TV retire le service si aucune touche n'est réglée.
- [Un récepteur de manette laissé branché met les touches en pause en permanence] → « Télécommande » l'indique.
- [Publication sur Google Play] → l'usage de l'accessibilité devra être déclaré ; le texte affiché avant l'activation en est la base (point 23 du backlog).

## Migration Plan

Aucune donnée existante à migrer. Le service déjà activé le reste, car son nom ne change pas. Un retour à une version antérieure laisse le fichier `remote_buttons` inutilisé : toutes les touches reprennent leur fonction d'origine.

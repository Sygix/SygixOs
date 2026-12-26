# Design

## Context

Audit de la v0.6.1 : 203 fichiers et 22 600 lignes de production, 242 fichiers et 33 200 lignes de tests, 1 489 tests. Le socle est sain : design system réel, règles pures dans `domain`, délais bornés, sessions de suivi solides. La dérive est dans l'assemblage. Le même travail a été fait sur Tsuyu ; ses principes sont repris ici.

| Principe de Tsuyu | Dans SygixOs |
|---|---|
| Un seul graphe construit les objets durables | `AppGraph` (décision 1) |
| Une aide pour « essayer sans avaler l'annulation » | `attempt` (décision 2) |
| Une fabrique de ViewModel | `sygixViewModel { graph -> }` (décision 1) |
| Une règle de focus | `FocusFallback.entry` existe déjà ; seules les demandes de focus sont à unifier (décision 4) |
| Décisions hors des composables et des activités | `HomeNavigation`, `HeroRotation` (décision 8) |
| L'écran reçoit des actions, pas un ViewModel | sections de réglages, `TrackingUiActions` (décisions 4 et 5) |
| Audit des tests en dernier, par mutations | groupe 10 |

## À ne pas toucher

Réglé sur la vraie TV, ou enregistré chez les utilisateurs :

- Pipeline d'images : algorithmes d'`ArtworkRepository`, `ArtworkScheduler`, `ProviderQueries`, parallélismes, délais, seuil de 640 px, tailles de caches, `HeroVideoCache`. Une régression d'images a déjà eu lieu (v0.3.1). Seuls les défauts du groupe 2 y sont permis.
- Fluidité de la grille : `WithFocusedApp`, lectures différées, `withoutReadObservation`, `TvFocus`, `PillPaint`, `GlassBackdrop`, `ScrollFollower`, ombre des menus retardée de deux frames.
- `TraktApi` (renouvellement et marqueur « incertain »), `KeystoreTrackingSession`, `TrackingRequestAuthorization`, purge à la déconnexion ; seule exception, l'injection du dispatcher dans `TrackingAccountLifecycle` (tâche 1.2).
- `TrackingDatabase` et ses migrations, clés de cache Room, clés DataStore, noms d'énumérations enregistrés, nom des travaux WorkManager, nom complet et constructeur de `TrackingSyncWorker`, clés ADB. Un marquage hors ligne en attente serait perdu si WorkManager ne retrouvait plus sa classe.
- Noms de composants : `.data.HomeAccessibilityService` et `.ui.MainActivity`, cités aussi par `SygixHomeComponent`, `SygixHomeService` et le manifeste de mesure. Les renommer désactiverait le service ou l'écran d'accueil par défaut.
- `PrivilegedCommands.allowed` et les codes AIDL : frontière de sécurité.
- `SwitchingAccess`, `LauncherSystemController`, `defaultLauncherView` : déjà propres.

## Goals / Non-Goals

**Goals:**
- Un endroit par décision, et un écran ajouté sans recopier de câblage.
- `main` toujours vert, sans relance.
- Pouvoir attribuer une régression à un groupe.

**Non-Goals:**
- Un nombre de lignes cible. Chaque PR donne séparément les lignes de production et de test, pour information.

## Decisions

### 1. Un graphe, une fabrique
`AppGraph` construit tous les objets durables ; `SygixOsApp` ne garde que le cycle de vie, les receivers et l'`ImageLoader`. `AccessibilityConnection` en devient une instance au lieu d'un objet global. Les trois `Factory`, la fabrique anonyme d'un composable et les conversions vers `SygixOsApp` sont remplacées par `sygixViewModel { graph -> }`, sur `viewModelFactory` de `lifecycle`. L'ordre d'initialisation paresseuse est gardé, ainsi que les points d'extension de `TestSygixOsApp`.

Alternative écartée : Hilt ou Koin. Une centaine d'objets construits une fois ne justifie ni génération de code ni résolution à l'exécution.

### 2. `attempt`
`attempt { }` en ligne attrape `Exception`, relance l'annulation, mais rend comme un échec le dépassement d'un délai posé **dans** son bloc. Un délai posé autour de lui est relancé : `attempt` vérifie d'abord que la coroutine courante est encore active. Sans cette distinction, les délais globaux du suivi (30 s d'enrichissement, 180 s d'envoi) marqueraient en erreur réseau tous les éléments restants.

Dans le lot 1, `attempt` remplace les `runCatching` autour de code suspendu hors du suivi. Les 67 blocs `catch (CancellationException) { throw }` du suivi ne sont repris qu'au groupe 5, fournisseur par fournisseur, et seulement là où le bloc ne contient pas son propre délai. Les listes d'erreurs relancées propres à chaque fournisseur restent à l'appel : elles diffèrent volontairement.

### 3. Contrats dans `domain`
`AdbAccess`, `HomeOperations`, `HomeStateReader`, `VendorBootOutcome`, `StockHomePackages` et `SygixHomeComponent` passent de `data` à `domain`, et `domain` n'importe plus `data`. Les imports de `tracking` par `domain` et `model` restent : ce sont des types de valeur, revus avec le groupe 5. Les intents vers `MainActivity` sont construits par une fabrique fournie au graphe, pour que `data` n'importe plus `ui`.

### 4. Réglages
Une catégorie est une `SettingsSection` : identité, titre, disponibilité, entrée et contenu. La liste, l'entrée au D-pad et le contenu se lisent dans le même objet ; en ajouter une ne touche plus ni `SettingsState`, ni `SettingsActions`, ni `SettingsViewModel`. Composants communs :

- `SettingsPaneScaffold` : en-tête, tag, focus initial, défilement ;
- `ChoicePreferenceRow<T>` : ligne, chevron, menu et retour du focus ;
- `TvPopup` et `TvDialog` : touches rapides, Retour, arrondi et ombre ;
- `InitialFocus(key)` et `requestAfterFrames(n)` au-dessus de `FocusTargets`.

Les écarts voulus restent des paramètres : fermeture à l'arrêt de l'activité pour l'écran d'accueil, une ou deux frames d'attente selon l'endroit.

### 5. Suivi
`TrackingController` exige un dépôt et un ordonnanceur ; les branches sans dépôt disparaissent. Les 22 tests qui s'en passaient sont d'abord portés sur le vrai dépôt, avec une base Room en mémoire. `TrackingGraph` remplace la double construction de `TrackingRuntime` et `TrackingSyncServices`, WorkManager compris. `TraktProvider` et son équivalent BetaSeries sont séparés en catalogue, bibliothèque, modifications et conversion, avec quatre types partagés : pages partielles, collecte de pages, confirmation d'une modification, réserve d'épisodes.

Piège connu : l'association BetaSeries continue d'interroger après une erreur réseau ou de protocole. Donner un parent commun aux erreurs des deux services rendrait silencieuse une erreur aujourd'hui affichée. Un test verrouille ce cas avant tout changement.

### 6. Accueil par défaut et préférences
`DefaultLauncherController` garde l'état et la navigation, et délègue à `TsuyuSetupFlow`, `HomeSetupSequences` et `HomeRepair`. `LauncherPrefs` devient quatre classes (catalogue, mémoire d'À suivre, système, affichage) sur la même instance DataStore. Un test écrit avec l'encodeur de la v0.6.1 et relit avec le nouveau code, puis l'inverse.

### 7. Mise à jour et téléchargements
`VerifiedDownload`, `ApkSessionWriter` et `sameSigner` servent aux deux installateurs. Chacun garde ses erreurs, ses états, et ce qui lui est propre : profil et relance pour SygixOs, confirmation par l'utilisateur pour Tsuyu. Le transport HTTP ne change pas : redirections en HTTPS, délai total de `self-update` et URL finale contrôlée restent tels quels.

### 8. Accueil
Dans l'ordre : fichiers séparés sans changement de code, puis règles pures extraites. `HeroRotation` (rotation et secours) et `HomeNavigation` (zone, touches, menus) se testent en JUnit. `HomeViewModel` cède la validation des images et les flux du héro. Deux PR par écran, pour distinguer un déplacement d'un changement de logique.

### 9. Images par paquet
Le groupe 3 ajoute l'événement `PackageChange(paquet ou tous)`, émis par le receiver existant, dont `remote-button-mapping` a besoin ; le compteur global continue d'en dépendre. Le groupe 8 remplace ce compteur par une version par paquet. Une tuile n'observe que son paquet ; le héro et À suivre reçoivent l'événement. La liste d'applications le reçoit déjà avec `grid-app-management`, ou ici si ce change n'est pas fait avant.

### 10. Tests instables
Aucun test instable n'est accepté : ni relance automatique, ni annotation de réessai, ni délai allongé pour faire passer. Un test qui échoue sans changement de code est corrigé à la cause ; s'il ne protège aucune règle qu'un autre test ne protège déjà, il est retiré. La cause connue est le mélange d'une horloge de test et de vrais threads (Room, `Dispatchers.IO`) dans le suivi.

### 11. CI
Départ mesuré : 3 min 47 à 4 min 47 de Gradle par PR, dont 86 à 100 s de tests ; le reste est surtout de la compilation. La release n'est construite qu'au tag, donc une erreur R8 n'apparaît qu'à la publication. Les trois derniers échecs de `main` sont un test instable et deux dépendances que Maven Central n'a pas fournies à Gradle juste après une PR Dependabot.

Repris de Tsuyu :
- `scripts/check-scope.sh` choisit rien (documentation), les tests (code de test) ou tests et release en parallèle (code de production et tout le reste, si la release ne dure pas plus que les tests) ; la partie release construit ce que le tag construit, profil compris ; un travail final garde le nom `test`, exigé par la protection de branche ;
- les bibliothèques Android de Robolectric sont résolues par Gradle et gardées dans son cache, au lieu d'être téléchargées par le premier test, cache de configuration compris ;
- cache Gradle non nettoyé à chaque passage, téléchargement du cache borné à une minute, dix minutes au plus par travail, rapports publiés en cas d'échec.

Objectif du contrôle `test` : une PR de documentation sous 1 minute, les autres sous 5 minutes, sous 4 si le découpage des tests en plusieurs processus le permet ; il n'est gardé que si la mesure montre un gain. Le risque d'un refus de Maven Central est réduit si une solution simple existe, sinon il est accepté et écrit dans la PR.

## Ordre

| Groupe | Après | En parallèle avec |
|---|---|---|
| 1 Tests et CI | – | – |
| 2 Défauts | 1 | – |
| 3 Socle | 2 | – |
| 4 Réglages | 3 | `remote-button-mapping` 3 et 4 |
| 5 Suivi | 3 | 6, 7 |
| 6 Accueil par défaut | 3, `remote-button-mapping` 7 | 5, 7 |
| 7 Mise à jour | 3 | 5, 6 |
| 8 Images par paquet | 3 | 5, 6, 7 |
| 9 Accueil et héro | 4, 5, 8 | – |
| 10 Audit des tests | tout | – |

La version qui livre la télécommande contient le lot 1. Le lot 2 vient ensuite, sans la retarder.

## Réalisation

Un orchestrateur répartit le travail entre des sous-agents, un par PR, chacun dans son propre worktree. Chaque PR est ouverte en brouillon, puis relue par un autre agent que son auteur avant d'être proposée à la fusion. Deux PR en cours ne modifient pas les mêmes fichiers.

| PR | Contenu | Après |
|---|---|---|
| A | 1.1 à 1.3, tests du suivi | – |
| B | 1.4 à 1.6, CI et SDK | – |
| C | 2.1 à 2.4, défauts de l'application | B, qui supprime les téléchargements refusés pendant les tests |
| D | 2.5 à 2.7, défauts du suivi et d'un téléchargement d'image | A |
| E | 3, socle | C, D |
| F | 4, réglages | E |
| G | `remote-button-mapping` 3, règles et stockage | E |
| V | `remote-button-mapping` 4.7, aide des touches | – |
| H | `remote-button-mapping` 4, service, actions et sources | G, V |
| I | `remote-button-mapping` 5 et 6, écrans | F, H, maquette validée |
| J | `remote-button-mapping` 7 et 8, accueil d'origine et documentation | I |

La TV n'étant pas disponible pour le lot 1, il est validé sur l'émulateur, puis par la version candidate de la télécommande. Les groupes 8 et 9, qui touchent aux images et à la fluidité, attendent un essai sur la vraie TV.

L'ADB intégré doit disparaître dans une version suivante (backlog 24) : `AdbAccessGateway` et `SwitchingAccess` changent de place si le socle l'exige, sans autre travail de structure.

## Risks / Trade-offs

- [Une régression d'images ou de fluidité invisible en test] → groupes 8 et 9 jugés sur la TV en `assembleRelease`, chacun dans sa PR.
- [Le launcher ne démarre plus après une mise à jour] → chaque groupe installé par-dessus la v0.6.1 reconstruite avec la même clé d'essai, SygixOs étant l'écran d'accueil par défaut. L'APK publié est signé par une clé que seule la CI possède : la vraie mise à jour n'est essayée qu'avec la version candidate.
- [Un test modifié pour suivre le refactor cache une régression] → les assertions ne changent pas dans un commit de refactor ; un test qui doit changer est signalé dans la PR.
- [Deux refactors en parallèle sur le même fichier] → l'ordre ci-dessus ; un seul émulateur à la fois.

## Migration Plan

Aucune migration. Revenir à la version précédente relit les mêmes fichiers. Un groupe se retire en annulant sa PR.

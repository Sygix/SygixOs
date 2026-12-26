# Tasks

Aucune tâche ne change un comportement visible, un texte ou une donnée enregistrée, sauf le groupe 2. Une tâche qui ne peut pas l'éviter s'arrête et le signale. Les fichiers « À ne pas toucher » de `design.md` ne sont pas modifiés.

**Fin de groupe** : `./gradlew test assembleRelease` passe, l'app s'installe par-dessus la v0.6.1 reconstruite avec la même clé d'essai et démarre sur l'émulateur Android TV, une revue de code sans défaut ouvert, lignes de production et de test données séparément dans la PR.

## 1. Tests et CI fiables

- [x] 1.1 Reproduire l'échec de `TrackingOfflineSettingsTest.offlineEpisodeAdvancesSharedHeroAndRowWithoutTakingSettingsFocus` par exécutions répétées sous charge, puis en corriger la cause, ou retirer le test si un autre couvre déjà sa règle ; vérifié par la cause et la commande de charge écrites dans la PR, et 200 exécutions sous la même charge sans échec
- [x] 1.2 Injecter les dispatchers de `TrackingRepository`, `TrackingSync`, `TrackingAccountLifecycle` et `TrackingRuntime` et les exécuteurs de Room, et retirer des tests toute attente en temps réel ; vérifié par l'absence de `Dispatchers.IO` dans ces fichiers et de `withTimeout` réel dans `TrackingOfflineControllerTest`, puis par la suite complète passée 10 fois sous charge sans échec
- [x] 1.3 Rassembler les faux objets recopiés (session de suivi, fournisseur de suivi, appui sur une touche) ; vérifié par une seule définition de chacun et des assertions inchangées
- [x] 1.4 Ajouter `scripts/check-scope.sh` et le nouveau `test.yml` selon la décision 11 ; vérifié par le script essayé sur une liste de fichiers de documentation, de code et de build, et par les durées de la PR comparées aux objectifs
- [x] 1.5 Résoudre les bibliothèques de Robolectric par Gradle ; vérifié par la suite passée sans réseau une fois le cache rempli, deux fois de suite avec le cache de configuration
- [x] 1.6 Passer `compileSdk` à 37.1 dans le build et les trois workflows ; vérifié par la compilation avec la version de Compose demandée par la PR Dependabot de Gradle

## 2. Défauts trouvés pendant l'audit

- [x] 2.1 Configuration de l'accueil : un délai dépassé pendant l'activation du démarrage affiche l'échec au lieu de laisser l'écran de progression ; vérifié par un test qui échoue avant
- [x] 2.2 Un test du port annulé ou remplacé n'écrit plus d'état ; vérifié par un test où le port répond après le choix « sans Tsuyu » et après une relance
- [x] 2.3 Écritures de `UpdateRepository` et portée de l'application : une erreur de stockage ne ferme plus le launcher et passe par l'état d'erreur existant de l'opération en cours, sinon par le journal ; vérifié par un test avec un stockage qui échoue à chaque écriture concernée
- [x] 2.4 `ArtworkRepository` : erreurs des rafraîchissements en arrière-plan rattrapées ; vérifié par un test d'erreur de base sur chacun des trois chemins
- [x] 2.5 Suivi : une coupure pendant la lecture d'une réponse est une erreur réseau, réessayée pour une lecture ; vérifié par un serveur de test qui coupe au milieu du corps
- [x] 2.6 Suivi : un échec d'ouverture du cache d'identités est classé en erreur de stockage ; vérifié par un fichier ordinaire à la place de son dossier
- [x] 2.7 Images de programmes : une demande qui arrive pendant l'annulation du même téléchargement en lance un nouveau, au lieu de recevoir cette annulation ; vérifié par un test qui échoue avant

## 3. Socle commun

- [x] 3.1 Verrouiller par un test les noms du service d'accessibilité et de l'activité d'accueil entre manifestes, classes, constantes et commandes, le nom complet et le constructeur de `TrackingSyncWorker` et le nom de son travail ; vérifié par le test qui passe sur la v0.6.1
- [x] 3.2 Ajouter `attempt` et l'utiliser aux endroits cités par la décision 2 ; vérifié par ses tests (succès, erreur, délai interne, délai englobant relancé, annulation relancée) et la liste des endroits remplacés dans la PR
- [x] 3.3 Déplacer les contrats de la décision 3 ; vérifié par l'absence d'import de `data` dans `domain` et de `ui` dans `data`
- [x] 3.4 Créer `AppGraph` et y déplacer toutes les constructions, `AccessibilityConnection` comprise ; vérifié par un seul endroit de construction pour chaque objet durable, `TestSygixOsApp` inchangé, et un test écrit avant qui prouve qu'au démarrage suivi, images de programmes et contrôleur d'accueil ne sont pas encore construits
- [x] 3.5 Remplacer les fabriques de ViewModel par `sygixViewModel` ; vérifié par l'absence d'autre `ViewModelProvider.Factory` en production
- [x] 3.6 Émettre `PackageChange` selon la décision 9, le compteur global en dépendant ; vérifié par un test où un paquet installé, modifié, désactivé et supprimé donne chacun un événement à son nom
- [x] 3.7 États partagés lus d'un fichier DataStore (mises à jour, préférences du suivi) : une première lecture en échec est retentée au lieu de figer l'état jusqu'au redémarrage ; vérifié par un test où le stockage échoue une fois puis répond
- [x] 3.8 Retirer `onConfirmed` et tout code que les tâches précédentes rendent inutile ; vérifié par la liste des symboles retirés dans la PR et les tests

## 4. Réglages

- [x] 4.1 Avant tout changement, fixer par des tests le focus initial, les bords, Retour et la disparition d'une ligne dans chaque catégorie ; vérifié par leur passage sur le code actuel
- [x] 4.2 Ajouter `TvPopup`, `TvDialog`, `ChoicePreferenceRow`, `InitialFocus` et `requestAfterFrames`, et remplacer les copies ; vérifié par les tests de 4.1 et ceux des menus, inchangés
- [x] 4.3 Passer chaque catégorie en `SettingsSection` avec `SettingsPaneScaffold`, « Applications cachées » avec son propre modèle ; vérifié par un test qui ajoute une section fictive sans modifier `SettingsScreen` ni `SettingsViewModel`
- [ ] 4.4 Parcourir toutes les catégories sur l'émulateur en `assembleRelease` et comparer chaque écran à la version publiée ; vérifié par un résultat par catégorie dans la PR, puis sur la TV avec la version candidate

## 5. Suivi

- [ ] 5.1 Verrouiller par des tests les erreurs relancées par chaque fournisseur, l'attente d'association BetaSeries et les modifications encore envoyées directement ; vérifié par leur passage sur le code actuel
- [ ] 5.2 Porter les 22 tests sans dépôt, puis rendre dépôt et ordonnanceur obligatoires et retirer le code devenu inutile ; vérifié par l'absence de `repository?` et de `repository = null` dans le suivi
- [ ] 5.3 `TrackingGraph`, utilisé par l'application et par WorkManager ; vérifié par un test du travail en arrière-plan qui reçoit les mêmes objets
- [ ] 5.4 Découper Trakt, puis BetaSeries, chacun dans sa PR ; vérifié par `TraktProtocolTest`, `BetaSeriesApiTest` et `BetaSeriesReserveTest` inchangés
- [ ] 5.5 Remplacer les blocs d'annulation du suivi par `attempt` selon la décision 2 ; vérifié par un test du délai global de l'enrichissement et de l'envoi qui ne marque aucun élément restant en erreur
- [ ] 5.6 `TrackingUiActions`, `EpisodeListController`, QR code encodé hors du thread principal, état publié une seule fois ; vérifié par un test qui compte les états publiés après une écriture
- [ ] 5.7 Garder le résultat d'une identification quand l'écriture du cache d'identités échoue ; vérifié par un test avec un dossier de cache non inscriptible
- [ ] 5.8 Sur la TV, compte de test : marquer un épisode en ligne puis hors ligne, annuler, redémarrer, se déconnecter ; vérifié par un résultat par étape, sans titre ni compte

## 6. Accueil par défaut et préférences

- [ ] 6.1 Découper `DefaultLauncherController` ; vérifié par `DefaultLauncherControllerTest` et `DefaultLauncherTsuyuTest` inchangés, ordre des états compris
- [ ] 6.2 Découper `LauncherPrefs` ; vérifié par les tests croisés avec l'encodeur de la v0.6.1
- [ ] 6.3 Sur la TV : configurer, désactiver, restaurer et réparer l'accueil, avec Tsuyu puis par l'ADB local ; vérifié par un résultat par parcours

## 7. Mise à jour et téléchargements

- [ ] 7.1 Extraire la base commune des deux installateurs et le choix de l'APK d'une release ; vérifié par les tests des deux installateurs inchangés
- [ ] 7.2 Séparer vérification et installation dans `UpdateRepository` ; vérifié par `UpdateRepositoryTest` inchangé
- [ ] 7.3 Avec une version candidate signée par la CI, mettre à jour la version publiée depuis l'application et installer Tsuyu depuis SygixOs ; vérifié sur la TV

## 8. Images d'applications par paquet

- [ ] 8.1 Remplacer le compteur global par une version par paquet selon la décision 9 ; vérifié par un test où un paquet modifié ne recompose que sa tuile, et par « tout invalider » conservé
- [ ] 8.2 Sur la TV, installer, mettre à jour et supprimer une application, l'accueil affiché ; vérifié par des images justes et aucune saccade visible

## 9. Accueil et héro

- [ ] 9.1 Fixer par des tests l'ordre des touches, le focus, la rotation et le secours du héro ; vérifié par leur passage sur le code actuel
- [ ] 9.2 `HeroStage` : fichiers séparés, puis `HeroRotation` ; vérifié par les tests du héro inchangés et des tests JUnit de rotation
- [ ] 9.3 `HomeScreen` : fichiers séparés, puis `HomeNavigation` et `HomeActions` ; vérifié par le test Compose `HomeNavigationTest` inchangé et des tests JUnit, sous un autre nom, de chaque touche dans chaque zone
- [ ] 9.4 `HomeViewModel` : validation des images et flux du héro extraits ; vérifié par `HomeRefreshTest`, `StartupValidationTest` et `HomeViewModelStartupTest` inchangés
- [ ] 9.5 Sur la TV en `assembleRelease` : démarrage à froid, retour par Home, défilement rapide, rotation du héro avec vidéo, menus ; vérifié par une comparaison avec la version publiée

## 10. Audit des tests

- [ ] 10.1 Pour chaque règle métier, introduire une erreur à la main et vérifier qu'un test échoue ; vérifié par la liste des mutations, dont celles restées invisibles et le test ajouté
- [ ] 10.2 Retirer les tests qui recopient une constante ou doublent un autre ; vérifié par les mutations de 10.1 toujours détectées

## 11. Intégration

- [ ] 11.1 Mettre à jour les conventions de `AGENTS.md` et `config.yaml` : graphe, `attempt`, sections de réglages, `compileSdk` ; vérifié à la relecture du diff
- [ ] 11.2 `openspec validate --all --strict` et `openspec-verify-change` passent ; vérifié par leur résultat dans la PR

## Workflow follow-up

- Archiver le change après le dernier merge et la validation sur la TV (`openspec archive code-refactor`).

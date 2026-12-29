# Tasks

La TV et sa télécommande ne sont pas disponibles pendant le développement : les faits viennent de `design.md`, les essais se font sur l'émulateur Android TV 14 avec des touches injectées par `uinput`, puis la version candidate est essayée par des utilisateurs.

## 1. Vérifications sans la TV

- [x] 1.1 Lire la table `global_keys` et l'état des applications citées depuis une app ordinaire ; vérifié sur l'émulateur Android TV 14 (résultat dans `design.md`)
- [x] 1.2 Relever les touches qui atteignent ou non un service d'accessibilité et l'effet sur le volume maintenu ; vérifié sur l'émulateur, avec et sans service (mesures dans `design.md`)
- [x] 1.3 Relever les codes des touches par marque, dont TCL et Thomson, y compris ceux dont le sens change d'une marque à l'autre ; vérifié par le tableau de `design.md`
- [x] 1.4 Lancer depuis un service, une vidéo d'une autre application au premier plan, chaque action de la décision 8 et le panneau des sources sur l'émulateur, entrées HDMI exceptées (Android réserve leur simulation au système) ; vérifié par un résultat par action, l'application visible derrière le panneau, et le retrait des specs et du design des actions qui échouent

## 2. Maquette

- [x] 2.1 Dessiner dans Penpot, avec les composants, styles et espacements du design system de la maquette : la catégorie (liste, touches signalées, chargement, service non activé, aucune touche, erreur), le panneau d'une touche, une liste de cibles, « Ajouter une touche » et chacun de ses messages, « Rétablir toutes les touches », « Choix de la source » (liste, chargement, vide, échec, refus) ; vérifié par un export de chaque écran
- [x] 2.2 Faire valider la maquette par le propriétaire ; vérifié par son accord écrit dans la PR, avant les groupes 5 et 6

## 3. Règles et stockage (après le groupe 3 de `code-refactor`)

- [x] 3.1 `RemoteKey`, `RemoteAction` et `RemoteKeyFilter`, Home comprise, à la place de `HomeKeyFilter` ; vérifié par les cas de « décision du filtre » (`ui-testing`) et les tests existants de Home aux assertions inchangées
- [x] 3.2 `RemoteButtonStore` sur son fichier DataStore ; vérifié par les tests de « choix conservés », avec une valeur inconnue et un fichier endommagé
- [x] 3.3 `FirmwareKeyTable`, `KnownKeys` et `OriginResolver` ; vérifié par les tests de « résolution de la fonction d'origine » pour TCL, Thomson, une marque inconnue et l'émulateur, et par ceux de « autre application de touches » et d'une fonction d'origine choisie
- [x] 3.4 `RemoteButtons`, qui publie les décisions prêtes ; vérifié par les tests de « cible absente puis revenue » et un test prouvant qu'un paquet modifié ne recalcule que ses touches
- [x] 3.5 `KeyFiltering` ; vérifié par les tests de « suspension du filtrage »

## 4. Service, actions et sources

- [x] 4.1 Brancher `HomeAccessibilityService` sur `RemoteKeyFilter` et `KeyFiltering` sans changer le nom du service, et mettre à jour son libellé et sa description dans les cinq langues ; vérifié par le test « identité du service » et, sur l'émulateur, par le tableau de volume de `design.md` retrouvé
- [x] 4.2 `RemoteActionRunner` et la liste des fonctions disponibles ; vérifié par un test par action et par un échec d'ouverture qui affiche le message
- [x] 4.3 `TvSources` ; vérifié par les données de « panneau des sources » (`ui-testing`)
- [x] 4.4 Ouverture directe d'un écran de SygixOs et reprise de la lecture ; vérifié par « écrans de SygixOs et reprise de la lecture » (`ui-testing`)
- [x] 4.5 `KeyCapture` ; vérifié par un test par résultat de la décision 10
- [x] 4.6 `OtherKeyApps` et ses changements en direct ; vérifié par « autre application de touches » (`ui-testing`) et, sur l'émulateur, par une seconde app qui filtre les touches, activée puis retirée
- [x] 4.7 Aide des touches, seul service Tsuyu de la télécommande : lecture des périphériques, règle pure du maintien de Volume, liaison partagée avec `PrivilegedOpsService` et état ; vérifié par « aide des touches » (`ui-testing`) et, sur l'émulateur, par le tableau de `design.md` retrouvé, mémoire et repos mesurés
- [x] 4.8 `KeyThread` et `HomeAccessibilityService.getMainExecutor()` : réponses hors du thread de l'interface, `RemoteKeys` et `KeyCapture` sur ce seul thread, fermeture avec le graphe ; vérifié par « réponse pendant que l'interface est figée » (`ui-testing`) et, sur l'émulateur en `assembleRelease`, par Bas, une touche réglée puis Home pressés pendant que l'interface est figée

## 5. Réglages (après 2.2 et le groupe 4 de `code-refactor`)

- [x] 5.1 Section « Télécommande » avec `RemoteViewModel` et ses états ; vérifié par « états et navigation de la catégorie » à la taille `fr-w960dp-h540dp-xhdpi`
- [x] 5.2 Panneau d'une touche, listes de cibles, « Retirer de la liste » et « Rétablir toutes les touches » ; vérifié par « choix et ajout d'une touche »
- [x] 5.3 Panneau « Ajouter une touche » dans sa propre fenêtre, avec les messages des touches non réglables ; vérifié par le même scénario et par un test de Gauche et Retour
- [x] 5.4 Textes et noms des touches dans les cinq langues, relus ; vérifié par `TranslationCatalogTest` et un rendu de chaque écran dans chaque langue, sans texte coupé, comparé à la maquette

## 6. Choix de la source (après 2.2)

- [x] 6.1 `SourcesActivity` et son panneau ; vérifié par « panneau des sources » à la même taille et par un rendu comparé à la maquette

## 7. Accueil Google TV désactivé

- [x] 7.1 Opération « activer le service » et ses trois appels selon la décision 12, retrait au rétablissement, voie « Par autorisations » et textes du dialogue et de « Détails » ; vérifié par « activation du service » (`ui-testing`) et les tests existants du contrôleur aux assertions inchangées
- [x] 7.2 Une seule écriture du service, après la levée des paramètres restreints, levés aussi avant l'activation à la main ; « Télécommande » en quatre situations, activation réussie seulement une fois le service connecté, nouvel essai par Tsuyu ; vérifié par « activation du service » et « états et navigation de la catégorie » (`ui-testing`)
- [x] 7.3 « Par autorisations » : ligne Home qui renvoie vers la configuration automatique après un essai sans effet ou quand la TV bloque le service, en cinq langues ; vérifié par « activation du service » (`ui-testing`)
- [x] 7.4 Service retiré par Android pendant une mise à jour depuis un fichier : remis par la réparation automatique, jamais s'il a été désactivé par l'utilisateur ; vérifié par « service retiré par Android ou par l'utilisateur » (`ui-testing`)
- [x] 7.5 Sur l'émulateur : mise à jour depuis un fichier avec le service activé puis désactivé, Tsuyu « Actif » ; vérifié par la liste des services relue après l'ouverture de SygixOs
- [x] 7.6 Tsuyu arrêté pendant une opération : « Arrêté » et son guide, jamais « Indisponible sur cette TV » ; vérifié par « Tsuyu arrêté pendant la connexion » et « états de Tsuyu dans le panneau » (`ui-testing`)

## 8. Documentation, version candidate et validation

- [x] 8.1 README : fonction livrée, touches que la TV garde pour elle, besoin de Tsuyu, conflit avec une autre application de remappage ; AGENTS.md et `config.yaml` : P10 ; vérifié à la relecture du diff
- [x] 8.2 `openspec validate --all --strict`, `openspec-verify-change` et `./gradlew test` passent ; vérifié par leur résultat dans la PR
- [x] 8.3 Sur l'émulateur en `assembleRelease`, accueil d'origine actif puis désactivé : touches non réglées, remappées par défaut, réglées, panneau des sources sans entrée, volume maintenu, manette simulée, seconde application de touches, redémarrage, installation par-dessus la v0.6.1 reconstruite avec la même clé d'essai ; vérifié par un résultat par point dans la PR
- [x] 8.4 Publier une version candidate après accord du propriétaire, avec la liste des boutons à essayer par marque et les codes à signaler, Thomson en premier ; vérifié par la page de la version
- [ ] 8.5 Sur la TV de référence, avec la version candidate : mise à jour depuis l'application, bouton Netflix non réglé puis réglé, Réglages, Guide, Source et ouverture d'une entrée HDMI, Chaîne, volume maintenu, les mêmes touches avec l'application de remappage déjà installée, redémarrage, saisie d'un code dans une autre application ; vérifié par le retour du propriétaire, avant la version stable

## Workflow follow-up

- Archiver le change après la version stable et la validation sur la TV (`openspec archive remote-button-mapping`).

# Proposal

## Why
Fonction après fonction, le code s'est éloigné de sa structure de départ : objets construits hors du graphe de l'application, réglages recâblés à la main dans chaque volet, contrôleur d'accueil de 540 lignes, mode de suivi « en mémoire » que seuls les tests utilisent, tests qui attendent de vrais threads. Le remappage de la télécommande ajoute une catégorie de réglages et étend le service d'accessibilité : assainir d'abord ces deux endroits évite d'y ajouter une copie de plus. Les principes sont ceux du refactor de Tsuyu, livré en 0.9.0.

## What Changes
Aucun comportement visible, texte, donnée enregistrée ni format d'échange ne change, hors les défauts du groupe 2. Chaque groupe est livrable seul.

**Lot 1, avant `remote-button-mapping` :**
- **1. Tests et CI fiables et plus courts** : plus aucun test instable, dispatchers injectés dans le suivi, CI de Tsuyu reprise (périmètre, tests et release en parallèle, délai borné, rapports en cas d'échec, plus de téléchargement au moment des tests), `compileSdk` 37.1 que Compose exige désormais.
- **2. Défauts trouvés pendant l'audit** : six corrections, chacune dans son commit `fix:` avec un test qui échoue avant.
- **3. Socle commun** : un seul graphe, une seule aide `attempt`, une seule fabrique de ViewModel, contrats d'accès privilégié dans `domain`, événement par paquet modifié, identités enregistrées verrouillées par un test.
- **4. Réglages** : une section par catégorie, lignes de choix, menus et dialogues communs, une seule aide de focus.

**Lot 2, après, dans l'ordre de `design.md` :**
- **5. Suivi** : mode en mémoire supprimé, graphe du suivi unique, fournisseurs découpés par rôle.
- **6. Accueil par défaut et préférences** : contrôleur découpé par parcours, `LauncherPrefs` découpé par sujet sur le même fichier.
- **7. Mise à jour et téléchargements** : base commune des deux installateurs.
- **8. Images d'applications par paquet** : un paquet modifié ne rafraîchit que ses tuiles, plus toute la grille.
- **9. Accueil et héro** : `HeroStage`, `HomeScreen` et `HomeViewModel` découpés, navigation testable sans Compose.
- **10. Audit des tests** par mutations manuelles, en dernier.

## Capabilities

### New Capabilities
Aucune.

### Modified Capabilities
Aucune : `skip_specs: true`. Toutes les exigences de `launcher-shell`, `settings`, `up-next`, `watch-tracking`, `self-update`, `tsuyu-access` et `ui-testing` restent valables mot pour mot. Le groupe 1 rend vraie une exigence existante, « Couverture du fournisseur de suivi », qui interdit déjà temps et threads réels. Les corrections du groupe 2 rétablissent des règles existantes : erreur affichée, délai borné, jamais de crash.

Dépendances : aucune. `remote-button-mapping` attend le groupe 3 pour ses règles et son service, et le groupe 4 pour son interface.

## Non-goals
- Nouvelle fonction, nouveau texte ou nouvelle apparence. L'écart avec la maquette reste au point 18 du backlog.
- Réécriture avec `androidx.tv` Material, `focusRestorer`, une bibliothèque de navigation ou d'injection : gain non démontré, réglages mesurés sur la TV perdus.
- Découpage en modules Gradle.
- `kotlinx.serialization` : les trois usages restants de `org.json` côté application sont petits, et les réponses des services de suivi ont des champs aux types variables.
- Tout ce que `design.md` classe « À ne pas toucher », dont le pipeline d'images et le renouvellement des sessions.
- Mises à jour de dépendances : elles restent dans les PR Dependabot.
- Fichier de préférences endommagé, et écriture refusée d'un réglage, d'une épingle ou d'un ordre : repartir des valeurs par défaut efface l'ordre et l'écran d'accueil précédent, et signaler l'échec demande un message. Ce sont des comportements nouveaux, qui demandent leur propre change avec ses specs, comme dans Tsuyu.
- Passage du client HTTP des mises à jour à OkHttp : 88 lignes validées sur la TV, sur le chemin de mise à jour ; le gain ne vaut pas le risque.

## Questions ouvertes
Aucune.

## Impact
- Code : graphe de l'application, ViewModels, réglages, accueil, contrôleur de configuration, suivi, installateurs, tests.
- CI : `test.yml`, `release.yml`, `codeql.yml` et leurs scripts ; le contrôle obligatoire garde son nom, `test`.
- Données installées : aucune migration. Mêmes fichiers DataStore, mêmes clés, même schéma Room, mêmes noms de composants.

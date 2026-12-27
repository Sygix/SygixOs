# Spec Delta

## ADDED Requirements

### Requirement: Sélecteurs de la télécommande
La catégorie « Télécommande » et ses panneaux SHALL exposer des testTags stables, sans dépendre du texte affiché. Les tests SHALL utiliser des touches et des applications fictives.

#### Scenario: sélection par tag
- **WHEN** un test cible la catégorie, ses lignes ou ses panneaux
- **THEN** il utilise settings-category-REMOTE, remote-settings, remote-enable, remote-add, remote-loading, remote-empty, remote-error, remote-error-retry, remote-reset, remote-reset-dialog, remote-reset-cancel, remote-reset-accept, remote-paused, remote-other-app, remote-capture, remote-capture-message, remote-capture-retry, remote-capture-close, remote-action-panel, remote-action-origin, remote-action-app, remote-action-screen, remote-action-resume, remote-action-tv, remote-action-none, remote-action-forget, remote-action-list, remote-key-code, remote-reserved, source-panel, source-loading, source-empty, source-retry, source-close, source-error et les formes `remote-key-<id>`, `remote-target-<valeur>` et `source-input-<rang>`

### Requirement: Couverture de la télécommande
Les règles des touches SHALL être testées en JUnit sans Android réel, et la catégorie en Compose à la taille d'une TV, avec des doubles pour le service, la table du firmware, les applications, les entrées de la TV et le stockage, sans attente réelle.

#### Scenario: décision du filtre
- **WHEN** le test transmet au filtre des séquences appui, répétitions, relâchement, normales et annulées, pour une touche non réglée, réglée, remappée par défaut, laissée à sa fonction d'origine par choix, sans effet, de navigation, inconnue, sans code distinctif, et de deux boutons au même code Android, service connecté puis non connecté
- **THEN** seules les touches réglées ou remappées et Home sont consommées, chaque séquence consommée l'est en entier, l'action part une seule fois au relâchement non annulé, un choix modifié entre l'appui et le relâchement ne laisse aucun relâchement orphelin, et un appui reçu au-delà du délai d'Android n'est ni consommé ni suivi d'une action

#### Scenario: résolution de la fonction d'origine
- **WHEN** le double fournit des tables de TV TCL et Thomson et celle de l'émulateur Android TV, l'accueil d'origine actif puis désactivé, le panneau de sources du constructeur présent puis absent, un relais actif, une application désactivée, absente et introuvable, et une table illisible
- **THEN** chaque touche est d'origine, remappée ou sans effet comme attendu pour chaque marque, aucune n'est remappée quand l'accueil d'origine est actif, et un code propre à une marque n'est pas remappé sur une autre

#### Scenario: autre application de touches
- **WHEN** le double active, retire puis réactive le service d'une autre application qui filtre les touches, puis celui d'une application du système et celui d'une application qui ne les filtre pas, l'accueil d'origine étant désactivé
- **THEN** remappage par défaut, touches réglées, messages et lignes suivent « Autre application de touches » de `remote-buttons`, et aucun appui ne lance deux actions de SygixOs

#### Scenario: touche remappée par défaut affichée
- **WHEN** le test affiche la catégorie et le panneau d'une touche remappée par défaut puis d'une touche réglée sur la même action, choisit « Fonction d'origine » pour la première, puis rétablit toutes les touches
- **THEN** les deux lignes et les deux panneaux ont les mêmes textes et la même coche, la touche est laissée au système après le choix, et son action revient après le rétablissement

#### Scenario: réponse pendant que l'interface est figée
- **WHEN** le test connecte le service, n'exécute plus rien sur le thread de l'interface, envoie une touche non réglée, une touche réglée et Home, puis une rafale d'appuis pendant que les réglages changent, et arrête le service avant que l'interface reprenne
- **THEN** chaque réponse part sans le thread de l'interface, chaque relâchement a la même réponse que son appui, et le service reste déconnecté quand l'interface reprend

#### Scenario: suspension du filtrage
- **WHEN** le test connecte puis perd l'aide des touches, connecte une manette, touche relâchée puis enfoncée, déconnecte la manette, présente une télécommande qui déclare un joystick, vide la liste des touches à traiter, ouvre l'ajout d'une touche et rend l'écran d'accueil effectif, non effectif puis inconnu
- **THEN** le filtrage suit « Volume maintenu et manettes préservés » de `remote-buttons`, et un appui commencé avant la suspension se termine avec une seule action

#### Scenario: aide des touches
- **WHEN** le test transmet à l'aide un appui court, un maintien, une télécommande qui répète elle-même, des appuis rapides, une télécommande débranchée pendant un maintien, un filtrage arrêté, une fin de connexion et une TV qui refuse le réglage du volume, avec une horloge contrôlée
- **THEN** crans et rythme suivent « Aide des touches par Tsuyu » de `tsuyu-access`, aucun cran n'est compté deux fois, aucun défilement ne survit au relâchement, et aucune autre touche n'est lue

#### Scenario: panneau des sources
- **WHEN** le test fournit des ports HDMI avec et sans appareil, une entrée masquée, une entrée nommée par l'utilisateur, aucune entrée, une lecture en échec et trop longue, une ouverture refusée, une entrée retirée pendant l'affichage, puis presse Home et la touche d'ouverture
- **THEN** lignes, ordre, noms, focus, Retour et messages suivent « Choix de la source » de `remote-buttons`

#### Scenario: écrans de SygixOs et reprise de la lecture
- **WHEN** le test demande chaque écran et la reprise de la lecture, SygixOs jamais lancé, en démarrage, en arrière-plan, réglages ouverts et menu ouvert, À suivre remplie, vide, désactivée et lente, puis recrée l'activité
- **THEN** écran, focus et surcouches fermées suivent « Actions proposées » de `remote-buttons`, et chaque demande s'exécute une seule fois

#### Scenario: activation du service
- **WHEN** le test désactive l'accueil d'origine, ouvre SygixOs après une mise à jour avec l'accueil déjà désactivé, active le service par Tsuyu avec succès, en échec, sans connexion et avec une connexion tardive, ouvre son activation à la main avec et sans Tsuyu, en revient sans l'avoir activé, le désactive hors de SygixOs, puis rétablit l'accueil avec et sans touche réglée
- **THEN** activations, retrait, « Détails des modifications », voie « Par autorisations » et états de « Télécommande » suivent `remote-buttons`, `launcher-shell` et `settings`, et le service désactivé par l'utilisateur n'est jamais réactivé

#### Scenario: service retiré par Android ou par l'utilisateur
- **WHEN** le double retire le service pendant une mise à jour depuis un fichier, avec et sans Tsuyu, avec succès et en échec, puis le désactive comme l'utilisateur, avec et sans Tsuyu, avant et après une mise à jour, paramètres restreints refusés, permis ou par défaut, puis rend une sauvegarde à une nouvelle installation
- **THEN** le service retiré par Android est remis au plus une fois par démarrage et par version installée, celui que l'utilisateur a désactivé n'est jamais réactivé, une sauvegarde n'active rien, et un service présent ne coûte aucune opération privilégiée, selon « Réparation automatique » et « Limites de la réparation automatique » (`tsuyu-access`)

#### Scenario: cible absente puis revenue
- **WHEN** l'application choisie disparaît puis revient
- **THEN** la touche suit sa fonction d'origine, la ligne affiche « Application absente », puis le choix s'applique de nouveau sans nouvelle écriture

#### Scenario: choix conservés
- **WHEN** le test écrit des choix, dont un illisible, recrée le stockage, rétablit toutes les touches, puis remplace le fichier par un contenu endommagé
- **THEN** les choix lisibles sont restitués, l'illisible est ignoré, le rétablissement efface les choix en gardant les touches ajoutées, et le fichier endommagé repart vide et accepte un nouveau choix

#### Scenario: états et navigation de la catégorie
- **WHEN** le test affiche la catégorie en chargement, sans touche, en erreur, en pause, sans Tsuyu dans chacun de ses états, touches à activer, en attente et en échec, TV non compatible et liste affichée, et la parcourt au D-pad
- **THEN** chaque état montre ses lignes, le focus initial, les bords, Gauche, Retour et la disparition de la ligne focalisée suivent « Catégorie « Télécommande » » de `settings`

#### Scenario: choix et ajout d'une touche
- **WHEN** le test choisit chaque type d'action, revient en arrière dans une liste, ajoute une touche par appui, presse une touche de navigation, de volume et sans code distinctif, presse Home, laisse passer le délai, perd le premier plan sans touche reçue et met l'activité en arrière-plan pendant l'attente
- **THEN** le choix enregistré, le focus rendu et les messages suivent « Choix de l'action d'une touche » de `settings` et « Ajout d'une touche par appui » de `remote-buttons`

#### Scenario: identité du service
- **WHEN** le test compare le nom du service déclaré dans le manifeste, sa classe et le nom utilisé pour l'activer
- **THEN** ils sont identiques à ceux de la version 0.6.1, pour que le service déjà activé le reste après la mise à jour

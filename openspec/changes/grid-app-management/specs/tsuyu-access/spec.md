# Spec Delta

## MODIFIED Requirements

### Requirement: Téléchargement vérifié de Tsuyu
OK sur « Installer Tsuyu » SHALL relire la release éligible puis télécharger l'APK de Tsuyu comme « Téléchargement vérifié » (`self-update`) : mêmes délais, progression et nettoyage. Le fichier SHALL n'être installé que si sa taille et son empreinte SHA-256 égalent celles publiées, si son paquet est `fr.sygix.tsuyu` et si ses certificats de signature sont identiques à ceux de SygixOs installé. Un fichier refusé SHALL être supprimé sans rien installer.

#### Scenario: progression
- **WHEN** le téléchargement est en cours
- **THEN** la ligne « Tsuyu » affiche « Téléchargement… » suivi du pourcentage, puis « Vérification… », chacun avec l'arc d'« État de ligne » (`launcher-shell`) ; les boutons sont masqués et l'aide devient « Retour : annuler »

#### Scenario: signature différente
- **WHEN** le fichier téléchargé a la bonne empreinte mais des certificats de signature différents de ceux de SygixOs
- **THEN** le fichier est supprimé, rien n'est installé et l'écran 9.6 affiche l'encadré « Le fichier de Tsuyu n'est pas valide »

#### Scenario: annulation
- **WHEN** l'utilisateur presse Retour pendant le téléchargement
- **THEN** le téléchargement s'arrête, le fichier temporaire est supprimé, rien n'est installé et l'écran 9.4 revient avec « Installer Tsuyu » focalisé

### Requirement: Installation de Tsuyu par le système
Un fichier vérifié SHALL être installé par une session d'installation du système, selon « Installation de la mise à jour » (`self-update`) : contenu vérifié, empreinte recalculée à la copie, écran système seulement au premier plan, autres sessions ignorées. La ligne « Tsuyu » SHALL afficher « Installation… ». Installé, le parcours SHALL passer à « Démarrer Tsuyu ». SygixOs SHALL n'installer Tsuyu qu'après un appui sur « Installer Tsuyu » ou « Mettre à jour Tsuyu ».

#### Scenario: sources inconnues puis installation
- **WHEN** Android demande d'autoriser SygixOs à installer des applications, que l'utilisateur l'autorise puis choisit « Installer »
- **THEN** Tsuyu est installé, la ligne « Tsuyu » passe à « Installé » avec la coche d'« État de ligne » (`launcher-shell`), puis l'écran « Démarrer Tsuyu » (9.7) s'affiche

#### Scenario: installation refusée
- **WHEN** l'utilisateur refuse l'installation, ou revient sans qu'Android ait rendu de statut
- **THEN** la session est abandonnée et l'écran 9.6 affiche l'encadré « Tsuyu n'a pas été installé »

#### Scenario: autorisation donnée pendant l'installation
- **WHEN** SygixOs n'était pas autorisé à installer des applications, que l'utilisateur l'autorise depuis l'écran d'Android et qu'Android annule alors la session, comme le fait Android TV
- **THEN** aucun échec n'est affiché, la ligne « Tsuyu » reste « Installation… » et SygixOs relance une seule fois l'installation dès son retour au premier plan, ce qui affiche directement la confirmation d'Android

#### Scenario: autorisation d'installation déjà donnée
- **WHEN** SygixOs a déjà été autorisé à installer des applications, par exemple pour sa propre mise à jour
- **THEN** seule la confirmation d'installation d'Android s'affiche

### Requirement: États de Tsuyu
L'état de Tsuyu SHALL être relu à chaque retour au premier plan et à l'ouverture du parcours ou du panneau, sans valeur conservée d'avant la sortie. Les états sont, dans cet ordre de priorité :
- « Indisponible sur cette TV » : Tsuyu absent ou à mettre à jour, et pas de port ADB réseau (`launcher-shell`) ;
- « À installer » : Tsuyu absent ;
- « À mettre à jour » ;
- « Arrêté » : l'API ne répond pas ;
- « À autoriser » ;
- « Actif », avec la coche d'« État de ligne » (`launcher-shell`).

#### Scenario: Tsuyu démarré pendant que SygixOs est affiché
- **WHEN** Tsuyu commence à répondre alors que SygixOs est au premier plan
- **THEN** son état est relu aussitôt, sans attendre un retour au premier plan

#### Scenario: Tsuyu désactivé par la TV
- **WHEN** le débogage a été désactivé ou la TV a redémarré sans que Tsuyu redémarre
- **THEN** au retour au premier plan, la ligne « Tsuyu » est « Arrêté », la configuration automatique utilise l'ADB intégré si elle est relancée, et aucune erreur n'est affichée hors du panneau

#### Scenario: Tsuyu arrêté pendant une opération
- **WHEN** Tsuyu s'arrête pendant que SygixOs s'y connecte, que le port ADB réseau soit joignable ou non
- **THEN** l'opération échoue, puis la ligne « Tsuyu » est « Arrêté » et « Télécommande » propose « Démarrer Tsuyu », jamais « Indisponible sur cette TV » ; cette ligne guide l'utilisateur vers l'application Tsuyu, que SygixOs ne lance pas de lui-même

#### Scenario: Tsuyu actif qui ne répond pas
- **WHEN** Tsuyu est « Actif » mais que la connexion n'aboutit pas dans le délai, pendant une configuration
- **THEN** rien n'est modifié ; la première page ou le panneau d'où elle est partie affiche « Configuration interrompue », jusqu'à l'essai suivant ou la réouverture

#### Scenario: autorisation retirée dans Tsuyu
- **WHEN** l'utilisateur retire l'accès de SygixOs dans Tsuyu
- **THEN** au retour au premier plan, la ligne « Tsuyu » est « À autoriser » et la réparation automatique ne s'exécute plus

#### Scenario: Tsuyu désinstallé
- **WHEN** Tsuyu est désinstallé
- **THEN** la ligne « Tsuyu » est « À installer » si une release éligible est connue, absente sinon, et SygixOs reste utilisable sans crash

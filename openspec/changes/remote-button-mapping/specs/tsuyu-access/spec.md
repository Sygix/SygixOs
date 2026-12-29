# Spec Delta

## ADDED Requirements

### Requirement: Aide des touches par Tsuyu
Tsuyu étant « Actif », tant qu'une touche a une action ou est « Sans effet » (`remote-buttons`), ou que Home dépend du service d'accessibilité, SygixOs SHALL garder par Tsuyu un seul service pour les touches, distinct de celui des opérations. Ce service SHALL garder à Volume maintenu son défilement normal. Il ne SHALL regarder que les touches utiles à sa fonction, Volume + et −, n'enregistrer aucun appui et n'accepter aucune commande.

#### Scenario: maintien
- **WHEN** le service d'accessibilité filtre les touches et que l'utilisateur maintient Volume + ou −
- **THEN** le volume défile avec le délai, le rythme et l'affichage de la TV, jusqu'au relâchement ou à la limite

#### Scenario: télécommande qui répète elle-même
- **WHEN** la télécommande envoie ses propres répétitions, ou qu'aucun service ne filtre les touches
- **THEN** l'aide n'ajoute aucun cran

#### Scenario: télécommande reconnectée
- **WHEN** la télécommande se déconnecte, même pendant un maintien, puis revient
- **THEN** le défilement s'arrête à la déconnexion, et l'aide la reconnaît de nouveau sans action de l'utilisateur

#### Scenario: redémarrage de la TV
- **WHEN** la TV redémarre et que Tsuyu redevient « Actif »
- **THEN** l'aide est relancée sans ouvrir SygixOs, dès que son service d'accessibilité est connecté

#### Scenario: plus rien à traiter
- **WHEN** plus aucune touche n'a d'action ni n'est « Sans effet » et que Home ne dépend pas du service, ou que SygixOs s'arrête
- **THEN** l'aide s'arrête et aucun processus ne reste ouvert par Tsuyu

#### Scenario: accès perdu
- **WHEN** Tsuyu s'arrête ou retire l'autorisation de SygixOs
- **THEN** « aide des touches perdue » de `remote-buttons` s'applique

#### Scenario: TV qui refuse
- **WHEN** l'aide ne peut pas lire les périphériques d'entrée ou régler le volume
- **THEN** elle s'arrête et se déclare indisponible, sans nouvelle tentative avant le prochain démarrage de l'aide

#### Scenario: erreur passagère de l'aide
- **WHEN** l'aide s'arrête sur une erreur alors qu'elle fonctionnait
- **THEN** elle est relancée une fois ; une seconde erreur la déclare indisponible jusqu'à son prochain démarrage

## MODIFIED Requirements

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

### Requirement: Réparation automatique
Avec Tsuyu « Actif », SygixOs SHALL, au retour au premier plan et sans rien afficher, réparer ce que la TV a défait : le service « Bloqué » (activé mais non connecté), retiré puis remis ; le service qu'Android a retiré, remis après la levée des paramètres restreints ; l'autorisation de démarrage du constructeur, relue et réaccordée quand le service est « Bloqué » ou que l'ouverture à l'allumage n'a pas été observée à ce démarrage. Les autres services SHALL être gardés.

#### Scenario: service bloqué après un redémarrage
- **WHEN** après un redémarrage, le service de la touche Home posé par SygixOs est activé mais non connecté au terme de l'attente bornée, et que Tsuyu est actif
- **THEN** SygixOs relit et réaccorde au besoin l'autorisation de démarrage du constructeur, retire puis remet son service sans retirer les autres, relit la connexion, et la ligne « Touche Home » affiche « Fait » si le service est connecté

#### Scenario: service retiré par une mise à jour
- **WHEN** SygixOs, mis à jour depuis un fichier, revient au premier plan, que le service qu'il avait vu activé avant la mise à jour n'est plus dans la liste et que Tsuyu lit un refus explicite des paramètres restreints
- **THEN** c'est Android qui a retiré le service : SygixOs lève les paramètres restreints, remet son service sans retirer les autres et enregistre la réparation ; les touches réglées remarchent sans action de l'utilisateur, et leurs choix n'ont pas changé

#### Scenario: service retiré sans Tsuyu
- **WHEN** Android a retiré le service pendant une mise à jour et que Tsuyu n'est pas « Actif »
- **THEN** rien n'est changé ni affiché ; la réparation a lieu au premier retour au premier plan avec Tsuyu « Actif »

#### Scenario: ouverture à l'allumage non observée
- **WHEN** l'option d'ouverture à l'allumage posée par SygixOs est activée, que l'ouverture n'a pas été observée à ce démarrage et que l'autorisation du constructeur relue n'est plus accordée
- **THEN** SygixOs la réaccorde, la relit et enregistre la réparation ; le démarrage suivant est évalué normalement

#### Scenario: rien à réparer
- **WHEN** aucun de ces symptômes n'est présent au retour au premier plan
- **THEN** aucune opération privilégiée n'est envoyée et le service de SygixOs n'est pas lancé par Tsuyu

### Requirement: Limites de la réparation automatique
La réparation SHALL ne viser que les réglages faits par SygixOs (« Détails des modifications », `launcher-shell`) et son service s'il l'a déjà vu activé. Elle SHALL ne jamais réactiver un service désactivé par l'utilisateur, ne jamais reposer la superposition ou l'option d'allumage, et ne jamais désactiver l'accueil d'origine. Chaque réglage SHALL être tenté au plus une fois par démarrage de la TV et par version installée. Une réparation réussie SHALL être enregistrée avec sa date.

#### Scenario: service désactivé par l'utilisateur
- **WHEN** le service n'est plus dans la liste au retour au premier plan et que SygixOs n'a pas été mis à jour depuis qu'il l'a vu activé, quel que soit l'état des paramètres restreints
- **THEN** c'est l'utilisateur qui l'a désactivé : SygixOs le retient sans rien demander à Tsuyu et ne le réactive jamais de lui-même, même après une mise à jour qui remet les paramètres restreints ; la ligne affiche « À faire »

#### Scenario: service absent après une mise à jour sans refus
- **WHEN** SygixOs a été mis à jour, que le service n'est plus dans la liste et que Tsuyu lit les paramètres restreints permis ou à leur valeur par défaut
- **THEN** le service compte comme désactivé par l'utilisateur et n'est jamais réactivé

#### Scenario: réglages restaurés sur une nouvelle installation
- **WHEN** SygixOs est désinstallé puis réinstallé, et qu'Android restaure ses réglages sauvegardés
- **THEN** ce n'est pas une mise à jour : un service vu activé dans l'ancienne installation ne compte plus et n'est pas remis

#### Scenario: service jamais vu activé
- **WHEN** SygixOs n'a gardé aucune trace de son service activé
- **THEN** il ne le remet pas ; tout service vu activé compte, même activé à la main

#### Scenario: réglages laissés par une version candidate 0.7.0
- **WHEN** SygixOs remplace une version candidate 0.7.0, qui ne gardait pas cette trace
- **THEN** seul le service qu'elle a activé par Tsuyu au remplacement de l'accueil d'origine, et qu'elle n'a pas vu absent depuis, compte comme vu activé

#### Scenario: une tentative par démarrage
- **WHEN** une réparation du service a eu lieu et que le service reste « Bloqué » ou absent au retour au premier plan suivant, dans le même démarrage et la même version
- **THEN** aucune nouvelle tentative n'a lieu avant le prochain démarrage de la TV ou la prochaine mise à jour, et « Télécommande » affiche son état habituel

#### Scenario: accueil Google TV réactivé
- **WHEN** l'accueil d'origine désactivé à la demande de l'utilisateur est de nouveau actif
- **THEN** aucune réparation n'a lieu ; l'état relu est affiché par le panneau « Launcher principal »

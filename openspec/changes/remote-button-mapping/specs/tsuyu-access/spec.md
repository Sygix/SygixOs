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

# Proposal

## Why

Juste après l'allumage, Android lance son service de programmes TV après SygixOs. La première lecture d'À suivre dépasse alors son délai de 2 secondes sur un appareil lent, et la rangée garde « Impossible de charger » jusqu'à un appui sur OK ou un changement de programmes.

## What Changes

- Quand une lecture locale échoue sans programme local à garder à l'écran, SygixOs la relance seul après 1, 2, 4, 8, 16 puis 32 secondes, tant que l'accueil est affiché, et remplace la carte d'erreur dès que les programmes sont lus.
- La carte et OK pour réessayer restent. Un accès refusé et un échec derrière des programmes affichés ne déclenchent pas ces nouvelles lectures.

## Capabilities

### New Capabilities

Aucune.

### Modified Capabilities

- `up-next` : « États de la rangée ».

## Impact

`UpNextController` et ses tests. Aucun texte, réglage, permission ou dépendance.

## Non-goals

- Allonger le délai de lecture : une lecture bloquée occuperait plus longtemps un des trois lecteurs partagés avec le héro.

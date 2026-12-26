# Spec Delta

## Purpose

Donner aux listes de SygixOs un même champ de recherche, où l'on écrit avec le clavier du système ou que l'on remplit à la voix sans l'ouvrir.

## ADDED Requirements

### Requirement: Champ de recherche
Le champ de recherche SHALL être un composant commun : une loupe, une indication de ce qui est cherché, puis le texte. Clavier fermé, il SHALL répondre à la télécommande comme une ligne : le focus n'ouvre rien, OK ouvre le clavier du système, toujours proposé, et les flèches déplacent le focus, jamais le curseur. Tout texte reçu SHALL être transmis aussitôt à la liste, de la même façon qu'il soit frappé, dicté au clavier ou dicté par « Dictée sans clavier ».

#### Scenario: repos et focus
- **WHEN** le champ est affiché sans focus, puis prend le focus
- **THEN** il montre sa loupe et son indication, ou son texte, sur un fond discret, puis en pilule claire à texte sombre selon « Page de réglages » de settings, scénario « focus d'une ligne » ; aucun clavier ne s'ouvre

#### Scenario: écrire au clavier
- **WHEN** l'utilisateur presse OK sur le champ, frappe des lettres, puis valide ou presse Retour, clavier ouvert
- **THEN** le clavier du système s'ouvre, le champ reste visible et chaque lettre met à jour la liste ; à la fin, seul le clavier se ferme, le texte est conservé et le champ a le focus

#### Scenario: navigation du champ
- **WHEN** une flèche est pressée sur le champ ou sur le bouton micro, clavier fermé, avec ou sans texte
- **THEN** droite passe du champ au bouton s'il existe et gauche en revient ; gauche depuis le champ suit l'écran qui le porte ; haut et bas atteignent l'élément focusable voisin, s'il y en a un ; droite depuis le bouton ne fait rien

#### Scenario: dicter avec le clavier de la TV
- **WHEN** le clavier du système est ouvert et que l'utilisateur dicte avec lui, par son bouton micro ou par celui de la télécommande si ce clavier le gère
- **THEN** le texte dicté met à jour la liste comme un texte frappé, même inséré d'un bloc, sans que SygixOs demande la permission du micro ; le clavier reste ouvert quand la liste change

#### Scenario: effacer la recherche
- **WHEN** Retour est pressé avec un texte, clavier fermé et sans dictée en cours, depuis le champ, le bouton micro ou la liste
- **THEN** le texte est effacé, la liste entière revient et le champ a le focus ; sans texte, Retour suit l'écran qui porte le champ

#### Scenario: retour au premier plan
- **WHEN** SygixOs passe en arrière-plan puis revient, l'écran qui porte le champ étant toujours ouvert
- **THEN** le texte et le focus sont conservés, clavier fermé et sans dictée

### Requirement: Recherche d'une application
Le panneau d'ajout (launcher-shell) et la catégorie « Applications » (settings) SHALL montrer le champ, avec l'indication « Rechercher une application », si leur liste compte au moins 8 apps à l'ouverture ; ce choix ne SHALL plus changer jusqu'à la fermeture. Le texte SHALL garder les apps dont le nom le contient, sans tenir compte des accents ni des majuscules, à chaque lettre reçue. Aucune autre liste ne SHALL avoir de champ.

#### Scenario: seuil d'affichage
- **WHEN** la liste s'ouvre avec 7 apps, puis avec 8, et que des apps y entrent ou en sortent ensuite
- **THEN** le champ est absent dans le premier cas et présent dans le second, jusqu'à la fermeture

#### Scenario: filtre
- **WHEN** « meteo » est écrit lettre par lettre, puis effacé
- **THEN** la liste se réduit à chaque lettre, « Météo » et « METEO » y restent dans leur ordre ; le texte effacé, toutes les apps reviennent

#### Scenario: aucun résultat
- **WHEN** aucun nom ne contient « agenda »
- **THEN** « Aucune application ne correspond à « agenda » » remplace les lignes ; le focus ne bouge pas, sauf si la ligne focusée vient de disparaître : le champ le prend

### Requirement: Dictée sans clavier
Un bouton micro focusable à droite du champ SHALL remplir celui-ci à la voix, sans clavier, avec le service de reconnaissance de la TV. Toute demande de dictée SHALL, quelle que soit sa source, donner le focus à ce bouton et suivre les scénarios ci-dessous. Une seule écoute SHALL exister à la fois, et sa fin, quelle qu'en soit la cause, SHALL libérer le micro. Sans service de reconnaissance, le bouton SHALL être absent et le champ rester utilisable au clavier.

#### Scenario: début de l'écoute
- **WHEN** une dictée est demandée, micro autorisé
- **THEN** le texte précédent est effacé, le bouton focusé montre qu'il écoute, et « Parlez maintenant… » s'affiche dans le champ dès que le service écoute, sans clavier

#### Scenario: texte écrit au fil de l'écoute
- **WHEN** le service rend des mots provisoires, puis son résultat final
- **THEN** chaque texte remplace le précédent dans le champ et met à jour la liste ; au résultat final, l'écoute s'arrête et le bouton garde le focus

#### Scenario: arrêt par l'utilisateur
- **WHEN** l'utilisateur presse de nouveau OK sur le bouton, presse Retour, ou déplace le focus pendant l'écoute
- **THEN** l'écoute s'arrête aussitôt et le texte déjà reconnu reste ; ce Retour n'efface pas la recherche et ne ferme rien d'autre

#### Scenario: arrêt sans action dans SygixOs
- **WHEN** pendant l'écoute, SygixOs passe en pause, la TV se met en veille, l'écran qui porte le champ se ferme, ou sa fenêtre perd le focus, par exemple parce que l'assistant de la TV s'ouvre par-dessus
- **THEN** l'écoute s'arrête aussitôt, sans message, le micro est rendu, et elle ne reprend pas d'elle-même

#### Scenario: écoute sans fin
- **WHEN** le service n'a pas terminé 10 secondes après la demande
- **THEN** SygixOs arrête l'écoute et garde le texte reconnu ; sans texte, le message de « rien entendu » s'affiche si le service écoutait, sinon celui de « service en échec »

#### Scenario: rien entendu
- **WHEN** le service termine l'écoute sans avoir reconnu aucun mot
- **THEN** le champ vide affiche « Rien entendu, réessayez » jusqu'à la touche suivante ; le bouton garde le focus et OK relance une écoute

#### Scenario: service en échec
- **WHEN** le service ne démarre pas, n'a pas de réseau ou répond par une erreur, sans aucun mot reconnu
- **THEN** le champ vide affiche « La dictée ne répond pas, utilisez le clavier » jusqu'à la touche suivante ; si des mots étaient déjà reconnus, ils restent et aucun message ne s'affiche

#### Scenario: aucun service de reconnaissance
- **WHEN** la TV n'a aucun service de reconnaissance vocale
- **THEN** le bouton micro est absent, le champ prend sa place et droite depuis le champ ne fait rien

#### Scenario: langue de la dictée
- **WHEN** l'interface est en français sur une TV réglée en français du Canada, puis en italien sur une TV réglée en anglais
- **THEN** la langue demandée au service est fr-CA, puis it-IT

#### Scenario: son des autres apps
- **WHEN** une écoute commence pendant qu'une app joue du son en arrière-plan, puis se termine
- **THEN** SygixOs demande à cette app de se taire pendant l'écoute, puis lui rend le son dès sa fin, quelle qu'en soit la cause

#### Scenario: lecteur d'écran
- **WHEN** un lecteur d'écran est actif et que le bouton micro prend le focus, puis écoute
- **THEN** il annonce « Dicter la recherche », puis l'état d'écoute et les messages du champ

### Requirement: Permission du micro et confidentialité
La permission du micro SHALL être demandée par une demande de dictée, jamais avant. Tout refus, choisi par l'utilisateur ou rendu par Android sans rien afficher, SHALL donner le même message, et le clavier SHALL rester utilisable. SygixOs ne SHALL garder ni le son, ni le texte dicté, ni en écrire dans ses journaux ; le README SHALL dire que la reconnaissance est faite par le service vocal de la TV.

#### Scenario: permission accordée
- **WHEN** une dictée est demandée sans la permission et que l'utilisateur l'accorde
- **THEN** l'écoute démarre au retour dans SygixOs, sans second appui, si le champ est toujours à l'écran

#### Scenario: permission refusée
- **WHEN** la permission est refusée, la première fois ou une suivante
- **THEN** « Micro non autorisé : voir les réglages de la TV » s'affiche dans le champ jusqu'à la touche suivante, le bouton micro a le focus, le texte de la recherche est inchangé et OK sur le champ ouvre toujours le clavier

#### Scenario: rien de conservé
- **WHEN** l'écran qui porte le champ est fermé après une dictée
- **THEN** ni le son ni le texte ne figurent dans les données ou les journaux de SygixOs, et le champ est vide à la prochaine ouverture

### Requirement: Touche de recherche de la télécommande
Quand la fenêtre qui a le focus montre un champ de recherche et son bouton micro, la touche de recherche reçue par SygixOs SHALL valoir une demande de dictée. Partout ailleurs, SygixOs ne SHALL pas la prendre. Une action choisie pour cette touche dans « Télécommande » SHALL passer avant. L'interface et le README ne SHALL promettre aucune touche de dictée : plusieurs TV gardent leur touche micro pour leur assistant.

#### Scenario: touche reçue
- **WHEN** la touche de recherche est pressée, même maintenue, pendant qu'une ligne de la liste a le focus, puis pressée de nouveau
- **THEN** le premier appui démarre une seule écoute, avec le focus sur le bouton micro, et le second l'arrête ; l'assistant de la TV ne s'ouvre pas

#### Scenario: touche laissée à la TV
- **WHEN** la touche est pressée sans service de reconnaissance, ou alors que la fenêtre qui a le focus ne montre pas de champ, même si un écran dessous en a un
- **THEN** elle garde la fonction que la TV lui donne

#### Scenario: touche remappée
- **WHEN** l'utilisateur a choisi une action pour cette touche selon « Action choisie appliquée partout » (remote-buttons)
- **THEN** cette action est faite et aucune écoute ne démarre, même champ de recherche à l'écran

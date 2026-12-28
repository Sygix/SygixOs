# Tasks

Huit PR, qui compilent chacune seules. Le groupe 1 ne fusionne aucun code. Le groupe 2 passe en premier ; les groupes 3 et 4 peuvent ensuite avancer en parallèle, le second fusionné reprenant le menu et les textes du premier. Le groupe 5 suit le 4 ; les groupes 6 et 7 peuvent ensuite avancer en parallèle. Si le micro ne marche pas sur la TV, le reste est livré sans la dictée.

| PR | Groupe | Attend |
|---|---|---|
| Catalogue par application | 2 | rien |
| Désinstaller | 3 | 1.1, 1.3 et 2 |
| Ajouter une application | 4 | 1.1 et 2 |
| Rechercher | 5 | 4 |
| Dicter | 6 | 1.5 et 5 |
| Réglages | 7 | 3 et 5 |
| État de ligne | 9 | rien |
| Validation | 8 | toutes |

Chaque PR écrit ses textes dans les cinq langues, met à jour le README de ce qu'elle rend visible et passe `./gradlew test`.

## 1. Maquette et vérifications

- [x] 1.1 Faire valider par le propriétaire la page Penpot « P11 · Applications de la grille » : menus, tuile d'ajout, grille sans app, panneau, recherche, dictée et ses messages, aucun résultat, catégories « Applications », avec sa recherche, et « Écran d'accueil » ; vérifié par son accord écrit dans la PR de ce change
- [x] 1.2 Ajouter à la page des composants de la maquette la tuile d'ajout, le champ de recherche (repos, focus, texte, message), le bouton micro (repos, focus, écoute) et la ligne avec action à droite ; vérifié par leur présence sur cette page et leur usage dans les écrans
- [x] 1.3 Relever sur l'émulateur les points « Désinstallation » de « À prouver » dans `design.md` avec une app d'essai et une build d'essai de SygixOs, jamais fusionnée, qui déclare la permission et lance la demande depuis l'activité ; vérifié par un résultat par point ajouté à `design.md`, et par la correction des specs si un point contredit une décision
- [x] 1.4 Refaire ces relevés sur la TV de référence avec la même build, avant de fusionner la PR « Désinstaller » ; vérifié par un résultat par point dans `design.md`, ou par l'accord écrit du propriétaire pour les reporter à la version candidate (8.5) (reportés à la version candidate avec l'accord du propriétaire)
- [x] 1.5 Relever sur la TV de référence les points « Dictée » de « À prouver », avec une build d'essai jamais fusionnée qui contient le champ, le bouton micro et la permission ; vérifié par un résultat par point dans `design.md`, puis par la correction des specs, ou le retrait de la dictée si le micro ne s'ouvre pas par le bouton ; ou par l'accord écrit du propriétaire pour reporter ces relevés à la version candidate (8.5) (reportés à la version candidate avec l'accord du propriétaire)

## 2. Catalogue par application (sans changement visible)

- [x] 2.1 Lire les apps TV et les apps à icône ordinaire, ou un seul paquet, avec l'indication « du système » et un `Result`, selon les décisions 3 et 10 ; vérifié par des tests d'une app utilisateur, du système, du système mise à jour, à plusieurs activités, à deux types d'icône, désactivée, absente, et d'une lecture en échec
- [x] 2.2 Garder les deux listes en cache sous deux clés, sans changer `allApps` ; vérifié par la relecture d'un cache écrit par la v0.7.0-rc.1 et par un test où aucune app ordinaire n'entre dans la grille, « Apps sources », les touches ni le choix d'un lecteur
- [x] 2.3 Lire toutes les apps une fois au démarrage, l'élément concerné sur `PackageChange.One`, tout sur `PackageChange.All`, garder ce qui est connu si la lecture échoue, et retirer de `HomeViewModel` la relecture des apps à chaque changement d'image ; vérifié par « mise à jour ciblée » (`ui-testing`), hors ajout et retrait
- [x] 2.4 Enregistrer les apps ajoutées : ajout, retrait, ordre et masquage dans une seule transaction, selon la décision 5, et calculer les apps à ajouter ; vérifié par « présence de la tuile », sans interface, et « conservation des ajouts » (`ui-testing`), sans ordre enregistré, avec un ordre enregistré et avec une app TV installée depuis, une app absente gardant sa place

## 3. Désinstaller (après 1.1, 1.3 et 2)

- [x] 3.1 Déclarer `REQUEST_DELETE_PACKAGES` et ouvrir la demande d'Android selon la décision 1 ; vérifié par un test du manifeste fusionné, de l'action et du paquet demandés, et des deux refus d'ouverture avec leur message
- [x] 3.2 Ajouter « Désinstaller » en dernier dans le menu, depuis la grille et le dock, grisée avec sa raison pour une app du système ; vérifié par « app du système grisée » (`ui-testing`) et un parcours du menu au D-pad à la taille `fr-w960dp-h540dp-xhdpi`
- [x] 3.3 Relire l'app au retour et appliquer le focus prévu, sans retour au héro, vidéo lancée, écran de démarrage ni proposition de suivi ; vérifié par « demande et issues » et « retour sans changement d'écran » (`ui-testing`), pour la grille et le dock
- [x] 3.4 Écrire et relire les textes de la désinstallation en anglais, français, allemand, espagnol et italien ; vérifié par `TranslationCatalogTest` et un rendu du menu dans chaque langue, sans texte coupé
- [x] 3.5 Mettre à jour la liste des actions d'appui long du README ; vérifié à la relecture du diff
- [x] 3.6 Essayer sur l'émulateur une vraie désinstallation acceptée, annulée par Annuler, par Retour et par Home, depuis la grille et depuis le dock, puis une app du système ; vérifié par un résultat par cas dans la PR

## 4. Ajouter une application (après 1.1 et 2)

- [x] 4.1 Ajouter la tuile à la fin de la grille quand une app est à ajouter, avec ses règles de focus, de déplacement et d'appui long, et la grille sans app ; vérifié par « présence de la tuile », « place et appui long », « dernière tuile disparue », « grille vide », « rangée devenue vide » et « aucune app TV détectée » (`ui-testing`)
- [x] 4.2 Écrire le panneau selon la décision 9 : ajouts, changements d'apps en direct, échec d'enregistrement, fermetures et retour du focus dans la grille ; vérifié par « ajouts dans le panneau », « fermeture et focus », « Home panneau ouvert » et « échec d'enregistrement » (`ui-testing`) pour la grille, et par un rendu comparé à la maquette
- [x] 4.3 Remplacer « Cacher » par « Retirer de la grille » dans le menu d'une app ajoutée, et la lister dans « Apps sources » et « Ouvrir une application » ; vérifié par un test par liste, par « app ajoutée à la grille » (`settings`) et par le retour de l'app retirée dans le panneau
- [x] 4.4 Écrire et relire les textes de l'ajout en anglais, français, allemand, espagnol et italien ; vérifié par `TranslationCatalogTest` et un rendu du panneau dans chaque langue, sans texte coupé
- [x] 4.5 Décrire l'ajout d'une app dans le README (fonctions, navigation) ; vérifié à la relecture du diff
- [x] 4.6 Essayer sur l'émulateur une app sans icône TV : ajout, ouverture, déplacement, épinglage, mise à jour, retrait, désinstallation puis réinstallation, redémarrage de la TV ; puis réafficher une app cachée depuis le panneau, et tout ajouter jusqu'à la disparition de la tuile ; vérifié par un résultat par cas dans la PR

## 5. Rechercher (après 4)

- [x] 5.1 Écrire le composant `SearchField` dans le design system, sans bouton micro : loupe, indication, texte, clavier ouvert par OK seulement, touches interceptées clavier fermé ; vérifié par « clavier du système » et « seuil et navigation » (`ui-testing`), hors bouton micro, et par un rendu comparé à la maquette
- [x] 5.2 Écrire le filtre par nom, sans accents, majuscules, espaces de bord ni point final ; vérifié par des tests JUnit de chaque cas dans les cinq langues
- [x] 5.3 L'afficher dans le panneau à partir de 8 apps, avec sa navigation, sa hauteur fixe, son message sans résultat, son effacement par Retour et l'aide ; vérifié par « seuil et navigation » et « filtre » (`ui-testing`) pour le panneau
- [x] 5.4 Écrire et relire les textes de la recherche dans les cinq langues, et la décrire dans le README ; vérifié par `TranslationCatalogTest`, un rendu dans chaque langue sans texte coupé et la relecture du diff
- [x] 5.5 Essayer sur l'émulateur : clavier du système ouvert par OK, frappe, validation, Retour, puis les quatre flèches sur le champ avec un texte, avec la télécommande de l'émulateur et avec des touches injectées ; le champ reste visible ; vérifié par un résultat par cas dans la PR

## 6. Dicter (après 1.5 et 5)

- [x] 6.1 Déclarer `RECORD_AUDIO`, le micro non obligatoire et la recherche des services de reconnaissance ; vérifié par « langue et manifeste » (`ui-testing`)
- [x] 6.2 Écrire `VoiceInput` et son implémentation `SpeechRecognizer` selon la décision 12 : langue, textes provisoires, délai, erreurs, focus audio, libération ; vérifié par « fins de l'écoute » et « langue et manifeste » (`ui-testing`) avec un double du service
- [x] 6.3 Ajouter le bouton micro au champ, avec ses états, ses messages et chaque arrêt, dont la perte de focus de la fenêtre ; vérifié par « dictée » et « fins de l'écoute » (`ui-testing`)
- [x] 6.4 Demander la permission à la demande de dictée, démarrer l'écoute après l'accord et afficher le même message à tout refus ; vérifié par « permission » (`ui-testing`)
- [x] 6.5 Consommer la touche de recherche (appui, répétitions, relâchement) dans l'écran qui porte le champ, seulement s'il est affiché avec son bouton ; vérifié par « dictée » et « touche de recherche consommée ou non » (`ui-testing`), et par un test où une action choisie pour cette touche passe avant
- [x] 6.6 Écrire et relire les textes de la dictée dans les cinq langues ; dire dans le README que la voix est reconnue par le service vocal de la TV, que SygixOs n'en garde rien et quand la permission est demandée ; vérifié par `TranslationCatalogTest`, un rendu de chaque message sans texte coupé et la relecture du diff

## 7. Réglages (après 3 et 5)

- [x] 7.1 Écrire l'état de la catégorie « Applications » : deux groupes fixés à l'entrée, switch « dans la grille », reprise pendant la même visite, « Tout réafficher », recherche, insertion et disparition d'une app, disparition du bouton d'ajout ; vérifié par « enlever puis reprendre », « groupe des cachées », « recherche », « éléments apparus ou disparus » et « échec d'enregistrement » de « Couverture de la catégorie « Applications » » (`ui-testing`)
- [x] 7.2 Remplacer le volet « Applications cachées » par « Applications », avec le champ, le bouton d'ajout, les intertitres, le repli et les déplacements au D-pad ; vérifié par « contenu et focus initial », « longue liste, bords et retour » et la partie « réglages » de « seuil et navigation » et de « filtre » (`ui-testing`), et par un rendu comparé à la maquette
- [x] 7.3 Ouvrir depuis une ligne le menu de la grille sans « Déplacer », et depuis le bouton le panneau d'ajout, avec le retour du focus et la touche Home ; vérifié par « menu d'une ligne » et la partie « réglages » de « demande et issues », « retour sans changement d'écran », « fermeture et focus » et « Home panneau ouvert » (`ui-testing`)
- [x] 7.4 Déplacer « Retirés d'À suivre » dans « Écran d'accueil », sous « Mouvement des visuels » ; vérifié par « Couverture des contenus retirés d'À suivre » (`ui-testing`) et par les tests existants de la catégorie
- [x] 7.5 Retirer les textes, états et sélecteurs devenus inutiles (« Tout réactiver », « Visible », « Aucune application cachée ») ; vérifié par une recherche sans résultat dans le code et les ressources
- [x] 7.6 Écrire et relire les textes des deux catégories dans les cinq langues ; vérifié par `TranslationCatalogTest` et un rendu de chaque catégorie dans chaque langue, sans texte coupé
- [x] 7.7 Mettre à jour le README : gestion des applications depuis les réglages, et contenus retirés à réafficher dans « Écran d'accueil » au lieu d'« Applications cachées » ; vérifié par l'absence d'« Applications cachées » dans le README
- [x] 7.8 Essayer sur l'émulateur : enlever et reprendre une app épinglée, tout réafficher, désinstaller et annuler depuis une ligne, ajouter depuis le bouton jusqu'à sa disparition, chercher une app parmi plus de vingt, réafficher un contenu ; vérifié par un résultat par cas dans la PR

## 8. Validation

- [x] 8.1 Mettre à jour la feuille de route (README, AGENTS.md, `openspec/config.yaml`) ; vérifié à la relecture du diff
- [x] 8.2 Passer `openspec validate --all --strict`, `openspec-verify-change` et `./gradlew test` ; vérifié par leur résultat dans la PR
- [x] 8.3 Refaire sur l'émulateur, en `assembleRelease` et par-dessus la v0.7.0-rc.1, les essais 3.6, 4.6, 5.5 et 7.8, plus une grille sans app, une app ajoutée qui reçoit une icône TV, des apps cachées et des contenus retirés avant la mise à jour, et la fluidité d'une grille et d'une catégorie « Applications » de plus de vingt apps ; vérifié par un résultat par point dans la PR
- [x] 8.4 Publier la v0.7.0-rc.2 après accord du propriétaire, qui considère la v0.7.0-rc.1 comme bonne ; vérifié par la page de la version
- [ ] 8.5 Sur la TV de référence, avec la v0.7.0-rc.2 : désinstaller une app en acceptant puis en annulant, voir une app du système grisée, ajouter une app non prévue pour la TV, l'épingler, la déplacer, la retirer, chercher une app au clavier, avec le micro de la télécommande maintenu clavier ouvert, puis avec le bouton micro à l'écran, dans le panneau et dans les réglages, gérer les applications depuis les réglages, réafficher un contenu, puis redémarrer la TV ; vérifié par le retour du propriétaire

## 9. État de ligne (indépendant des autres groupes)

- [x] 9.1 Ajouter « État de ligne » aux composants de la maquette, puis l'utiliser dans « Ligne de réglage avec statut » et les écrans concernés ; vérifié par un export du composant et des écrans
- [x] 9.2 Écrire `RowState` et ses mesures dans le design system, et le type de chaque état à un seul endroit ; vérifié par « états affichés » (`ui-testing`), par la liste des états de chaque type et par une image inchangée après 5 s d'horloge de test
- [x] 9.3 L'utiliser dans le parcours et le panneau du launcher principal, « Écran d'accueil » et « Télécommande », et supprimer les anciens points et couleurs ; vérifié par « états affichés », « synthèse de la ligne des réglages » et « états de Tsuyu dans le panneau » (`ui-testing`)
- [x] 9.4 Comparer à la maquette, sur l'émulateur en `assembleRelease`, une ligne de chaque type avec et sans le focus ; vérifié par un résultat par type dans la PR

## Workflow follow-up

- Archiver `remote-button-mapping` avant ce change : les deux modifient « Page de réglages », « États de Tsuyu » et « Couverture du parcours avec Tsuyu ».
- Après la validation sur la TV (8.5), archiver ce change (`openspec archive grid-app-management`), remplacer « applications cachées de la grille » par « applications de la grille » dans le Purpose de `settings`, et retirer les points 25 et 26 du backlog.

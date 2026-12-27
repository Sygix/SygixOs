# Design

## Context

Voir `proposal.md` pour la motivation. Maquette : page Penpot « P11 · Applications de la grille ».

Points de départ dans le code (v0.7.0-rc.1) :

- `InstalledAppsSource.load()` lit les seules activités `LEANBACK_LAUNCHER`. `<queries>` déclare déjà aussi `LAUNCHER`.
- `HomeViewModel` appelle `AppCatalogRepository.refreshApps()`, qui relit toutes les apps, à chaque valeur du compteur global des images, donc à chaque paquet modifié ; sa valeur de départ sert de lecture au démarrage. L'événement `PackageChange` (un paquet, ou tous) existe déjà.
- La dernière liste d'apps lue est gardée en cache et affichée au démarrage, avant la relecture. `allApps` alimente aussi « Apps sources », les touches et le choix d'un lecteur.
- L'épinglage, l'ordre et le masquage sont enregistrés par nom de paquet et survivent à une désinstallation : une app réinstallée retrouve sa place, son épingle, ou reste cachée. La place se perd au premier déplacement fait en son absence : l'ordre est alors réécrit avec les seules apps installées.
- Sans ordre enregistré, la grille est alphabétique. Le premier déplacement enregistre l'ordre complet.
- `AppLauncher` ouvre l'activité TV, sinon l'activité ordinaire : une app ajoutée s'ouvre sans changement.
- `MenuAction` sait déjà afficher une action grisée, focusable et sans effet, avec une raison (« Dock plein »).
- Sans app ni À suivre, la zone grille n'a aucun élément focusable : le focus revient au héro.
- Cacher une app retire son épingle, mais garde sa place dans l'ordre enregistré. La réafficher ne remet pas l'épingle.
- La catégorie « Applications cachées » fixe l'ordre de ses lignes à l'entrée, relit leur état en direct et sait déjà replier un groupe et replacer le focus par position. Son switch veut dire « cachée », l'inverse de ce change. « Écran d'accueil » n'a ni liste paresseuse ni repli.
- L'app n'a aucun champ de texte, aucune permission du micro et ne lit pas la touche de recherche.

### Données disponibles

| Besoin | Source | Limite |
|---|---|---|
| Apps TV | Activités `MAIN` + `LEANBACK_LAUNCHER` | Une app désactivée n'est pas renvoyée |
| Apps à ajouter | Activités `MAIN` + `LAUNCHER`, moins les apps TV, les apps ajoutées et SygixOs ; plus les apps TV cachées | Plusieurs activités par app : la première compte |
| App du système | `ApplicationInfo.flags` : `FLAG_SYSTEM` ou `FLAG_UPDATED_SYSTEM_APP`, déjà dans la réponse | Aucune |
| App désinstallée | Absence du paquet, `ACTION_PACKAGE_REMOVED` | Reçu aussi pour une mise à jour : seule la lecture du paquet fait foi |
| Service de reconnaissance | `SpeechRecognizer.isRecognitionAvailable()` | Dit qu'un service est installé, pas qu'il marche ; demande `android.speech.RecognitionService` dans `<queries>` |
| Texte dicté | `onPartialResults`, `onResults` : `RESULTS_RECOGNITION`, premier texte | Les textes provisoires sont facultatifs pour le service |

Seule la dictée demande une permission : la liste des apps n'a pas d'état « permission refusée ».

### Désinstallation sur Android TV

Faits lus dans la documentation Android et dans le code d'AOSP 14 (`packages/PackageInstaller`). Sur Android 15 et 16, la TV garde ce chemin. L'installateur propre à Google TV ou à un constructeur n'a pas été lu.

| Fait | Conséquence |
|---|---|
| `ACTION_DELETE` supprime ce que désigne son adresse, ici `package:<paquet>`, et ne documente aucun résultat. `ACTION_UNINSTALL_PACKAGE` est déprécié depuis l'API 29 | `ACTION_DELETE` est la seule action d'interface non dépréciée |
| `REQUEST_DELETE_PACKAGES` est documentée pour `ACTION_UNINSTALL_PACKAGE` et `PackageInstaller.uninstall()` dès la cible API 28 ; le code d'Android l'exige aussi pour `ACTION_DELETE`. Niveau normal : accordée à l'installation | Une ligne de manifeste, aucune demande à l'utilisateur |
| Sans cette permission, l'écran d'Android se ferme sans message | Un test vérifie le manifeste |
| Sur TV, Android affiche une confirmation, puis un écran de progression | SygixOs n'a rien à dessiner |
| L'écran de confirmation se ferme dès que l'utilisateur accepte, avant la suppression | Le retour d'activité ne prouve ni une réussite ni un échec |
| Sans demande de résultat, l'écran de progression annonce lui-même la réussite ou l'échec. Pour une app administrateur de l'appareil, il donne la raison et un bouton vers le réglage | Android explique les échecs mieux que SygixOs ne le pourrait |
| Avec un résultat demandé (`EXTRA_RETURN_RESULT`) ou un rappel (`PackageInstaller`), il se ferme sans rien afficher en cas d'échec | Demander un résultat retire ces explications |
| Pour une app du système mise à jour, Android ne retire que les mises à jour | La tuile resterait : l'action est grisée |
| La demande porte sur l'utilisateur Android en cours | Rien à gérer pour les autres profils |

### Dictée et touche micro sur Android TV

Faits lus dans le code d'AOSP 14 (`PhoneWindowManager`, `PhoneWindow`, `SpeechRecognizer`).

| Fait | Conséquence |
|---|---|
| `KEYCODE_ASSIST` et `KEYCODE_VOICE_ASSIST` sont retirés avant toute app, qui ne les reçoit jamais | SygixOs ne peut pas réagir lui-même à la touche micro de beaucoup de télécommandes |
| Sur Google TV, clavier Google ouvert, l'assistant confie cette touche au clavier, qui dicte dans le champ (lu dans le clavier et l'assistant d'un appareil sous Android 14, non documenté) | OK sur le champ suffit : le micro de la télécommande maintenu écrit dans le champ, sans code ni permission de notre part. À prouver sur la TV |
| `KEYCODE_SEARCH` arrive à l'app, sauf si la TV a choisi une activité pour elle | Seule touche que SygixOs peut lire |
| Sur TV, un relâchement de cette touche que l'app n'a pas consommé ouvre l'assistant | L'écran qui porte le champ consomme l'appui, les répétitions et le relâchement |
| `SpeechRecognizer` s'utilise sur le thread principal, avec `RECORD_AUDIO`, et se libère par `destroy()` | Un seul propriétaire dans l'app |

## Goals / Non-Goals

**Goals:**
- Une seule vérité pour la grille : ce qui est installé, plus ce que l'utilisateur a choisi.
- Un changement d'app coûte une lecture d'app.
- Les règles de focus existantes s'appliquent à la tuile d'ajout sans cas particulier.
- « Ajouter une application » n'est visible que s'il sert.
- Une recherche utilisable sur toute TV : le clavier du système suffit, la dictée est un raccourci.

**Non-Goals:**
- Découper `HomeScreen`, `HomeViewModel` ou `LauncherPrefs` : c'est le travail de `code-refactor`.
- Changer le chargement des images, réglé sur la vraie TV.

## Decisions

### 1. `ACTION_DELETE`, sans résultat demandé
L'activité lance `Intent(ACTION_DELETE, "package:<paquet>")` dans la tâche de SygixOs, sans `EXTRA_RETURN_RESULT`. Le manifeste déclare `REQUEST_DELETE_PACKAGES`. `ActivityNotFoundException` et `SecurityException` donnent « Impossible de désinstaller <app> », sous la même forme que l'échec d'ouverture d'une app. Aucune vérification préalable n'est faite : elle demanderait une déclaration de visibilité de plus et n'éviterait pas l'échec.

Écartés :
- `PackageInstaller.uninstall()` : son résultat est précis, mais SygixOs devrait suivre une session, ouvrir lui-même la confirmation et réécrire les messages d'échec dans cinq langues ;
- `ACTION_UNINSTALL_PACKAGE` : dépréciée ;
- Tsuyu ou l'ADB en premier choix : la fonction doit marcher sans eux, et ils supprimeraient sans la confirmation d'Android. Tsuyu reste le secours choisi par le propriétaire si la TV de référence n'ouvre pas la demande d'Android ou n'y donne pas suite : SygixOs afficherait alors sa propre confirmation. Il n'est pas écrit d'avance ; il ferait l'objet d'un change après l'essai de la version candidate.

### 2. La présence du paquet fait foi
SygixOs ne déduit rien de la réponse d'Android. Deux signaux déclenchent la même lecture du seul paquet concerné : l'événement `PackageChange` et le retour au premier plan après une demande. Encore présent : rien ne change. Absent : sa tuile et sa ligne disparaissent, et la règle de focus de la zone s'applique. L'ordre des deux signaux n'a pas d'importance. Le paquet demandé est gardé en mémoire seulement : si Android tue le processus de SygixOs entre-temps, c'est un démarrage normal, qui relit la liste.

Une mise à jour suit la même règle, sans filtre : l'app est encore installée, donc sa tuile reste.

### 3. Deux listes connues en permanence
Le catalogue tient deux listes : les apps TV, puis les apps à icône ordinaire, lues à la suite hors du thread principal, puis mises à jour par app (décision 10). Le type vient de la liste, l'indication « du système » de la même réponse : le menu et le panneau s'ouvrent sans lecture. Les apps à ajouter en sont un calcul : apps ordinaires non ajoutées, plus apps cachées encore installées. La tuile est présente si ce calcul n'est pas vide ; rien n'est enregistré pour elle.

Chaque liste a sa clé de cache, pour que la tuile soit juste dès la première image. Une clé commune ferait apparaître les apps ordinaires dans la grille d'une version antérieure réinstallée. « Du système » est ajouté à la fin de chaque ligne, qu'une version antérieure sait ignorer ; absent, il vaut « non » jusqu'à la première lecture et, au pire, Android refuse. `allApps` garde son sens : apps TV et apps ajoutées.

Au tout premier démarrage avec cette fonction, la seconde clé n'existe pas encore : la tuile peut n'apparaître qu'après la lecture, une seule fois.

### 4. Retour sans passer par le héro
La zone, le défilement et la tuile focusée sont déjà conservés quand l'activité passe en pause ou est arrêtée, réglages ouverts compris. Un processus tué par Android n'est pas couvert : c'est un démarrage normal. Il suffit donc de ne rien faire de plus : fermer le menu à l'appui sur OK, garder la tuile ou la ligne comme cible du focus, et ne pas traiter la demande comme l'ouverture d'une app (pas de suivi de lecture en attente). La vidéo du héro ne joue que lorsqu'il est à l'écran, donc depuis le héro ou le dock :
- depuis la grille, rien ne joue avant ni après la demande ;
- depuis le dock, une vidéo d'aperçu jouait déjà derrière le menu. Elle continue, ou reprend sur le même programme si l'activité a été arrêtée entre-temps, comme le prévoit déjà « Préchargement et mémoire ». La figer dans ce seul cas demanderait une exception visible, sans gain.

Home pendant la demande vaut Retour : elle se ferme sans désinstaller et la même tuile, ou la même ligne des réglages, a le focus. Aujourd'hui, le résultat dépendrait de l'écran du constructeur : au héro si l'activité n'est qu'en pause, sur la tuile si elle est arrêtée. Une demande ouverte est donc traitée comme une app au premier plan, jusqu'au retour de SygixOs.

### 5. Un ensemble `added_apps`
Une clé de plus dans le fichier de préférences du launcher, avec les noms de paquets ajoutés. La grille vaut : apps TV et apps ajoutées installées, moins les apps cachées.

| Événement | Ajout | Place et épingle |
|---|---|---|
| Mise à jour, désactivation, redémarrage | conservé | conservées |
| Désinstallation puis réinstallation | conservé | conservées, comme pour toute app |
| « Retirer de la grille » ou switch désactivé dans les réglages | effacé | effacées, rendues par une reprise pendant la même visite (décision 13) |
| « Cacher », possible si l'app est devenue une app TV | effacé | place conservée, épingle retirée (règle existante) |

Conserver l'ajout après une désinstallation suit la règle de l'épinglage, de l'ordre et du masquage : un choix de l'utilisateur ne disparaît que par lui. Retirer efface en revanche la place, sinon « arrive en fin de grille » serait faux au prochain ajout.

Ajouter écrit tout en une seule transaction : ajout, masquage effacé, ordre. L'ordre affiché complet est toujours enregistré d'abord, apps cachées et absentes comprises, puis l'app est placée à la fin. Compléter seulement un ordre déjà enregistré ne suffit pas : une app TV installée depuis n'y figure pas, et s'afficherait après l'app ajoutée. Conséquence acceptée : les apps TV installées ensuite se placent à la fin, comme après un premier déplacement. Les places des apps absentes sont gardées.

### 6. Icône TV déclarée plus tard
Le type vient toujours de la dernière lecture d'Android, jamais du choix enregistré : une app qui a une icône TV est une app TV, même si elle figure dans `added_apps`. Il n'y a donc ni migration, ni doublon, ni changement de place. Son menu propose « Cacher » et sa ligne des réglages perd « Non prévue pour la TV ». Si l'icône TV disparaît, l'ajout enregistré la garde dans la grille.

### 7. Les autres listes
Une app ajoutée est une app de la grille partout :
- « Ouvrir une application » des touches : `remote-buttons` liste déjà toutes les apps de la grille ;
- « Apps sources » : par défaut, les programmes de toute app installée alimentent le héro. Sans ligne dans cette liste, ceux d'une app ajoutée ne pourraient pas être écartés. Retirer l'app de la grille garde ce réglage, pour que ses programmes ne reviennent pas sans prévenir ;
- choix d'un lecteur et Top Shelf : règles existantes, sans cas particulier.

Elle n'est jamais « cachée » : la retirer la rend au panneau d'ajout, où elle était. « Cachées » ne contient que des apps TV, que la grille montrerait sinon d'elle-même.

### 8. La tuile d'ajout est un élément de la grille
Elle est ajoutée à la liste des tuiles après la dernière app, avec sa propre clé, et n'entre ni dans l'ordre enregistré ni dans le catalogue. Le calcul des rangées et les replis de focus la traitent comme une tuile : une app disparue en fin de grille lui laisse sa position, et sa propre disparition rend le focus à la tuile précédente. Tuiles et tuile d'ajout viennent du même état : cacher la dernière app fait apparaître la tuile dans la même image, sans passer par le héro. Le mode « Déplacer » reste borné aux apps. L'appui long est capté sans effet : sinon, le relâchement ouvrirait le panneau. Sans aucune app, elle est centrée sous « Aucune app TV détectée » ; sans app à ajouter non plus, la grille se comporte comme aujourd'hui.

Son texte est écrit sous l'icône +, car un signe seul ne dit pas ce qu'il ajoute. « Focus tvOS » n'interdit que les noms d'apps sur les tuiles : cette règle ne change pas.

### 9. Le panneau
`AddAppsPanel` réutilise `TvDialog`, `MenuPanel`, les en-têtes et messages de panneau, le cache d'icônes et le tri alphabétique de la langue affichée. Il affiche les apps à ajouter du catalogue : ni lecture, ni chargement, ni état vide. Une app ajoutée en sort d'elle-même quand l'enregistrement réussit, et y reste s'il échoue. La liste vide ferme le panneau, avant tout filtre : une recherche sans résultat ne le ferme pas.

Le focus passe par position avec la règle déjà utilisée par les réglages. À la fermeture, la grille et les réglages reçoivent la dernière app ajoutée ou réaffichée et placent eux-mêmes le focus.

`LauncherApps` est écarté : il fabrique une entrée pour des apps sans icône.

### 10. Une app, une lecture
`InstalledAppsSource` lit soit les deux listes, soit un seul paquet, et renvoie un `Result` : une erreur n'est jamais une liste vide. `PackageChange.One` remplace, ajoute, retire un élément ou le change de liste ; `PackageChange.All` (langue) relit tout. La lecture complète du démarrage a son propre appel, et `HomeViewModel` ne relit plus les apps quand le compteur des images change. Une lecture en échec garde ce qui est connu. Un changement d'ajout ne passe pas par Android et ne touche ni le héro ni À suivre.

`code-refactor` prévoyait au groupe 8 que la liste d'apps reçoive cet événement. Ce change le fait pour la liste, et la décision 9 de `code-refactor` y renvoie ; le compteur global des images reste au groupe 8. Les deux travaux s'enchaînent dans n'importe quel ordre.

### 11. Tsuyu et l'accueil Google TV
Aucune règle nouvelle. Tsuyu désinstallé, SygixOs reste l'écran d'accueil ; « États de Tsuyu » (`tsuyu-access`) affiche « À installer » ; les touches retrouvent leur fonction d'origine ou « Nécessite Tsuyu » (`remote-buttons`) ; « Rétablir l'accueil Google TV » passe par l'ADB intégré. L'utilisateur garde donc une sortie sans Tsuyu, tant que cette voie existe.

### 12. Champ de recherche et dictée
`SearchField` vit dans `core/designsystem` : une ligne focusable, un `BasicTextField` en lecture seule jusqu'à OK. `DictationField` l'enveloppe et ajoute le bouton micro si la TV a un service vocal. `showKeyboardOnFocus = false` est écarté : la version de Compose utilisée l'ignore avec un champ à valeur, et l'autre champ ouvre un clavier qui n'écrit nulle part. Il reçoit un texte et rend un texte. Clavier fermé, il intercepte lui-même OK et les flèches avant le `BasicTextField` : Compose garderait gauche et droite pour le curseur et ignorerait OK venant d'un périphérique virtuel, celui des tests et d'`adb`. Le clavier du système est le repli officiel : ce qu'il envoie, frappé ou dicté par son propre bouton micro, passe par le même chemin, sans code ni permission de notre part.

Le filtre est une fonction du domaine, commune au panneau et aux réglages : noms sans accents ni majuscules (`Normalizer` en NFD, marques retirées, minuscules), espaces de bord et point final ignorés, car un service vocal en ajoute. Le seuil est lu une fois, à l'ouverture : un champ qui apparaîtrait pendant l'usage déplacerait tout sous le focus.

`VoiceInput` est une interface à trois opérations (disponible, démarrer, arrêter) avec un état `Starting`, `Listening(texte)` ou `Ended(texte ou raison)`, ce dernier valant aussi « inactif ». Sa seule implémentation enveloppe `SpeechRecognizer` ; les tests en donnent un double. Le bouton et la touche de recherche font le même appel, `démarrer`.

| Point | Choix |
|---|---|
| Demande | `ACTION_RECOGNIZE_SPEECH` passé à `startListening`, modèle `LANGUAGE_MODEL_WEB_SEARCH` (mots courts), textes provisoires demandés |
| Langue | Langue et région de la TV si sa langue est celle de l'interface ; sinon une table fixe : en-US, fr-FR, de-DE, es-ES, it-IT |
| Fin | Résultat, erreur, arrêt de l'utilisateur, perte du focus, `onPause`, fenêtre du champ sans focus, sortie de l'écran, ou 10 secondes après la demande. Toutes passent par la même fonction, qui annule, détruit et rend le focus audio une seule fois |
| Fenêtre | `LocalWindowInfo` lu dans le champ : c'est la fenêtre du panneau, pas celle de l'activité. L'assistant peut s'ouvrir par-dessus sans `onPause` |
| Son | `AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE` pendant l'écoute. Un refus n'empêche pas d'écouter |
| Erreurs | `ERROR_NO_MATCH` et `ERROR_SPEECH_TIMEOUT` : « Rien entendu ». `ERROR_INSUFFICIENT_PERMISSIONS` : message de la permission. Le reste : « La dictée ne répond pas » |
| Service muet | « Parlez maintenant… » n'apparaît qu'à `onReadyForSpeech` : l'utilisateur ne parle pas dans le vide. Sans ce signal, les 10 secondes donnent « La dictée ne répond pas » |

Chaque écoute crée son `SpeechRecognizer` et le détruit : le garder prêt ouvrirait le service sans besoin.

La permission est demandée par l'activité à chaque demande de dictée qui ne l'a pas. Android décide seul s'il affiche sa question ; tout résultat refusé donne le même message, sans distinguer les cas ni rien enregistrer.

Le bouton est absent si `isRecognitionAvailable()` est faux, relu à chaque ouverture. Sa présence ne prouve pas que le service marche : il peut être désactivé, muet, ou le micro coupé dans les réglages. Les messages et le délai couvrent ces cas.

Touche de recherche : l'écran qui porte le champ, panneau ou réglages, consomme `KEYCODE_SEARCH` dans sa propre fenêtre, seulement si le champ et son bouton sont affichés. Une fenêtre ouverte au-dessus reçoit les touches à sa place. Aucun conflit avec `remote-button-mapping` : une action choisie consomme la touche dans le service d'accessibilité, avant toute app ; sans choix, il la laisse passer ; « Ajouter une touche » la prend dans une catégorie sans champ.

Écartés :
- l'écran de Google ouvert par une activité `RECOGNIZE_SPEECH` : sur plusieurs TV, il ne rend aucun résultat ;
- la touche micro lue par l'aide des touches de Tsuyu : sur plusieurs TV, l'appui n'envoie aucune touche lisible. Quand il en existe une, la bloquer demande de prendre tout le périphérique, flèches comprises, ou de changer l'assistant de la TV, qui ne se rétablit pas si SygixOs s'arrête. Le bouton à l'écran et le clavier, qui reçoit cette touche sur Google TV, suffisent.

### 13. La catégorie « Applications »
La catégorie garde la mécanique d'« Applications cachées » : ordre fixé à l'entrée, état relu en direct, repli du focus par position. Deux groupes au lieu d'un, et un switch qui veut dire « dans la grille ». Son identifiant devient `APPS`. Les contenus retirés en sortent avec leur propre état.

Seuil, bouton d'ajout, groupes et « Tout réafficher » se décident à l'entrée ; une app installée ou ajoutée ensuite s'insère dans « Dans la grille » à sa place alphabétique. Le filtre s'applique à l'affichage, après l'ordre des lignes : une recherche ne change ni cet ordre, ni le repli, ni ce que garde la visite.

Le bouton d'ajout peut ensuite disparaître, jamais apparaître : un switch désactivé ne pousse donc pas les lignes vers le bas. Quand il disparaît, la liste défile de sa hauteur ; en haut de la liste, ce défilement ne peut pas tout compenser et la ligne focusée remonte, en gardant le focus.

Une reprise doit rendre la place et l'épingle, que retirer ou cacher efface. À la désactivation, l'état de la catégorie garde en mémoire, pour cette app, l'app qui la suivait et son rang dans le dock. La reprise réécrit ajout ou masquage, ordre et dock en une transaction ; dock plein, l'épingle est perdue. Cette mémoire ne sert qu'au switch ; elle s'efface pour une app ajoutée par le panneau, et pour toutes en quittant la catégorie.

Le menu d'appui long est celui de la grille, sans « Déplacer », qui demande de voir la grille. Pour une app hors de la grille, il ne reste que « Désinstaller » : OK sur la ligne la remet déjà.

Sans app installée, le volet n'a aucun élément focusable et le focus reste sur la catégorie, comme aujourd'hui pour une liste vide.

### 14. Les contenus retirés dans « Écran d'accueil »
Le groupe vient après « Mouvement des visuels » : placé avant, son intertitre engloberait ce réglage, qui ne concerne pas À suivre. Le volet passe à la liste paresseuse des autres catégories, car un groupe déplié peut dépasser l'écran. Le groupe garde ses données, ses libellés, son repli à trois lignes et ses testTags.

### 15. L'état d'une ligne
`RowState` vit dans `core/designsystem` et reçoit un texte, un type (`RowStateKind` : terminé, en cours, problème, neutre) et la couleur du texte de la ligne. L'écran ne choisit ni icône ni couleur. `rowStateKind`, hors des composables, donne le type de chaque état : un état absent de sa liste est neutre, donc sans icône.

L'arc ne tourne pas : le design system n'a aucun indicateur tournant, et une animation sans fin coûterait des images sur une TV lente pour un état que le texte dit déjà.

La coche des listes de choix garde son propre dessin, plus épais : elle marque une sélection, pas un état.

## À prouver sur l'appareil

### Désinstallation

Avant le code de la désinstallation, avec une build d'essai jamais fusionnée : la permission dans le manifeste et une demande lancée depuis l'activité. Lancer la demande par `adb` ne prouverait rien : elle viendrait d'une autre tâche et d'une app sans la permission. D'abord sur l'émulateur Android TV 14, puis sur la TV de référence, dont l'installateur est inconnu :

- l'écran de confirmation laisse SygixOs en pause ou l'arrête, et l'écran de progression de même ;
  - Android TV 14 : les deux se suivent, en pause puis arrêté ; aucune décision ne s'appuie sur l'un des deux états.
- annulation, Retour et Home pendant la confirmation ferment la demande sans désinstaller ;
  - Android TV 14 : oui. L'intention de Home arrive avant la reprise de SygixOs, qui l'ignore donc tant que la demande est ouverte (décision 4).
- une mise à jour ne fait pas disparaître la tuile, même un instant ;
  - Android TV 14 : oui, l'app reste lisible pendant sa mise à jour, sans filtre (décision 2).
- l'ordre entre le retour au premier plan et l'événement de suppression ;
  - Android TV 14 : l'événement arrive avant le retour et l'app n'est alors déjà plus lisible ; la décision 2 ne dépend pas de cet ordre.
- une app administrateur de l'appareil : Android affiche la raison ;
  - À voir sur la TV de référence : l'émulateur ne gère pas les administrateurs d'appareil. Pour une app du système, Android affiche lui-même son refus.
- l'installateur de la TV se comporte comme celui d'AOSP.
  - À voir sur la TV de référence, avec la version candidate.

Si un écran d'Android se comporte autrement, les décisions 2 et 4 tiennent : elles ne dépendent ni du résultat, ni de l'état d'arrêt.

### Dictée

Sur la TV de référence, avant le code de la dictée, avec une build d'essai jamais fusionnée qui contient le champ, le bouton et la permission. Le propriétaire peut reporter ces relevés à la version candidate : sans dictée possible, le clavier reste, et la dictée est retirée avant la version stable. L'émulateur ne prouve rien ici : ni son service vocal ni sa télécommande ne sont ceux d'une TV.

- les services de reconnaissance présents, et leur réponse quand l'accueil Google TV est désactivé ;
- ce qu'envoie la touche micro de la télécommande, relevé avec `getevent` : `SEARCH`, une touche d'assistant, ou rien ;
- le bouton à l'écran reçoit-il du son sans tenir la touche micro, et par quel micro : celui de la télécommande ou celui de la TV ;
- la touche micro pressée pendant une écoute : l'assistant s'ouvre-t-il, avec ou sans `onPause`, et l'écoute s'arrête-t-elle ;
- permission refusée une fois, puis deux : le résultat reçu ;
- le service vocal coupe-t-il déjà lui-même le son des autres apps ;
- silence, réseau coupé, micro coupé dans les réglages d'Android : l'erreur reçue, ou aucune ;
- le clavier du système s'ouvre par-dessus le panneau et les réglages en laissant le champ visible, et son bouton micro, s'il en a un, écrit dans le champ ;
- clavier ouvert, la touche micro de la télécommande maintenue écrit-elle dans le champ, ou ouvre-t-elle l'assistant ;
- champ défilé hors de l'écran, la touche de recherche va à la TV ; à revoir si la télécommande de la TV de référence envoie cette touche.

Si le bouton à l'écran ne reçoit aucun son, la dictée et ses exigences sont retirées. La recherche au clavier n'en dépend pas.

## Risks / Trade-offs

- [Un constructeur retire ou remplace l'écran de désinstallation] → message court et tuile intacte ; une fermeture silencieuse ne change rien non plus.
- [Une app de téléphone est inutilisable à la télécommande] → la phrase du panneau prévient, et l'app se retire en deux appuis.
- [Une app ajoutée puis désinstallée laisse son nom enregistré] → quelques octets, prix de la réinstallation à la même place.
- [La tuile d'ajout ouvre une rangée de plus quand le nombre d'apps est un multiple de cinq] → accepté : elle doit rester la dernière.
- [Lire aussi les apps ordinaires allonge la lecture du démarrage] → hors du thread principal, après les apps TV, et la grille s'affiche depuis le cache sans l'attendre.
- [Le même switch voulait dire « cachée » dans la v0.7.0-rc.1] → l'intertitre « Dans la grille », la description et la couleur du switch disent ce qu'il fait.
- [La dictée passe par le service vocal de la TV, souvent en ligne] → rien n'est envoyé sans une demande de l'utilisateur, et le README le dit.
- [`HomeScreen` et les préférences sont aussi découpés par `code-refactor`] → chaque PR part du `main` à jour ; aucune ne dépend de ce découpage.

## Migration Plan

Aucune migration : la clé absente vaut « aucun ajout ». Une version précédente installée par-dessus ignore les clés ajoutées et l'indication du cache ; les apps ajoutées disparaissent de sa grille, sans perte des autres choix.

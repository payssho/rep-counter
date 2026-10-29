# Rep Counter

Compteur de répétitions ultra simple pour la salle, pensé pour les Samsung Galaxy (One UI).

## Ce que fait l'app

Quatre onglets en bas de l'écran (sur le côté en paysage) :

- **Minuteur** : minuteur de séries sans preset (séries, travail, repos ; derniers réglages gardés).
- **Séances** : séances de plusieurs exos (bibliothèque d'environ 55 exos et machines de salle type Basic-Fit /
  Fitness Park, exos perso possibles, 5 séances prêtes). Chaque exo peut utiliser un preset de chrono.
  Pendant la séance, on choisit librement l'exo suivant à la fin de chaque chrono, et « Machine prise ? »
  propose des remplaçants.
  Chaque exo a son **poids** (kg ou lbs, modifiable à tout moment, même pendant le chrono). En fin de séance, un
  **récap** (durée, exos, séries, muscles travaillés sur un schéma du corps) part dans l'**historique** daté
  (icône à côté du + dans Séances).
- **Presets** : chronos nommés (préparation et temps avant l'exo suivant facultatifs), bouton ▶ pour lancer.
- **Réglages** : affichage live, jauge de la pastille, boutons de notification, vibration, son des bips,
  baisse de la musique, volume.

Pendant un chrono : grand compte à rebours, anneau, « Série 1 / 4 », retour / pause / passer, arrêt par maintien,
bips 3-2-1 qui passent par-dessus la musique.

- **Notification live** (Live Update Android 16, pastille et Now Bar One UI 8) : « Série 1/4 » et le temps,
  nom de l'exo en petit pendant une séance. Entre deux exos, une petite notification « Choisis ton prochain exo ».
- **Tuile « Minuteur »** du panneau rapide : temps restant, appui pour démarrer / mettre en pause.

## Installer

1. Sur le téléphone, ouvre https://github.com/payssho/rep-counter/releases/tag/latest (connecté à GitHub) et télécharge `rep-counter.apk`.
2. Installe-le (autorise « sources inconnues » pour ton navigateur quand Android le demande).
3. Au premier lancement, accepte les notifications.
4. Ajoute la tuile « Minuteur » via le crayon ✏️ du panneau rapide.
5. Sur Android 16, si « Affichage live désactivé · Activer » apparaît, touche-le et active l'option.

## Now Bar Samsung : ce qu'il faut savoir

Samsung n'a pas documenté publiquement l'API de la Now Bar, et sur One UI 7 elle était réservée à des apps partenaires.
L'app utilise la norme Android 16 (Live Updates) et les extras Samsung connus ; selon la version de One UI,
le chrono apparaîtra dans la Now Bar ou « seulement » en notification live sur l'écran verrouillé.

## Développement

Kotlin + Jetpack Compose, `minSdk 26`, `targetSdk 36`. Build : `./gradlew assembleRelease`
(APK signé avec la clé debug pour pouvoir l'installer directement).

## Crédits

Dessins des exercices (`app/src/main/res/drawable-nodpi/ex_*.png`) : [Everkinetic](https://github.com/everkinetic/data)
par Greg Priday, licence [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). Adaptation : traits passés en
blanc sur fond transparent et recadrés en carré ; ces images adaptées restent sous CC BY-SA 4.0.

Schémas du corps (`app/src/main/res/drawable-nodpi/body_*.webp`) : rendus à partir des tracés de
[MuscleMap](https://github.com/Jsplice/MuscleMap) (`@musclemap/assets`), © Jsplice / MuscleMap contributors, licence MIT.

# Rep Counter

Compteur de répétitions ultra simple pour la salle, pensé pour les Samsung Galaxy (One UI).

## Ce que fait l'app

Trois onglets en bas de l'écran :

- **Minuteur** : minuteur de séries sans preset (séries, travail, repos ; derniers réglages gardés).
- **Presets** : liste de presets nommés, création, modification, suppression, bouton ▶ pour lancer.
  Un preset peut ajouter un temps de **préparation** avant la première série et un **temps avant l'exo suivant** après la dernière.
- **Chrono** : chronomètre simple (démarrer, pause, réinitialiser).

Pendant une séance : grand compte à rebours, anneau, « Série 1 / 4 » avec une pastille par série, Pause et Passer,
« Maintenir pour arrêter » avec une jauge rouge. Vibration à chaque changement de phase et **bips doux 3-2-1**
avant la fin de chaque phase (volume média, la musique continue).

- **Notification live** : « Série 1/4 » et le temps qui descend, avec Pause / Passer / Arrêter.
  Sur Android 16, demandée en *Live Update* (chip, Now Bar sur One UI 8) avec une barre segmentée.
- **Tuile « Minuteur »** du panneau rapide : « Série 1/4 » + temps restant. Appui : démarrer / pause.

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

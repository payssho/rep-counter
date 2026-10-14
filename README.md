# Rep Counter

Compteur de répétitions ultra simple pour la salle, pensé pour les Samsung Galaxy (One UI).

## Ce que fait l'app

Un minuteur de séries, rien de plus :

- **Réglages** : nombre de séries, durée de travail, durée de repos (les derniers réglages sont gardés).
- **Minuteur** : grand compte à rebours, anneau de progression, « Série 1 / 4 », Pause et Passer.
  Vibration + bip à chaque changement de phase, même écran verrouillé. Maintenir pour arrêter.
- **Notification live** : « Série 1/4 » et le temps qui descend, avec Pause / Passer / Arrêter.
  Sur Android 16, demandée en *Live Update* (chip, Now Bar sur One UI 8) avec une barre segmentée travail/repos.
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

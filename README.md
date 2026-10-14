# Rep Counter

Compteur de répétitions ultra simple pour la salle, pensé pour les Samsung Galaxy (One UI).

## Ce que fait l'app

- **Presets d'exercices** : nom, séries, reps, temps de repos. Ajout / modification / suppression.
- **Compteur de reps** : une grande zone à toucher pour +1, un bouton −1, « Série terminée ».
- **Repos automatique** après chaque série, avec vibration à la fin (même écran verrouillé), +30 s ou « Passer ».
- **Chrono de séance** qui démarre tout seul avec le premier exercice.
- **Notification live** : chrono qui défile sur l'écran verrouillé, avec boutons +1 rep / Série finie / Pause.
  - Android 16 : demande la promotion en *Live Update* (chip dans la barre d'état).
  - Samsung One UI : déclare la compatibilité *Live notifications* (Now Bar) et fournit les infos attendues.
- **Tuile « Chrono » du panneau rapide** : un appui démarre / met en pause, le temps s'affiche sous le nom.
  Appui long : ouvre l'app.

## Installer

1. Sur le téléphone, ouvre https://github.com/payssho/rep-counter/releases/tag/latest (connecté à GitHub) et télécharge `rep-counter.apk`.
2. Installe-le (autorise « sources inconnues » pour ton navigateur quand Android le demande).
3. Au premier lancement, accepte les notifications.
4. Dans l'app, touche **« Ajouter la tuile Chrono au panneau rapide »**, ou ajoute-la à la main via le crayon ✏️ du panneau.
5. Sur Android 16, si le bouton **« Autoriser l'affichage live »** apparaît, active l'option.

## Now Bar Samsung : ce qu'il faut savoir

Samsung n'a pas documenté publiquement l'API de la Now Bar, et sur One UI 7 elle était réservée à des apps partenaires.
L'app utilise la norme Android 16 (Live Updates) et les extras Samsung connus ; selon la version de One UI,
le chrono apparaîtra dans la Now Bar ou « seulement » en notification live sur l'écran verrouillé.

## Développement

Kotlin + Jetpack Compose, `minSdk 26`, `targetSdk 36`. Build : `./gradlew assembleRelease`
(APK signé avec la clé debug pour pouvoir l'installer directement).

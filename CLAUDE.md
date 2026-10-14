# Rep Counter

Application Android (Kotlin + Jetpack Compose) de comptage de répétitions, pensée pour les téléphones Samsung (Now Bar / notification live).

## Skills design

`.claude/skills/` contient une sélection des skills d'Emil Kowalski (github.com/emilkowalski/skills, commit 2d22863, licence MIT dans `LICENSE-emilkowalski`).
Ils sont écrits pour le web (CSS, Framer Motion). Sur cette app, appliquer les principes et traduire les valeurs en Compose :
- courbes `cubic-bezier(...)` → `CubicBezierEasing(...)` dans `tween(...)` ; ressorts → `spring(dampingRatio, stiffness)`
- `transition` / keyframes → `animate*AsState`, `AnimatedVisibility`, `AnimatedContent`, `updateTransition`
- `:active` / press → `interactionSource.collectIsPressedAsState()` + `graphicsLayer { scaleX/scaleY }`
- `prefers-reduced-motion` → réglage système « Supprimer les animations » (échelle d'animation à 0)

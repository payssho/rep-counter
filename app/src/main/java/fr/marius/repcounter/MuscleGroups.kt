package fr.marius.repcounter

/**
 * Groupes de MuscleMap travaillés par chaque exo (pour le schéma du récap, où tous les
 * muscles de la séance s'allument ensemble). Choisis à la main, primaire + secondaires.
 */
object MuscleGroups {
    private val byExercise: Map<String, Set<String>> = mapOf(
        "dc_barre" to setOf("CHEST", "TRICEPS", "SHOULDERS_FRONT"),
        "dc_machine" to setOf("CHEST", "TRICEPS", "SHOULDERS_FRONT"),
        "dc_halteres" to setOf("CHEST", "TRICEPS", "SHOULDERS_FRONT"),
        "di_halteres" to setOf("CHEST", "SHOULDERS_FRONT", "TRICEPS"),
        "di_machine" to setOf("CHEST", "SHOULDERS_FRONT", "TRICEPS"),
        "pec_deck" to setOf("CHEST"),
        "ecarte_poulie" to setOf("CHEST"),
        "ecarte_halteres" to setOf("CHEST"),
        "pompes" to setOf("CHEST", "TRICEPS", "SHOULDERS_FRONT", "CORE"),
        "dips" to setOf("CHEST", "TRICEPS"),
        "tirage_vertical" to setOf("LATS", "BICEPS", "RHOMBOIDS"),
        "tirage_vertical_machine" to setOf("LATS", "BICEPS", "RHOMBOIDS"),
        "tractions" to setOf("LATS", "BICEPS", "RHOMBOIDS"),
        "tirage_horizontal" to setOf("LATS", "RHOMBOIDS", "SHOULDERS_REAR", "BICEPS"),
        "rowing_machine" to setOf("LATS", "RHOMBOIDS", "SHOULDERS_REAR", "BICEPS"),
        "rowing_haltere" to setOf("LATS", "RHOMBOIDS", "SHOULDERS_REAR", "BICEPS"),
        "souleve_terre" to setOf("BACK_LOWER", "GLUTES", "HAMSTRINGS", "TRAPEZIUS"),
        "lombaires" to setOf("BACK_LOWER", "GLUTES"),
        "dev_epaules_machine" to setOf("SHOULDERS_FRONT", "SHOULDERS_SIDE", "TRICEPS"),
        "dev_militaire" to setOf("SHOULDERS_FRONT", "SHOULDERS_SIDE", "TRICEPS"),
        "dev_epaules_halteres" to setOf("SHOULDERS_FRONT", "SHOULDERS_SIDE", "TRICEPS"),
        "elev_laterales" to setOf("SHOULDERS_SIDE"),
        "elev_laterales_poulie" to setOf("SHOULDERS_SIDE"),
        "elev_laterales_machine" to setOf("SHOULDERS_SIDE"),
        "oiseau" to setOf("SHOULDERS_REAR", "RHOMBOIDS"),
        "face_pull" to setOf("SHOULDERS_REAR", "RHOMBOIDS", "TRAPEZIUS"),
        "curl_halteres" to setOf("BICEPS", "FOREARMS"),
        "curl_barre" to setOf("BICEPS", "FOREARMS"),
        "curl_poulie" to setOf("BICEPS", "FOREARMS"),
        "curl_machine" to setOf("BICEPS"),
        "ext_triceps_poulie" to setOf("TRICEPS"),
        "barre_front" to setOf("TRICEPS"),
        "ext_triceps_machine" to setOf("TRICEPS"),
        "squat" to setOf("QUADS", "GLUTES", "HAMSTRINGS"),
        "squat_smith" to setOf("QUADS", "GLUTES", "HAMSTRINGS"),
        "presse" to setOf("QUADS", "GLUTES"),
        "hack_squat" to setOf("QUADS", "GLUTES"),
        "leg_extension" to setOf("QUADS"),
        "leg_curl" to setOf("HAMSTRINGS"),
        "leg_curl_assis" to setOf("HAMSTRINGS"),
        "souleve_jambes_tendues" to setOf("HAMSTRINGS", "GLUTES", "BACK_LOWER"),
        "fentes" to setOf("QUADS", "GLUTES"),
        "hip_thrust" to setOf("GLUTES", "HAMSTRINGS"),
        "abducteurs" to setOf("ABDUCTORS", "GLUTES"),
        "adducteurs" to setOf("ADDUCTORS"),
        "mollets" to setOf("CALVES"),
        "mollets_presse" to setOf("CALVES"),
        "crunch_machine" to setOf("CORE"),
        "crunch_poulie" to setOf("CORE"),
        "crunch_sol" to setOf("CORE"),
        "releve_jambes" to setOf("CORE"),
        "gainage" to setOf("CORE", "OBLIQUES"),
        "gainage_lateral" to setOf("OBLIQUES", "CORE"),
        "tapis" to setOf("QUADS", "HAMSTRINGS", "GLUTES", "CALVES"),
        "velo" to setOf("QUADS", "GLUTES", "CALVES"),
        "elliptique" to setOf("QUADS", "HAMSTRINGS", "GLUTES", "CALVES"),
        "rameur" to setOf("LATS", "RHOMBOIDS", "QUADS", "GLUTES"),
        "escalier" to setOf("QUADS", "GLUTES", "CALVES"),
    )

    private val byMuscle: Map<Muscle, Set<String>> = mapOf(
        Muscle.PECS to setOf("CHEST"),
        Muscle.DOS to setOf("LATS", "RHOMBOIDS", "TRAPEZIUS", "BACK_LOWER"),
        Muscle.EPAULES to setOf("SHOULDERS_FRONT", "SHOULDERS_SIDE", "SHOULDERS_REAR"),
        Muscle.BICEPS to setOf("BICEPS"),
        Muscle.TRICEPS to setOf("TRICEPS"),
        Muscle.JAMBES to setOf("QUADS", "HAMSTRINGS", "GLUTES", "CALVES"),
        Muscle.ABDOS to setOf("CORE", "OBLIQUES"),
        Muscle.CARDIO to setOf("QUADS", "HAMSTRINGS", "GLUTES", "CALVES"),
    )

    fun forExercise(id: String): Set<String> =
        byExercise[id] ?: WorkoutStore.exercise(id)?.muscle?.let { byMuscle[it] } ?: emptySet()

    /** Nom français d'un groupe, pour les pastilles du récap. */
    fun label(group: String): String = when (group) {
        "CHEST" -> "Pectoraux"
        "TRICEPS" -> "Triceps"
        "SHOULDERS_FRONT" -> "Épaules avant"
        "SHOULDERS_SIDE" -> "Épaules côté"
        "SHOULDERS_REAR" -> "Épaules arrière"
        "LATS" -> "Grand dorsal"
        "RHOMBOIDS" -> "Rhomboïdes"
        "TRAPEZIUS" -> "Trapèzes"
        "BACK_LOWER" -> "Lombaires"
        "BICEPS" -> "Biceps"
        "FOREARMS" -> "Avant-bras"
        "QUADS" -> "Quadriceps"
        "HAMSTRINGS" -> "Ischio-jambiers"
        "GLUTES" -> "Fessiers"
        "CALVES" -> "Mollets"
        "ADDUCTORS" -> "Adducteurs"
        "ABDUCTORS" -> "Abducteurs"
        "CORE" -> "Abdos"
        "OBLIQUES" -> "Obliques"
        else -> group.lowercase().replaceFirstChar { it.uppercase() }
    }
}

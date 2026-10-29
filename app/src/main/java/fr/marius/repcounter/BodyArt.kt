package fr.marius.repcounter

/**
 * Schémas du corps (face et dos) avec les muscles travaillés en rouge.
 * Tracés des muscles : MuscleMap (https://github.com/Jsplice/MuscleMap, @musclemap/assets),
 * licence MIT. Rendus en images pour l'app : contours blancs, muscles au repos gris,
 * muscles travaillés rouges.
 */
private val exerciseBody: Map<String, Int> = mapOf(
    "dc_barre" to R.drawable.body_ex_dc_barre,
    "dc_machine" to R.drawable.body_ex_dc_machine,
    "dc_halteres" to R.drawable.body_ex_dc_halteres,
    "di_halteres" to R.drawable.body_ex_di_halteres,
    "di_machine" to R.drawable.body_ex_di_machine,
    "pec_deck" to R.drawable.body_ex_pec_deck,
    "ecarte_poulie" to R.drawable.body_ex_ecarte_poulie,
    "ecarte_halteres" to R.drawable.body_ex_ecarte_halteres,
    "pompes" to R.drawable.body_ex_pompes,
    "dips" to R.drawable.body_ex_dips,
    "tirage_vertical" to R.drawable.body_ex_tirage_vertical,
    "tirage_vertical_machine" to R.drawable.body_ex_tirage_vertical_machine,
    "tractions" to R.drawable.body_ex_tractions,
    "tirage_horizontal" to R.drawable.body_ex_tirage_horizontal,
    "rowing_machine" to R.drawable.body_ex_rowing_machine,
    "rowing_haltere" to R.drawable.body_ex_rowing_haltere,
    "souleve_terre" to R.drawable.body_ex_souleve_terre,
    "lombaires" to R.drawable.body_ex_lombaires,
    "dev_epaules_machine" to R.drawable.body_ex_dev_epaules_machine,
    "dev_militaire" to R.drawable.body_ex_dev_militaire,
    "dev_epaules_halteres" to R.drawable.body_ex_dev_epaules_halteres,
    "elev_laterales" to R.drawable.body_ex_elev_laterales,
    "elev_laterales_poulie" to R.drawable.body_ex_elev_laterales_poulie,
    "elev_laterales_machine" to R.drawable.body_ex_elev_laterales_machine,
    "oiseau" to R.drawable.body_ex_oiseau,
    "face_pull" to R.drawable.body_ex_face_pull,
    "curl_halteres" to R.drawable.body_ex_curl_halteres,
    "curl_barre" to R.drawable.body_ex_curl_barre,
    "curl_poulie" to R.drawable.body_ex_curl_poulie,
    "curl_machine" to R.drawable.body_ex_curl_machine,
    "ext_triceps_poulie" to R.drawable.body_ex_ext_triceps_poulie,
    "barre_front" to R.drawable.body_ex_barre_front,
    "ext_triceps_machine" to R.drawable.body_ex_ext_triceps_machine,
    "squat" to R.drawable.body_ex_squat,
    "squat_smith" to R.drawable.body_ex_squat_smith,
    "presse" to R.drawable.body_ex_presse,
    "hack_squat" to R.drawable.body_ex_hack_squat,
    "leg_extension" to R.drawable.body_ex_leg_extension,
    "leg_curl" to R.drawable.body_ex_leg_curl,
    "leg_curl_assis" to R.drawable.body_ex_leg_curl_assis,
    "souleve_jambes_tendues" to R.drawable.body_ex_souleve_jambes_tendues,
    "fentes" to R.drawable.body_ex_fentes,
    "hip_thrust" to R.drawable.body_ex_hip_thrust,
    "abducteurs" to R.drawable.body_ex_abducteurs,
    "adducteurs" to R.drawable.body_ex_adducteurs,
    "mollets" to R.drawable.body_ex_mollets,
    "mollets_presse" to R.drawable.body_ex_mollets_presse,
    "crunch_machine" to R.drawable.body_ex_crunch_machine,
    "crunch_poulie" to R.drawable.body_ex_crunch_poulie,
    "crunch_sol" to R.drawable.body_ex_crunch_sol,
    "releve_jambes" to R.drawable.body_ex_releve_jambes,
    "gainage" to R.drawable.body_ex_gainage,
    "gainage_lateral" to R.drawable.body_ex_gainage_lateral,
    "tapis" to R.drawable.body_ex_tapis,
    "velo" to R.drawable.body_ex_velo,
    "elliptique" to R.drawable.body_ex_elliptique,
    "rameur" to R.drawable.body_ex_rameur,
    "escalier" to R.drawable.body_ex_escalier,
)

/** Schéma d'un groupe musculaire (null = corps entier). */
fun muscleBody(m: Muscle?): Int = when (m) {
    Muscle.PECS -> R.drawable.body_m_pecs
    Muscle.DOS -> R.drawable.body_m_dos
    Muscle.EPAULES -> R.drawable.body_m_epaules
    Muscle.BICEPS -> R.drawable.body_m_biceps
    Muscle.TRICEPS -> R.drawable.body_m_triceps
    Muscle.JAMBES -> R.drawable.body_m_jambes
    Muscle.ABDOS -> R.drawable.body_m_abdos
    Muscle.CARDIO -> R.drawable.body_m_cardio
    null -> R.drawable.body_m_full
}

/** Schéma d'un exo : ses muscles précis s'ils sont connus, sinon ceux de son groupe. */
fun bodyFor(exerciseId: String): Int =
    exerciseBody[exerciseId] ?: muscleBody(WorkoutStore.exercise(exerciseId)?.muscle)

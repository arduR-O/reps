package app.reps.domain.model

/** Seeded starter exercise catalog installed once on an empty database. */
object DefaultExercises {
    /** Immutable starter exercise definition seeded on first launch. */
    data class Seed(
        val name: String,
        val category: String,
        val muscleGroup: MuscleGroup,
        val type: ExerciseType,
        val formCues: String,
    )

    val ALL: List<Seed> = listOf(
        Seed("Barbell Bench Press", "Chest", MuscleGroup.CHEST, ExerciseType.WEIGHT_REPS, "Retract scapulae, leg drive, touch lower sternum."),
        Seed("Incline Dumbbell Bench Press", "Chest", MuscleGroup.CHEST, ExerciseType.WEIGHT_REPS, "30° bench, 45° elbow tuck, controlled stretch at bottom."),
        Seed("Cable Fly", "Chest", MuscleGroup.CHEST, ExerciseType.WEIGHT_REPS, "Slight elbow bend, hug a barrel, pause at peak contraction."),
        Seed("Push ups", "Chest", MuscleGroup.CHEST, ExerciseType.BODYWEIGHT_REPS, "Rigid plank torso, chest to floor, full lockout."),
        Seed("Chest Dips", "Chest", MuscleGroup.CHEST, ExerciseType.BODYWEIGHT_REPS, "Lean torso forward 20°, shoulders down away from ears."),

        Seed("Lat Pulldown", "Back", MuscleGroup.BACK, ExerciseType.WEIGHT_REPS, "Depress shoulders first, drive elbows toward hips."),
        Seed("Pull-Ups", "Back", MuscleGroup.BACK, ExerciseType.BODYWEIGHT_REPS, "Dead hang start, chest toward bar, avoid kipping."),
        Seed("Barbell Row", "Back", MuscleGroup.BACK, ExerciseType.WEIGHT_REPS, "Hinge 45°, braced core, pull to lower ribs."),
        Seed("Seated Cable Row", "Back", MuscleGroup.BACK, ExerciseType.WEIGHT_REPS, "Protract on stretch, neutral spine, squeeze mid-back."),
        Seed("Dumbbell Shrug", "Back", MuscleGroup.BACK, ExerciseType.WEIGHT_REPS, "1s pause at top, straight vertical path, no neck jut."),

        Seed("Barbell Squat", "Legs", MuscleGroup.LEGS, ExerciseType.WEIGHT_REPS, "360° abdominal brace, knees track over toes, hip crease below knee."),
        Seed("Romanian Deadlift (RDL)", "Legs", MuscleGroup.LEGS, ExerciseType.WEIGHT_REPS, "Push hips straight back, lats tight, stop when hips stop moving."),
        Seed("Leg Press", "Legs", MuscleGroup.LEGS, ExerciseType.WEIGHT_REPS, "Keep lower back glued to pad, controlled 2s descent."),
        Seed("Lying Leg Curl", "Legs", MuscleGroup.LEGS, ExerciseType.WEIGHT_REPS, "Hips pressed into pad, dorsiflex ankles, slow eccentric."),
        Seed("Standing Calf Raise", "Legs", MuscleGroup.LEGS, ExerciseType.WEIGHT_REPS, "2s stretch at bottom to eliminate Achilles bounce."),

        Seed("Overhead Barbell Press", "Shoulders", MuscleGroup.SHOULDERS, ExerciseType.WEIGHT_REPS, "Squeeze glutes, tuck chin back, push head through at lockout."),
        Seed("Dumbbell Lateral Raise", "Shoulders", MuscleGroup.SHOULDERS, ExerciseType.WEIGHT_REPS, "Lead with elbows in scapular plane, stop at shoulder height."),
        Seed("Rear Delt Cable Fly", "Shoulders", MuscleGroup.SHOULDERS, ExerciseType.WEIGHT_REPS, "Sweep outward without pinching shoulder blades early."),

        Seed("Barbell Curl", "Biceps", MuscleGroup.BICEPS, ExerciseType.WEIGHT_REPS, "Upper arms pinned to sides, full extension at bottom."),
        Seed("Incline Dumbbell Curl", "Biceps", MuscleGroup.BICEPS, ExerciseType.WEIGHT_REPS, "Keep elbows behind torso throughout concentric."),
        Seed("Hammer Curl", "Biceps", MuscleGroup.BICEPS, ExerciseType.WEIGHT_REPS, "Neutral grip, zero torso swing."),

        Seed("Cable Tricep Pushdown", "Triceps", MuscleGroup.TRICEPS, ExerciseType.WEIGHT_REPS, "Elbows locked at ribs, flare rope slightly at lockout."),
        Seed("Overhead Tricep Extension", "Triceps", MuscleGroup.TRICEPS, ExerciseType.WEIGHT_REPS, "Ribs down, deep stretch behind head, elbows stable."),
        Seed("Dumbbell Skullcrusher", "Triceps", MuscleGroup.TRICEPS, ExerciseType.WEIGHT_REPS, "Angle upper arms 15° back to keep tension at top."),

        Seed("Hanging Leg Raise", "Abs", MuscleGroup.CORE, ExerciseType.BODYWEIGHT_REPS, "Posterior pelvic tilt—curl pelvis up, don't just swing thighs."),
        Seed("Plank", "Abs", MuscleGroup.CORE, ExerciseType.TIME, "Glutes clenched, elbows pulling toward toes."),

        Seed("Farmer Walk", "Cardio", MuscleGroup.CARDIO, ExerciseType.DISTANCE_TIME, "Tall chest, packed shoulders, quick short steps."),
        Seed("Running (Treadmill)", "Cardio", MuscleGroup.CARDIO, ExerciseType.DISTANCE_TIME, "Relaxed shoulders, midfoot landing under center of mass."),
        Seed("Stairmaster", "Cardio", MuscleGroup.CARDIO, ExerciseType.DISTANCE_TIME, "Light fingertip contact on rails—don't lean weight onto wrists."),
    )
}

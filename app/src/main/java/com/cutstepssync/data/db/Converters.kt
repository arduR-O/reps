package com.cutstepssync.data.db

import androidx.room.TypeConverter

class Converters {
    @TypeConverter
    fun fromExerciseType(type: ExerciseType): String = type.name

    @TypeConverter
    fun toExerciseType(value: String): ExerciseType =
        runCatching { ExerciseType.valueOf(value) }.getOrDefault(ExerciseType.WEIGHT_REPS)
}

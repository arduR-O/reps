# Keep WorkManager workers instantiated via reflection
-keep class com.cutstepssync.BackgroundSyncWorker { *; }
-keep class com.cutstepssync.StepsSyncWorker { *; }

# Keep Room database, entities, and DAOs
-keep class com.cutstepssync.data.db.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }

# Keep Health Connect client reflection hooks
-keep class androidx.health.connect.client.** { *; }
-dontwarn androidx.health.connect.client.**

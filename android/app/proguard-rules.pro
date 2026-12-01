# EventPulse ProGuard & R8 Optimization Rules (Android 16 / API 36)

# Keep Retrofit DTOs and API interfaces
-keepclassmembers class com.eventpulse.app.data.remote.** { *; }
-keep class com.eventpulse.app.data.remote.** { *; }
-keepattributes Signature,EnclosingMethod,InnerClasses
-keepattributes *Annotation*
-keep class kotlin.Metadata { *; }
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Keep Room Database entities and DAOs
-keepclassmembers class * {
    @androidx.room.Dao *;
    @androidx.room.Entity *;
}
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Keep Google Play Services ML Kit Text Recognition
-keep class com.google.mlkit.** { *; }
-keep interface com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**

# Keep Dagger Hilt & Hilt WorkManager factories
-keep class * extends dagger.hilt.internal.GeneratedComponentManager { *; }
-keep class androidx.hilt.work.** { *; }
-keep class androidx.work.WorkerParameters { *; }
-keepclassmembers class * {
    @dagger.hilt.android.HiltAndroidApp *;
    @dagger.hilt.android.AndroidEntryPoint *;
    @dagger.assisted.AssistedInject <init>(...);
}

# Keep WorkManager workers
-keep class * extends androidx.work.Worker { *; }
-keep class * extends androidx.work.CoroutineWorker { *; }

# Keep Alarm & Notification components
-keep class com.eventpulse.app.alarm.AlarmReceiver { *; }
-keep class com.eventpulse.app.alarm.BootReceiver { *; }
-keep class com.eventpulse.app.alarm.AlarmActivity { *; }
-keep class com.eventpulse.app.capture.EventNotificationListener { *; }

# Keep OkHttp & Retrofit rules
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**

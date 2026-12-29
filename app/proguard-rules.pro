# ProGuard / R8 rules for SteadyPace release builds

# Keep Room database generated implementations, entities, and SQL projection POJOs
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep class com.example.data.local.DailyLogRollingAverages { *; }
-keep class com.example.data.local.MealNameFrequency { *; }
-dontwarn androidx.room.paging.**

# Keep WorkManager CoroutineWorker subclasses instantiated via reflection
-keep public class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep Kotlin coroutines & OkHttp generic signatures
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn okhttp3.**
-dontwarn okio.**

# Strip verbose, debug, and info logs in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

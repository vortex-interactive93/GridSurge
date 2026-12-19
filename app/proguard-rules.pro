# Line Numbers & Source File Attributes
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, SourceFile, LineNumberTable

# kotlinx.serialization
-keep @kotlinx.serialization.Serializable class ** { *; }
-keepclassmembers class * {
    *** Companion;
}
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class **$serializer {
    *** INSTANCE;
}

# Persisted / serialized enums accessed via .valueOf()
-keep class com.example.gridsurge.audio.VoicePackId { *; }
-keep class com.example.gridsurge.features.adventure.model.RelicAbilityType { *; }
-keep class com.example.gridsurge.game.glitch.DailyGlitchTier { *; }
-keep class com.example.gridsurge.hub.model.GameMode { *; }
-keep class com.example.gridsurge.leaderboard.model.GameModeType { *; }

# Room & WorkManager (R8 Full Mode in AGP 9 strips <init>() unless explicitly kept)
-keep class * extends androidx.room.RoomDatabase {
    public <init>();
}
-keep class androidx.work.impl.WorkDatabase_Impl { *; }
-keep class androidx.work.** { *; }
-keep class * implements androidx.startup.Initializer {
    public <init>();
}
-keep class androidx.startup.InitializationProvider { *; }

# Preserve values()/valueOf() for all app enums
-keepclassmembers enum com.example.gridsurge.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Ktor / OkHttp / Supabase targeted reflection & missing optional JVM platform warnings
-dontwarn okhttp3.**
-dontwarn io.ktor.**
-dontwarn io.github.jan.supabase.**
-dontwarn org.slf4j.impl.StaticLoggerBinder
-keepclassmembers class io.github.jan.supabase.** { *; }

# BiliWave Android Release R8 / ProGuard Rules

# ------------------------------------------------------------------------------
# kotlinx.serialization
# ------------------------------------------------------------------------------
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep all @Serializable models and generated serializers in BiliWave
-keep,includedescriptorclasses class com.biliwave.**$$serializer { *; }
-keepclassmembers class com.biliwave.** {
    *** Companion;
}
-keepclasseswithmembers class com.biliwave.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}

# ------------------------------------------------------------------------------
# Room KMP & Bundled SQLite
# ------------------------------------------------------------------------------
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class * implements androidx.room.RoomDatabaseConstructor { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class androidx.sqlite.driver.bundled.** { *; }
-dontwarn androidx.room.**

# ------------------------------------------------------------------------------
# Media3 ExoPlayer & MediaSession
# ------------------------------------------------------------------------------
-keep class com.biliwave.core.player.BiliWavePlaybackService { *; }
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# ------------------------------------------------------------------------------
# Ktor / Coroutines / Ketch / Coil / Firebase
# ------------------------------------------------------------------------------
-keepattributes Signature, Exceptions
-dontwarn io.ktor.**
-dontwarn kotlinx.coroutines.**
-dontwarn org.slf4j.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**

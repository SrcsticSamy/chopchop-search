# Proguard rules for ChopChop Search

# Compose rules
-keepattributes *Annotation*
-dontwarn androidx.compose.**

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# AndroidX DataStore Preferences & Protobuf
-keepclassmembers class * extends androidx.datastore.preferences.core.Preferences {
    *;
}
-dontwarn androidx.datastore.**

# Keep models used across Flows and State
-keep class dev.chopchop.search.data.** { *; }
-keep class dev.chopchop.search.search.** { *; }
-keep class dev.chopchop.search.service.** { *; }

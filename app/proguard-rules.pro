# Proguard rules for ChopChop Search

# Compose rules
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# MapLibre trae sus propias reglas; estas son por seguridad.
-keep class org.maplibre.android.** { *; }
-dontwarn org.maplibre.android.**
# Kotlin coroutines / json
-dontwarn kotlinx.coroutines.**
-keep class app.leviatan.data.** { *; }

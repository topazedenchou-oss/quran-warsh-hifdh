# Règles ProGuard / R8 pour Quran Warsh Hifdh
-keep class com.warshhifdh.app.data.local.entity.** { *; }
-keep class com.warshhifdh.app.speech.WhisperEngine {
    native <methods>;
}
-dontwarn androidx.media3.**

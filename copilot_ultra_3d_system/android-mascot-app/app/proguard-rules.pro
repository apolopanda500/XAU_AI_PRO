# Google Filament 3D (natives preservados para o render do mascote)
-keep class com.google.android.filament.** { *; }
-keepclassmembers class * {
    native <methods>;
}

# R8: MediaPipe GenAI / protobuf / javapoet — apenas as anotações de compilação estão ausentes
# (a inferência de texto funciona sem elas em runtime)
-dontwarn com.google.protobuf.**
-dontwarn javax.lang.model.**
-dontwarn com.google.mediapipe.framework.image.**

# Classes de inferência de texto usadas pelo LocalOfflineLlmRunner
-keep class com.google.mediapipe.tasks.genai.llminference.** { *; }
-keep class com.google.protobuf.** { *; }

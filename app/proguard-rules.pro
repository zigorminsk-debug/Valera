-keepattributes *Annotation*
-keep class com.valera.** { *; }

# Vosk
-keep class org.vosk.** { *; }
-dontwarn org.vosk.**

# MediaPipe
-keep class com.google.mediapipe.** { *; }
-dontwarn com.google.mediapipe.**

# Retrofit / OkHttp / Gson
-keepattributes Signature
-keepattributes *Annotation*
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-dontwarn com.squareup.**

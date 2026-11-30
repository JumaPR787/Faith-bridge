# kotlinx.serialization: conserva los serializadores generados.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.faithbridge.v2.**$$serializer { *; }
-keepclassmembers class com.faithbridge.v2.** {
    *** Companion;
}
-keepclasseswithmembers class com.faithbridge.v2.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# ONNX Runtime usa JNI y reflexión sobre sus propias clases.
-keep class ai.onnxruntime.** { *; }

# Métodos nativos de RNNoise.
-keepclasseswithmembernames class com.faithbridge.v2.audio.dsp.RnNoise {
    native <methods>;
}

# Vosk usa JNA: las clases se enlazan por reflexión con la biblioteca nativa.
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-keep class org.vosk.** { *; }
-dontwarn java.awt.**

# Keep kotlinx.serialization models intact when minification is enabled later.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.lumen.tv.api.**$$serializer { *; }
-keepclassmembers class com.lumen.tv.api.** {
    *** Companion;
}
-keepclasseswithmembers class com.lumen.tv.api.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp optional platform TLS providers
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Keep Kotlin Serialization classes and serializers
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.umbraix.agent.data.**$$serializer { *; }
-keepclassmembers class com.umbraix.agent.data.** {
    *** Companion;
}
-keep class com.umbraix.agent.data.** { *; }

# Keep Tink / EncryptedSharedPreferences crypto providers
-dontwarn com.google.crypto.tink.**
-keep class com.google.crypto.tink.shaded.protobuf.** { *; }

# Kotlinx Serialization consumer rules handle general runtime reflection.
# Keep metadata attributes and our 4 @Serializable DTOs + Companion.serializer() explicitly.
-keepattributes *Annotation*, InnerClasses, EnclosingMethod, Signature
-dontnote kotlinx.serialization.AnnotationsKt

-keep,includedescriptorclasses class com.umbraix.agent.data.GeminiModelsResponse$$serializer { *; }
-keep,includedescriptorclasses class com.umbraix.agent.data.GeminiModelDto$$serializer { *; }
-keep,includedescriptorclasses class com.umbraix.agent.data.ChatMessage$$serializer { *; }
-keep,includedescriptorclasses class com.umbraix.agent.data.ChatSession$$serializer { *; }

-keepclassmembers class com.umbraix.agent.data.GeminiModelsResponse {
    *** Companion;
}
-keepclassmembers class com.umbraix.agent.data.GeminiModelDto {
    *** Companion;
}
-keepclassmembers class com.umbraix.agent.data.ChatMessage {
    *** Companion;
}
-keepclassmembers class com.umbraix.agent.data.ChatSession {
    *** Companion;
}

-keepclassmembers class com.umbraix.agent.data.*$Companion {
    public kotlinx.serialization.KSerializer serializer(...);
}

# Narrow optional compile-only dependency warnings
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn com.google.errorprone.annotations.**

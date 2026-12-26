# Keep Kotlinx Serialization generated serializers for backup schema
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.suji.app.data.backup.**$$serializer { *; }
-keepclassmembers class com.suji.app.data.backup.** {
    *** Companion;
}
-keepclasseswithmembers class com.suji.app.data.backup.** {
    kotlinx.serialization.KSerializer serializer(...);
}

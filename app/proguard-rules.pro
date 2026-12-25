# Keep Kotlinx Serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class app.hikviewtv.nvr.**$$serializer { *; }
-keepclassmembers class app.hikviewtv.nvr.** {
    *** Companion;
}

# Keep LibVLC JNI bindings
-keep class org.videolan.libvlc.** { *; }

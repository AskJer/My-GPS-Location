# Keep Kotlinx Serialization models in our app package
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class io.github.askjer.mygpslocation.model.**$$serializer { *; }
-keepclassmembers class io.github.askjer.mygpslocation.model.** {
    *** Companion;
}
-keepclasseswithmembers class io.github.askjer.mygpslocation.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class io.github.askjer.mygpslocation.network.**$$serializer { *; }
-keepclassmembers class io.github.askjer.mygpslocation.network.** {
    *** Companion;
}
-keepclasseswithmembers class io.github.askjer.mygpslocation.network.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class io.github.askjer.mygpslocation.export.**$$serializer { *; }
-keepclassmembers class io.github.askjer.mygpslocation.export.** {
    *** Companion;
}
-keepclasseswithmembers class io.github.askjer.mygpslocation.export.** {
    kotlinx.serialization.KSerializer serializer(...);
}

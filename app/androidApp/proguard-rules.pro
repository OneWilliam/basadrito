# Reglas de R8 para la compilación release de Basadrito.

# Trazas legibles sin exponer el código fuente original.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Kotlinx Serialization: la navegación y los modelos locales resuelven serializadores por nombre.
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class org.basadrito.app.**$$serializer { *; }
-keepclassmembers class org.basadrito.app.** {
    *** Companion;
}
-keepclasseswithmembers class org.basadrito.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# SceneView y Filament se comunican con JNI y cargan el modelo/entorno por nombre.
-keep class io.github.sceneview.** { *; }
-keep class com.google.android.filament.** { *; }

# Tink (androidx.security:security-crypto) solo usa estas anotaciones en compilación.
-dontwarn com.google.errorprone.annotations.**

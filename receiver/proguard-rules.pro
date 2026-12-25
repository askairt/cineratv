# ProGuard/R8 rules for the Cinera TV receiver release build.
#
# Debug builds are not minified. The receiver has no dynamically loaded plugins;
# these rules only cover reflection/JNI used by its own dependencies.

# Keep runtime annotations and generic signatures: kotlinx.serialization and
# Media3 inspect annotations/type parameters reflectively.
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Native entry points, if any dependency adds JNI, are resolved by symbol name.
-keepclasseswithmembernames class * {
    native <methods>;
}

# ---------------------------------------------------------------------------
# kotlinx.serialization
# ---------------------------------------------------------------------------
# CastProtocol messages and ReceiverStore models are @Serializable. Generated
# serializers/companions are looked up reflectively by KClass.serializerOrNull().
-keep,includedescriptorclasses class io.github.askairt.cineratv.**$$serializer { *; }
-keepclassmembers class io.github.askairt.cineratv.** {
    *** Companion;
}
-keepclasseswithmembers class io.github.askairt.cineratv.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# ---------------------------------------------------------------------------
# Media3 / Java-WebSocket / SLF4J
# ---------------------------------------------------------------------------
# Media3 ships its own consumer rules for reflective renderer/media-source
# constructors. Java-WebSocket logs through SLF4J 1.7 (bound to slf4j-nop at
# runtime); silence optional-dependency warnings from those jars.
-dontwarn org.slf4j.**
-dontwarn org.java_websocket.**
-dontwarn org.eclipse.jetty.**
-dontwarn javax.servlet.**

# ProGuard/R8 rules for Cinera TV release builds.
#
# Debug builds are not minified. Release builds run R8 (full mode) and resource
# shrinking, so everything below protects code that is reached by name at
# runtime rather than by static references.

# Keep runtime annotations and generic signatures: Jackson, kotlinx.serialization
# and Room inspect annotations/type parameters reflectively.
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# JNI entry points (NextLib FFmpeg, libtorrent4j) are resolved by symbol name
# from native code, so their Java method names must not be obfuscated.
-keepclasseswithmembernames class * {
    native <methods>;
}

# ---------------------------------------------------------------------------
# Vendored CloudStream extension API (library/) and host compatibility layer
# ---------------------------------------------------------------------------
# Installed .cs3 extensions are precompiled dex files loaded through a
# PathClassLoader with the app class loader as parent. They link against the
# host's com.lagradost.* classes by their original binary names, subclass
# providers/extractors and call internal helpers, so the whole API surface must
# keep its names and signatures. This also covers com.lagradost.api.*,
# com.lagradost.nicehttp.* and the host's com.lagradost.cloudstream3.* classes.
-keep class com.lagradost.** { *; }
-dontwarn com.lagradost.**

# ---------------------------------------------------------------------------
# Libraries that .cs3 extensions compile against and resolve from the host
# ---------------------------------------------------------------------------
# The bundled MegaProvider.cs3 (and other extensions from online repositories)
# reference these host classes directly from their dex, and Jackson/Rhino use
# reflection internally. Renaming or removing them breaks plugin loading or
# extension serialization/JS execution.
-keep class kotlin.** { *; }
-keep class kotlinx.coroutines.** { *; }
-keep class kotlinx.serialization.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keep class com.google.gson.** { *; }
-keep class org.mozilla.javascript.** { *; }
-keep class org.jsoup.** { *; }
-keep class okhttp3.** { *; }
-keep class okio.** { *; }
-dontwarn com.fasterxml.jackson.**
-dontwarn com.google.gson.**
-dontwarn org.mozilla.javascript.**
-dontwarn org.jsoup.**
-dontwarn javax.script.**

# ---------------------------------------------------------------------------
# kotlinx.serialization
# ---------------------------------------------------------------------------
# @Serializable classes call generated serializers and companions reflectively
# through serializersModule / KClass.serializerOrNull(). The library's own
# com.lagradost.* models are already kept above; these rules cover app and
# cast-protocol models.
-keep,includedescriptorclasses class io.github.askairt.cineratv.**$$serializer { *; }
-keepclassmembers class io.github.askairt.cineratv.** {
    *** Companion;
}
-keepclasseswithmembers class io.github.askairt.cineratv.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# ---------------------------------------------------------------------------
# libtorrent4j (SWIG JNI)
# ---------------------------------------------------------------------------
# The native libtorrent_jni library looks up SWIG classes, constants and method
# signatures by their original names.
-keep class org.libtorrent4j.swig.libtorrent_jni { *; }
-keep class org.libtorrent4j.swig.** { *; }
-dontwarn org.libtorrent4j.**

# ---------------------------------------------------------------------------
# NextLib Media3 FFmpeg extension
# ---------------------------------------------------------------------------
# The FFmpeg decoders are instantiated by NextRenderersFactory and call into
# libmedia3ext.so; keep the small extension surface intact.
-keep class io.github.anilbeesetti.nextlib.** { *; }

# ---------------------------------------------------------------------------
# Media3 / Room / OkHttp / Compose / Coil
# ---------------------------------------------------------------------------
# Media3, Room, OkHttp and Compose ship their own consumer ProGuard rules in
# their AAR/JAR artifacts; only the missing-class warnings that matter for
# optional integrations are silenced here.
-dontwarn org.schabi.newpipe.**
-dontwarn io.ktor.**
-dontwarn com.fleeksoft.ksoup.**
-dontwarn dev.whyoleg.cryptography.**

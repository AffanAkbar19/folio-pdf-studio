# Folio PDF Studio - Production Release R8 / ProGuard Rules
# Disable slow interprocedural CFG optimization across huge BouncyCastle/PDFBox/Icons graphs
# while keeping class & resource shrinking fast and completely reflection-safe.
-dontoptimize

# Keep all Folio data, Room entities, DAOs, database implementation, and serialization models
-keep class com.foliopdf.core.data.local.** { *; }
-keep class com.foliopdf.core.data.model.** { *; }
-keep class com.foliopdf.core.data.repository.DocumentVaultLockRecord { *; }
-keep class com.foliopdf.core.pdfengine.** { *; }
-keep class com.foliopdf.feature.ai.** { *; }

# Keep Room & SQLite generated implementations and constructors
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-dontwarn androidx.room.paging.**

# Keep Hilt & ViewModel entry points
-keep class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keep class dagger.hilt.** { *; }

# Keep PDFBox-Android, FontBox, Harmony & all internal resources/reflection classes
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-keep class com.tom_roush.harmony.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.tom_roush.fontbox.**
-dontwarn com.tom_roush.harmony.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn javax.xml.**
-dontwarn org.w3c.dom.**

# Keep BouncyCastle JCE provider & CMS/X.509 cryptographic classes
-keep class org.bouncycastle.jce.provider.** { *; }
-keep class org.bouncycastle.jcajce.provider.** { *; }
-keep class org.bouncycastle.cms.** { *; }
-keep class org.bouncycastle.cert.** { *; }
-keep class org.bouncycastle.operator.** { *; }
-keep class org.bouncycastle.asn1.** { *; }
-dontwarn org.bouncycastle.**

# Keep Google ML Kit & GMS entrypoints
-keep class com.google.mlkit.vision.text.** { *; }
-keep class com.google.mlkit.vision.documentscanner.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**

# Keep CameraX
-keep class androidx.camera.** { *; }
-keep class * implements androidx.camera.core.impl.Quirk { *; }

# Keep Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.foliopdf.**$$serializer { *; }
-keepclassmembers class com.foliopdf.** {
    *** Companion;
}
-keepclasseswithmembers class com.foliopdf.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**

# Keep Google Tink (Android Keystore + StreamingAead + Aead) & Biometric
-keep class com.google.crypto.tink.** { *; }
-dontwarn com.google.crypto.tink.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-keep class androidx.biometric.** { *; }

# Strip verbose, debug, and info log statements from release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Preserve line numbers for crash diagnostics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# NewPipeExtractor uses Rhino (JavaScript engine) to solve stream signatures.
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-keep class org.schabi.newpipe.extractor.** { *; }
-dontwarn org.mozilla.javascript.**
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn com.google.re2j.**
-dontwarn jdk.dynalink.**
-dontwarn org.jspecify.annotations.**
-dontwarn javax.annotation.**

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class com.cadentelite.cadence.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}

# Protocol buffers used by NewPipeExtractor
-keep class * extends com.google.protobuf.GeneratedMessageLite { *; }

# Obfuscation: flatten packages, hide source names, drop debug logging.
-repackageclasses ''
-allowaccessmodification
-overloadaggressively
-renamesourcefileattribute x
-keepattributes SourceFile,LineNumberTable
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
# Widgets and services are named in the manifest; enums are stored in settings by name.
-keepclassmembers enum com.cadentelite.cadence.** { *; }

# LiveKit voice: WebRTC is called from native code and the protocol classes are read by reflection.
-keep class livekit.** { *; }
-keep class io.livekit.** { *; }
-dontwarn org.webrtc.**
-dontwarn livekit.**

# Passkeys: the Play services provider is loaded by name.
-keep class androidx.credentials.playservices.** { *; }

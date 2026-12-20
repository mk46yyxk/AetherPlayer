# AetherPlayer R8 / ProGuard Production Rules
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Kotlinx Serialization & Navigation Compose Routes
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-keep,includedescriptorclasses class com.aether.player.core.model.**$$serializer { *; }
-keepclassmembers class com.aether.player.core.model.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.aether.player.core.domain.util.**$$serializer { *; }
-keepclassmembers class com.aether.player.core.domain.util.** {
    *** Companion;
}
-keep class com.aether.player.navigation.** { *; }

# MediaSessionService & Glance AppWidget reflection entrypoints
-keep class com.aether.player.core.playermedia3.service.** { *; }
-keep class com.aether.player.widget.** { *; }

# Native JNI wrappers (libmpv, TagLib, NextLib)
-keep class dev.jdtech.mpv.** { *; }
-keep class com.kyant.taglib.** { *; }
-keep class io.github.anilbeesetti.nextlib.** { *; }

# SMBJ, MBassador event bus (uses reflection on @Handler & ReflectiveHandlerInvocation), & BouncyCastle crypto
-keep class com.hierynomus.** { *; }
-keep class net.engio.mbassy.** { *; }
-keep class org.bouncycastle.crypto.** { *; }
-dontwarn com.hierynomus.**
-dontwarn net.engio.mbassy.**
-dontwarn org.bouncycastle.**
-dontwarn javax.naming.**
-dontwarn javax.security.auth.kerberos.**
-dontwarn org.ietf.jgss.**
-dontwarn org.slf4j.**
-dontwarn java.lang.management.**
-dontwarn javax.el.**

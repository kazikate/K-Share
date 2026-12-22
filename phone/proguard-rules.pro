# Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.**

# Shizuku & Hidden API / Binder IPC
-keep class rikka.shizuku.** { *; }
-keep interface rikka.shizuku.** { *; }
-keep class moe.shizuku.server.** { *; }
-dontwarn rikka.shizuku.**
-dontwarn moe.shizuku.**

# CameraX & ZXing
-keep class androidx.camera.** { *; }
-keep class com.google.zxing.** { *; }
-dontwarn androidx.camera.**

# Haze & Graphics Shapes
-keep class dev.chrisbanes.haze.** { *; }
-dontwarn dev.chrisbanes.haze.**
-keep class androidx.graphics.shapes.** { *; }

# Google Play Services (Nearby & Wearable)
-keep class com.google.android.gms.nearby.** { *; }
-keep class com.google.android.gms.wearable.** { *; }
-dontwarn com.google.android.gms.**

# AndroidKeyStore / Local TLS KeyManager
-keep class * extends javax.net.ssl.X509ExtendedKeyManager { *; }
-keepclassmembers class * extends javax.net.ssl.X509ExtendedKeyManager { *; }

# Kotlin / Java 8+ uyarılarını sustur
-dontwarn java.lang.invoke.**
-dontwarn javax.annotation.**

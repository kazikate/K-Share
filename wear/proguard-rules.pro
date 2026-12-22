# Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.**

# Wear OS Ambient / Ongoing Activity & Graphics Shapes
-keep class androidx.wear.** { *; }
-keep class androidx.graphics.shapes.** { *; }
-dontwarn androidx.wear.**

# Google Play Services (Nearby & Wearable)
-keep class com.google.android.gms.nearby.** { *; }
-keep class com.google.android.gms.wearable.** { *; }
-dontwarn com.google.android.gms.**

# ZXing & AndroidKeyStore / Local TLS KeyManager
-keep class com.google.zxing.** { *; }
-keep class * extends javax.net.ssl.X509ExtendedKeyManager { *; }
-keepclassmembers class * extends javax.net.ssl.X509ExtendedKeyManager { *; }

# Kotlin / Java 8+ uyarılarını sustur
-dontwarn java.lang.invoke.**
-dontwarn javax.annotation.**

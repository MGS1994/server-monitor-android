# Keep Kotlin/Compose and widget classes intact for release minification
-keep class com.example.servermonitor.widget.** { *; }
-keep class com.example.servermonitor.data.local.** { *; }
-keep class com.example.servermonitor.data.model.** { *; }
-keep class com.example.servermonitor.notifications.BackgroundHealthWorker { *; }
-keepattributes *Annotation*

# JSch loads cipher, KEX, MAC, and signature implementations via Class.forName
-keep class com.jcraft.jsch.** { *; }
-dontwarn com.jcraft.jsch.**

# QR scanner & Biometric
-keep class com.journeyapps.barcodescanner.** { *; }
-keep class com.google.zxing.** { *; }
-keep class androidx.biometric.** { *; }

# Tink / security-crypto compile-time annotations
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

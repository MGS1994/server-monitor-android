# Keep Kotlin/Compose and widget classes intact for release minification
-keep class com.example.servermonitor.widget.** { *; }
-keepattributes *Annotation*

# Tink / security-crypto compile-time annotations
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

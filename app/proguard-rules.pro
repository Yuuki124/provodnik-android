# Правила ProGuard/R8 по умолчанию не используются (isMinifyEnabled = false).
# При включении минификации сохраните классы jcifs-ng и BouncyCastle.
-keep class jcifs.** { *; }
-keep class org.bouncycastle.** { *; }
-dontwarn javax.servlet.**
-dontwarn com.sun.security.jgss.**

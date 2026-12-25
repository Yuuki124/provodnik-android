# Правила R8 для release-сборки.
# jcifs-ng и BouncyCastle используют reflection/ServiceLoader — сохраняем их полностью.
-keep class jcifs.** { *; }
-keep class org.bouncycastle.** { *; }
-keep class org.slf4j.** { *; }
-keep class com.google.zxing.** { *; }

-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, Exceptions

-dontwarn javax.servlet.**
-dontwarn javax.naming.**
-dontwarn javax.security.auth.**
-dontwarn com.sun.security.jgss.**
-dontwarn org.ietf.jgss.**
-dontwarn org.slf4j.**
-dontwarn org.bouncycastle.**

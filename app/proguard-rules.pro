# Persisted models are (de)serialized with kotlinx.serialization.
-keep class com.tlrecord.app.data.** { *; }
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.**

# OkHttp optional platform integrations.
-dontwarn okhttp3.internal.platform.**
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**

# Samsung In-App Purchase talks to Galaxy Store over AIDL.
-keep class com.samsung.android.iap.** { *; }
-keep class com.samsung.android.sdk.iap.lib.** { *; }
-dontwarn com.samsung.android.sdk.iap.**

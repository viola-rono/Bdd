# Telefam R8 Hardening & Obfuscation Rules

# Aggressive obfuscation & flat package repackaging
-repackageclasses 't'
-allowaccessmodification
-overloadaggressively
-mergeinterfacesaggressively
-optimizationpasses 5

# Strip debug metadata & source paths in release builds
-renamesourcefileattribute SourceFile
-keepattributes Signature,*Annotation*

# Strip all logging calls in release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int i(...);
    public static int w(...);
    public static int d(...);
    public static int e(...);
    public static int wtf(...);
}

# JNI native core engine bridge
-keepclasseswithmembernames,includedescriptorclasses class com.telefam.company.app.engine.TelefamNativeBridge {
    native <methods>;
}

# Moshi JSON models (code-generated adapters)
-keep class com.telefam.company.app.data.remote.* { *; }
-keepclassmembers class com.telefam.company.app.data.remote.* {
    <fields>;
    <init>(...);
}
-keep class com.squareup.moshi.** { *; }
-dontwarn okio.**

# Retrofit & OkHttp
-keepattributes Exceptions,InnerClasses,Signature,Deprecated,EnclosingMethod
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn retrofit2.**
-dontwarn okhttp3.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Credential Manager & Google Identity
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn androidx.credentials.**

# Room Offline-First Chat Persistence
-keep class com.telefam.company.app.data.local.** { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>(...);
}

# Signal Protocol E2EE & Curve25519
-keep class org.whispersystems.** { *; }
-keep class com.google.protobuf.** { *; }
-dontwarn org.whispersystems.**
-dontwarn com.google.protobuf.**

# FCM & Direct Reply Notification Components
-keep class com.telefam.company.app.notifications.** { *; }
-dontwarn com.google.firebase.**


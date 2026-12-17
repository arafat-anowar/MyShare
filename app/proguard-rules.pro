# PhotoSync release ProGuard / R8 rules

-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod

-keep,includedescriptorclasses class com.photosync.shared.protocol.** { *; }
-keep,includedescriptorclasses class com.photosync.android.sync.SyncPreferences { *; }
-keep,includedescriptorclasses class com.photosync.android.security.PairedPcCredentials { *; }

-keep class * extends androidx.room.RoomDatabase
-keep class com.photosync.android.data.** { *; }

# Silence harmless desktop/optional JDK references from Netty/Ktor/OkHttp/MLKit
-dontwarn org.slf4j.**
-dontwarn javax.naming.**
-dontwarn javax.management.**
-dontwarn java.lang.invoke.**
-dontwarn sun.misc.Unsafe

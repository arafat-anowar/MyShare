# PhotoSync release ProGuard / R8 rules

-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod

-keep,includedescriptorclasses class com.photosync.shared.protocol.** { *; }
-keep,includedescriptorclasses class com.photosync.android.sync.** { *; }
-keep,includedescriptorclasses class com.photosync.android.security.** { *; }
-keep,includedescriptorclasses class com.photosync.android.pairing.** { *; }
-keep,includedescriptorclasses class com.photosync.android.ai.** { *; }

-keep class * extends androidx.room.RoomDatabase
-keep class com.photosync.android.data.** { *; }
-keep class com.google.mlkit.vision.barcode.** { *; }
-keep class androidx.camera.** { *; }

# Keep kotlinx.serialization runtime & generated serializers intact under R8
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keepclassmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}

# Silence harmless desktop/optional JDK references from Netty/Ktor/OkHttp/MLKit
-dontwarn org.slf4j.**
-dontwarn javax.naming.**
-dontwarn javax.management.**
-dontwarn java.lang.invoke.**
-dontwarn sun.misc.Unsafe

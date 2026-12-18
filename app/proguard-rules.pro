# PhotoSync release ProGuard / R8 rules

-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod

-keep,includedescriptorclasses class com.photosync.shared.protocol.** { *; }
-keep,includedescriptorclasses class com.veylco.photosync.sync.** { *; }
-keep,includedescriptorclasses class com.veylco.photosync.security.** { *; }
-keep,includedescriptorclasses class com.veylco.photosync.pairing.** { *; }
-keep,includedescriptorclasses class com.veylco.photosync.ai.** { *; }

-keep class * extends androidx.room.RoomDatabase
-keep class com.veylco.photosync.data.** { *; }

# Keep ML Kit ComponentRegistrar no-arg constructors instantiated reflectively by ComponentDiscovery
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    <init>();
}
-keep class com.google.mlkit.common.internal.CommonComponentRegistrar {
    <init>();
}
-keep class com.google.mlkit.vision.barcode.internal.BarcodeRegistrar {
    <init>();
}
-keep class com.google.mlkit.vision.common.internal.VisionCommonRegistrar {
    <init>();
}

# Keep kotlinx.serialization runtime & generated serializers intact under R8
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}

# Silence harmless desktop/optional JDK references from Netty/Ktor/OkHttp/MLKit
-dontwarn org.slf4j.**
-dontwarn javax.naming.**
-dontwarn javax.management.**
-dontwarn java.lang.invoke.**
-dontwarn sun.misc.Unsafe

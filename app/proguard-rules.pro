# Avante AC8257 Launcher ProGuard / R8 Rules

# Preserve generic signatures, annotations, exceptions, and readable stack traces
-keepattributes *Annotation*, Signature, Exceptions, InnerClasses, SourceFile, LineNumberTable
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-renamesourcefileattribute SourceFile

# Keep Manifest entry points (Launcher Activity & NotificationListenerService)
-keep public class com.avante.launcher.MainActivity { *; }
-keep public class com.avante.launcher.data.media.MediaNotificationListener { *; }

# Keep Custom Views (inflated from XML layouts & driven by Canvas / controllers)
-keep public class com.avante.launcher.ui.home.SpeedometerView { *; }
-keep public class com.avante.launcher.ui.home.MarchShowcaseView { *; }
-keep public class com.avante.launcher.ui.home.VolumeRailView { *; }
-keepclassmembers class * extends android.view.View {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}

# Keep kotlinx.serialization generated serializers, companions, and models
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.avante.launcher.**$$serializer { *; }
-keepclassmembers class com.avante.launcher.** {
    *** Companion;
}
-keepclasseswithmembers class com.avante.launcher.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers enum com.avante.launcher.data.model.WeatherCondition {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep Retrofit, Kotlin Coroutines suspend APIs, and OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-if interface * {
    @retrofit2.http.* <methods>;
}
-keep,allowobfuscation interface <1>
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation

# Keep Room database, entities, and DAOs
-keep class * extends androidx.room.RoomDatabase
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-dontwarn androidx.room.paging.**

# Keep Coil image loading entry points
-keep class coil.ImageLoader { *; }
-keep class coil.ImageLoader$Builder { *; }
-keep class coil.request.ImageRequest { *; }
-keep class coil.request.ImageRequest$Builder { *; }
-keep class * implements coil.util.Logger { *; }
-dontwarn coil.**

# Keep AndroidX Palette color extraction classes
-keep class androidx.palette.graphics.Palette { *; }
-keep class androidx.palette.graphics.Palette$Builder { *; }
-keep class androidx.palette.graphics.Palette$Swatch { *; }

# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep @Keep-annotated classes/members (including Firestore models) and WebView JS interfaces
-keep class androidx.annotation.Keep
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.example.data.UserTrackerConfig { *; }
-keep class com.example.data.VehicleCloudConfig { *; }
-keep class com.example.data.SavedPortal { *; }
-keep class com.example.data.GpsTrackLog { *; }
-keep class com.example.data.NotificationHistoryCloudRecord { *; }
-keep class com.example.data.GlobalNoticeConfig { *; }
-keep class com.example.data.FleetVehicle { *; }

# Keep Android component entry points & WorkManager workers intact in release builds
-keep public class com.example.MoveOnApplication { *; }
-keep public class com.example.MainActivity { *; }
-keep public class com.example.data.FleetMonitorService { *; }
-keep public class com.example.data.FleetAlertJobService { *; }
-keep public class com.example.data.FleetMonitorRestartReceiver { *; }
-keep public class com.example.data.MoveOnFirebaseMessagingService { *; }
-keep public class com.example.data.FleetAlertRetryWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keepclassmembers class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep Coroutines service loaders & Credential Manager Google Play Services provider
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keep class com.example.data.** { *; }
-keep class kotlinx.coroutines.android.** { *; }
-keep class androidx.credentials.** { *; }
-keep class androidx.credentials.playservices.** { *; }
-keep class com.google.android.gms.common.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# Keep enum values() and valueOf(String) for persisted cache/preferences serialization
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep AndroidX Startup initializers, Firebase registrars, Room DBs, and DataStore protobuf models
-keep class * implements androidx.startup.Initializer {
    <init>(...);
    *;
}
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    <init>(...);
    *;
}
-keep class * extends androidx.room.RoomDatabase {
    <init>(...);
    *;
}
-keep class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    *;
}
-keep class androidx.datastore.preferences.** { *; }
-keep class * implements kotlinx.coroutines.internal.MainDispatcherFactory { *; }
-keep class * implements kotlinx.coroutines.CoroutineExceptionHandler { *; }

# Library consumer ProGuard rules from Firebase, GMS, Credentials, DataStore, and Coroutines
# are automatically merged by AGP; suppress harmless compile-time optional warnings.
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn kotlinx.coroutines.**




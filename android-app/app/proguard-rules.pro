# DisasterConnect R8 / ProGuard Rules

-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# --- Kotlin & Kotlinx Serialization ---
-keepattributes *Annotation*
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keepclasseswithmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keep,includedescriptorclasses class *$$serializer {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class **$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}

# --- DisasterConnect DTOs, Room Entities, Domain Models & Offline P2P Payloads ---
-keep class com.disasterconnect.data.remote.dto.** { *; }
-keep class com.disasterconnect.data.local.entity.** { *; }
-keep class com.disasterconnect.domain.model.** { *; }
-keep class com.disasterconnect.core.offline.** { *; }

# --- Retrofit / OkHttp / Okio ---
-keep interface com.disasterconnect.data.remote.api.** { *; }
-keepclasseswithmembers interface * {
    @retrofit2.http.* <methods>;
}
-keepattributes Exceptions,Signature,InnerClasses,EnclosingMethod
-keep class retrofit2.** { *; }
-dontwarn retrofit2.**
-dontwarn okhttp3.**
-dontwarn okio.**
-keepclassmembers class okhttp3.internal.publicsuffix.PublicSuffixDatabase {
    public static okhttp3.internal.publicsuffix.PublicSuffixDatabase get();
}

# --- Room Database ---
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *
-keepclassmembers class * {
    @androidx.room.* <methods>;
}

# --- Socket.IO & Engine.IO ---
-keep class io.socket.** { *; }
-dontwarn io.socket.**
-dontwarn org.json.**

# --- osmdroid (OpenStreetMap) ---
-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**

# --- Firebase Messaging & Google Play Services (Location / Nearby) ---
-keep class com.disasterconnect.core.notifications.** { *; }
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**

# --- Android / Compose Debug-Only Tooling Warnings ---
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn javax.annotation.**

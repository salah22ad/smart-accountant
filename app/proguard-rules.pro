# Smart Accountant ProGuard / R8 Rules
-keepattributes Signature,*Annotation*,EnclosingMethod,InnerClasses,SourceFile,LineNumberTable

# --- Room Entities, Relations, Models & DAOs ---
-keep class com.hpp.accountantpro.data.entities.** { *; }
-keep class com.hpp.accountantpro.data.models.** { *; }
-keep class com.hpp.accountantpro.data.relations.** { *; }
-keep class com.hpp.accountantpro.data.enums.** { *; }
-keep class com.hpp.accountantpro.data.dao.DashboardDao$* { *; }
-keep class com.hpp.accountantpro.data.dao.ReportsDao$* { *; }
-keep class com.hpp.accountantpro.data.dao.PartnerDao$* { *; }
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# --- Gson Serialization & TypeToken (R8 Full Mode Safe) ---
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# --- Firebase Realtime Database ---
-keepclassmembers class * {
    @com.google.firebase.database.PropertyName <fields>;
    @com.google.firebase.database.PropertyName <methods>;
}

# --- MPAndroidChart ---
-keep class com.github.mikephil.charting.** { *; }
-dontwarn io.realm.**

# --- Glide ---
-keep public class * implements com.bumptech.glide.module.GlideModule
-keep class * extends com.bumptech.glide.module.AppGlideModule { <init>(...); }
-keep public enum com.bumptech.glide.load.ImageHeaderParser$** { **[] $VALUES; public *; }

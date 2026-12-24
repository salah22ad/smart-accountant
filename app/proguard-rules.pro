# R8 High-Obfuscation - Safi Pro (قواعد منقولة عن تطبيق الدفتر 90%+)
-dontusemixedcaseclassnames
-allowaccessmodification
-repackageclasses 'c.h.d'
-overloadaggressively

-keepattributes Signature,*Annotation*,EnclosingMethod,InnerClasses,SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# --- Room: الحد الأدنى (القواعد الأساسية مدمجة في room-runtime) ---
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# --- الكيانات: المُنشئات فقط + حقول Gson المسمّاة (الأسماء تُموَّه) ---
-keepclassmembers class com.hpp.accountantpro.data.entities.** { public <init>(); }
-keepclassmembers,allowobfuscation class com.hpp.accountantpro.data.entities.** {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keepclassmembers class com.hpp.accountantpro.data.models.** { public <init>(); }
-keepclassmembers,allowobfuscation class com.hpp.accountantpro.data.models.** {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keepclassmembers class com.hpp.accountantpro.data.relations.** { public <init>(); }
-keepclassmembers,allowobfuscation class com.hpp.accountantpro.data.relations.** {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keep class com.google.gson.reflect.TypeToken { *; }
-keep,allowobfuscation class * extends com.google.gson.reflect.TypeToken

# --- Firestore: PropertyName (نسخة Firestore لا RTDB) ---
-keepclassmembers class com.hpp.accountantpro.data.** {
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
}

# --- Serializable / ViewBinding / WorkManager / JS ---
-keepclassmembers class com.hpp.accountantpro.** implements java.io.Serializable {
    static final long serialVersionUID;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}
-keepclassmembers class * implements androidx.viewbinding.ViewBinding {
    public static ** inflate(...);
    public static ** bind(...);
}
-keepclassmembers class * extends androidx.work.Worker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }

# --- MPAndroidChart: قواعد ضيقة ---
-keep class com.github.mikephil.charting.animation.ChartAnimator { *; }
-keepclassmembers class com.github.mikephil.charting.** {
    public void set*(...);
    public *** get*();
}
-dontwarn com.github.mikephil.charting.**

# --- Firebase registrars (Full Mode) ---
-keep class com.google.firebase.components.ComponentDiscoveryService { <init>(); }
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }

# --- Material (إصلاح Play Pre-Launch Crawler) ---
-keep class com.google.android.material.focus.** { *; }
-keep class com.google.android.material.shape.** { *; }

-dontwarn com.google.android.gms.**
-dontwarn com.google.firebase.**
-dontwarn javax.annotation.**
-dontwarn org.checkerframework.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn com.google.j2objc.annotations.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**



# --- Firebase Auth & Google Sign-In (Fix JsonResponse Instantiation under R8) ---
# C2: removed broad firebase-auth-api rule
-keep class com.google.firebase.auth.FirebaseAuth { *; }
-keep class com.google.firebase.auth.FirebaseUser { *; }


# QR generation via reflection in PdfReportDesign (release)
# C2: removed zxing keep rule (now used directly)
-dontwarn com.google.zxing.**

# ==========================================
# Phase C: Clean R8 Rules (Minimal & Safe)
# ==========================================
# Firebase Auth (فئات محددة نستخدمها فعلياً بدلاً من الحزم الكاملة)
-keep class com.google.firebase.auth.FirebaseAuth { *; }
-keep class com.google.firebase.auth.FirebaseUser { *; }
-keep class com.google.firebase.auth.AuthResult { *; }
-keep class com.google.firebase.auth.FirebaseAuthException { *; }

# MPAndroidChart (تحديد الفئات المستخدمة فقط لتقليل حجم الكود غير المموه)
-keep class com.github.mikephil.charting.charts.BarChart { *; }
-keep class com.github.mikephil.charting.charts.LineChart { *; }
-keep class com.github.mikephil.charting.data.BarData { *; }
-keep class com.github.mikephil.charting.data.LineData { *; }
-keep class com.github.mikephil.charting.animation.ChartAnimator { *; }

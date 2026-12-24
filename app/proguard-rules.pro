# ==============================================================================
# قواعد الحماية والتمويه (R8 High-Obfuscation) - Smart Accountant
# متوافقة مع Gradle 9.x / AGP 9.x / R8 Strict Full Mode
# ==============================================================================
-dontusemixedcaseclassnames
-allowaccessmodification
-repackageclasses 'c.h.d'
-overloadaggressively
-keepattributes Signature,*Annotation*,EnclosingMethod,InnerClasses,JavascriptInterface,SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ==============================================================================
# 1. قواعد Room Database
# ==============================================================================
-keep class com.hpp.accountantpro.data.dao.** { *; }
-keepclassmembers class com.hpp.accountantpro.data.entities.** {
    public <init>();
    @com.google.firebase.firestore.PropertyName *;
}

# ==============================================================================
# 2. قواعد Firestore & Serialization
# ==============================================================================
-keepclassmembers class com.hpp.accountantpro.data.** {
    public <init>();
    @com.google.firebase.firestore.PropertyName *;
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
}
-keepclassmembers class com.hpp.accountantpro.utils.** implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    !static !transient <fields>;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}

# ==============================================================================
# 3. حماية كلاسات المزامنة والكيانات الخاصة بـ Firestore
# ==============================================================================
-keepclassmembers class com.hpp.accountantpro.data.entities.User {
    public <init>();
    @com.google.firebase.firestore.PropertyName *;
    java.util.Map devices;
    java.util.Map getDevices();
    void setDevices(java.util.Map);
}
-keepclassmembers class com.hpp.accountantpro.data.entities.Currency {
    public <init>(...);
    public void setCode(java.lang.String);
    public void setSymbol(java.lang.String);
    public java.lang.String getCode();
    public java.lang.String getSymbol();
}

# ==============================================================================
# 4. واجهات JavaScript و ViewBinding و WorkManager
# ==============================================================================
-keepclassmembers class * implements androidx.viewbinding.ViewBinding {
    public static ** inflate(...);
    public static ** bind(...);
}
-keepclassmembers class * extends androidx.work.Worker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# ==============================================================================
# 5. Gson (@SerializedName مع السماح بالتمويه الكامل)
# ==============================================================================
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# ==============================================================================
# 6. تحذيرات المكتبات (موجهة بدقة)
# ==============================================================================
-dontwarn com.facebook.**
-dontwarn com.itextpdf.**
-dontwarn org.bouncycastle.**
-dontwarn org.spongycastle.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn org.apache.http.**
-dontwarn org.apache.commons.**
-dontwarn com.google.re2j.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn com.google.android.gms.**
-dontwarn com.google.firebase.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn com.google.j2objc.annotations.**
-dontwarn org.checkerframework.**
-dontwarn com.github.mikephil.charting.**

# ==============================================================================
# 7. تنظيف سجلات Logcat من نسخة الإنتاج
# ==============================================================================
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int i(...);
    public static int w(...);
    public static int d(...);
    public static int e(...);
}

# ==============================================================================
# 8. قواعد ضيقة وآمنة لـ Firebase Auth و ZXing (بدلاً من القفل الشامل)
# ==============================================================================
-keep class com.google.firebase.auth.FirebaseAuth { *; }
-keep class com.google.firebase.auth.FirebaseUser { *; }
-keep class com.google.zxing.qrcode.QRCodeWriter { *; }
-keep class com.google.zxing.BarcodeFormat { *; }
-keep class com.google.zxing.EncodeHintType { *; }
-keep class com.google.zxing.common.BitMatrix { *; }

# ==============================================================================
# 9. حماية مسجّلات Firebase (ComponentRegistrar) و Crashlytics
# ==============================================================================
-keep class com.google.firebase.components.ComponentDiscoveryService { <init>(); }
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
-keep class com.google.firebase.crashlytics.CrashlyticsRegistrar { *; }
-keep class com.google.firebase.crashlytics.FirebaseCrashlytics { *; }

# ==============================================================================
# 10. قواعد MPAndroidChart و Material
# ==============================================================================
-keep class com.github.mikephil.charting.animation.ChartAnimator { *; }
-keepclassmembers class com.github.mikephil.charting.** {
    public void set*(...);
    public *** get*();
}
-keep class com.google.android.material.focus.** { *; }
-keep class com.google.android.material.shape.** { *; }

# ==============================================================================
# قواعد الحماية والتمويه (R8 High-Obfuscation) - Smart Accountant
# متوافقة مع Gradle 9.x / AGP 9.x / R8 Strict Full Mode
# ==============================================================================
-dontusemixedcaseclassnames
-allowaccessmodification
-repackageclasses 'x'
-overloadaggressively
-keepattributes Signature,*Annotation*,EnclosingMethod,InnerClasses,JavascriptInterface,SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ==============================================================================
# 2. قواعد Firestore & Serialization (Entities + Models + Relations)
# ==============================================================================
-keepclassmembers class com.hpp.accountantpro.data.entities.** {
    public <init>();
    @com.google.firebase.firestore.PropertyName *;
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
}
-keepclassmembers class com.hpp.accountantpro.data.entities.** implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    !static !transient <fields>;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}
-keepclassmembers class com.hpp.accountantpro.data.relations.** {
    public <init>();
    @com.google.firebase.firestore.PropertyName *;
}

# ==============================================================================
# ==============================================================================
# 3. حماية الكيانات (قاعدة عامة واحدة + استثناءات دقيقة فقط)
# ==============================================================================
-keepclassmembers class com.hpp.accountantpro.data.entities.User {
    <init>(...);
}
-keepclassmembers class com.hpp.accountantpro.data.entities.Currency {
    <init>(...);
}
-keepclassmembers class com.hpp.accountantpro.data.entities.CashShift {
    public <fields>;
}
-keepclassmembers class com.hpp.accountantpro.data.models.** {
    public <init>();
    @com.google.firebase.firestore.PropertyName *;
}

# WorkManager stores the worker class name across app upgrades.
-keep,allowoptimization class com.hpp.accountantpro.sync.CloudSyncWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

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
# Firebase supplies consumer rules for the public SDK. Discovery uses class names.
-keep class com.google.firebase.components.ComponentDiscoveryService {
    <init>();
}
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    <init>();
}
# MPAndroidChart uses ObjectAnimator properties by name.
-keepclassmembers,allowoptimization class com.github.mikephil.charting.animation.ChartAnimator {
    public void setPhaseX(float);
    public void setPhaseY(float);
    public float getPhaseX();
    public float getPhaseY();
}

# Generic JSON types must retain their runtime type token in a minified build.
-keep,allowobfuscation,allowoptimization class com.google.gson.reflect.TypeToken
-keep,allowobfuscation,allowoptimization class * extends com.google.gson.reflect.TypeToken

-keepnames class * extends com.hpp.accountantpro.ui.base.BasicActivity

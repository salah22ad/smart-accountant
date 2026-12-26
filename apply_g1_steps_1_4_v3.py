
# -*- coding: utf-8 -*-
import os, re, subprocess
ROOT=os.getcwd()
PG=os.path.join(ROOT,"app/proguard-rules.pro")
def read(p): return open(p,encoding="utf-8").read()
def write(p,c): open(p,"w",encoding="utf-8").write(c)
def git(*a):
    x=subprocess.run(["git"]+list(a),cwd=ROOT,capture_output=True,text=True)
    return x.returncode,(x.stdout or "").strip(),(x.stderr or "").strip()

s=read(PG)

# تحديد حدود قسم الكيانات (من "# 3." حتى "# 4.")
start=re.search(r'#\s*3\.\s*حماية كلاسات المزامنة.*', s)
end=re.search(r'#\s*4\.\s*واجهات JavaScript', s)
if not (start and end):
    print("⚠ أقسام غير مطابقة — تخطي التبسيط"); raise SystemExit

new_section = '''# ==============================================================================
# 3. حماية الكيانات (قاعدة عامة واحدة + استثناءات دقيقة فقط)
# ==============================================================================
-keepclassmembers class com.hpp.accountantpro.data.entities.** {
    public <init>();
    @com.google.firebase.firestore.PropertyName *;
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
}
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
-keepclassmembers class com.hpp.accountantpro.data.models.** {
    public <init>();
    @com.google.firebase.firestore.PropertyName *;
}

'''
s = s[:start.start()] + new_section + s[end.start():]

# تحقق توازن الأقواس
o,c = s.count("{"), s.count("}")
print(f"brace balance: {{={o} }}={c}")
assert o==c, "أقواس غير متوازنة — إلغاء"
write(PG,s)
print("✓ تم دمج قواعد الكيانات في قاعدة عامة واحدة (تقليل التحذيرات)")

git("add","--",PG)
rc,st,_=git("diff","--cached","--name-only")
if st.strip():
    rc,o2,e2=git("commit","-m","chore(proguard): collapse per-entity keep rules into one wildcard entities rule + precise User/Currency/models exceptions (reduces IDE cannot-resolve warnings)")
    print("--- COMMIT ---\n"+(o2 or e2))
    # إعادة الدفع مع مهلة أطول
    for _ in range(3):
        rc,o2,e2=git("push")
        if rc==0: print("--- PUSH OK ---\n"+o2); break
        print("push retry…", (e2 or o2)[:80])
else:
    print("nothing to commit")
print("HEAD: "+git("log","-1","--oneline")[1])

-optimizationpasses 5
-dontusemixedcaseclassnames
-dontskipnonpubliclibraryclasses
-dontskipnonpubliclibraryclassmembers
-dontpreverify
# 用以减小应用体积，移除未被使用的类和成员
-dontshrink
#-dontobfuscate
-verbose
-overloadaggressively
#-dump class_files.txt
-printseeds seeds.txt
-printusage unused.txt
-printmapping mapping.txt
#-dontoptimize
-optimizations !code/simplification/arithmetic,!field/*,!class/merging/*,!code/allocation/variable

# 使用字典混淆
-obfuscationdictionary dict1.txt
-classobfuscationdictionary dict1.txt
-packageobfuscationdictionary dict1.txt

#-allowaccessmodification
-keepattributes Exceptions, InnerClasses, Signature, Deprecated, SourceFile, LineNumberTable, *Annotation*, EnclosingMethod
-renamesourcefileattribute SourceFile

-keep public class * extends android.app.Activity
-keep public class * extends android.app.Service
-keep public class * extends android.app.Instrumentation
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.content.ContentProvider

-dontwarn java.lang.invoke.*
-dontwarn android.webkit.JavascriptInterface
-dontwarn android.**


-keepclasseswithmembers class * {
    public <init>(android.content.Context, android.util.AttributeSet, int);
}

-keepnames class * implements android.os.Parcelable {
    public static final ** CREATOR;
}

-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}

-keep class * extends java.util.ListResourceBundle {
    protected Object[][] getContents();
}

-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

-keepclasseswithmembernames class * {
    native <methods>;
}

#### KeepAliveX start ####
-dontwarn com.phoenix.accounts**
#-keeppackagenames com.phoenix.accounts, com.phoenix.accounts.**
#-flattenpackagehierarchy com.phoenix.accounts
-repackageclasses com.phoenix.accounts

-keep interface android.content.** {
    *;
}

-keep interface android.accounts.** {
    *;
}
#### KeepAliveX end ####
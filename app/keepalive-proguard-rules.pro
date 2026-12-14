#######################################################
# Principle: obfuscate everything that does not break
# runtime contracts. Only keep what the platform / JNI /
# manifest still resolves by plaintext name.
#
# Source stays readable; packaged dex renames class+package.
# Avoid global -repackageclasses '' (breaks androidx on AGP9).
#######################################################
-dontusemixedcaseclassnames
-obfuscationdictionary dict1.txt
-classobfuscationdictionary dict1.txt
-packageobfuscationdictionary dict1.txt
-repackageclasses ʻ
-keepattributes Exceptions,InnerClasses,Signature,Deprecated,*Annotation*,EnclosingMethod
-renamesourcefileattribute ""
-keepattributes !LineNumberTable

# Manifest entry points: AGP already emits <init> keeps.
# Do not -keep { *; } — that freezes member names for free.
-keep class gc.cp.jsj.JsjApplication { <init>(); }
-keep class gc.cp.jsj.MainActivity { <init>(); }

# Host out-popup API: keep when unused, allow full rename.
-keep,allowobfuscation class gc.cp.jsj.keepalive.OutPopupApi {
    public static void start(android.content.Context, android.content.Intent);
    public static final java.lang.String *;
}

# Source stays NativeHelper. R8 renames the class at package time.
# Method names stay so RegisterNatives / onDead still resolve.
-keepclassmembers class com.kx.nh.NativeHelper {
    native <methods>;
    public static void onDead();
}

# Manifest components: aapt -keep is rewritten to allowobfuscation at minify
# (gradleDir/phoenixComponentObfuscate.gradle) so com.phoenix.core.component /
# com.phoenix.accounts.* leave the plaintext package. Do not add hard -keep here.

# JNI GetStaticMethodID(..., "guardMain", ...); class may rename (jclass passed from Java).
-keepclassmembers class com.phoenix.core.JvmGuard {
    public static void guardMain(java.lang.String, java.lang.String);
}

#######################################################
# Log desensitization (requires optimize)
#######################################################
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
}
-assumenosideeffects class com.phoenix.utils.L {
    public static void v(...);
    public static void d(...);
    public static void i(...);
    public static void w(...);
    public static void e(...);
    public static void logs(...);
}
-assumenosideeffects class com.phoenix.accounts.utils.L {
    public static void v(...);
    public static void d(...);
    public static void i(...);
    public static void w(...);
    public static void e(...);
    public static void logs(...);
}

-dontwarn com.phoenix.**
-dontwarn com.blankj.utilcode.util.**

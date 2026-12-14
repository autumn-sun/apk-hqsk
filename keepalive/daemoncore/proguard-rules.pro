#######################################################
#                  ProGuard / R8 配置               #
#######################################################

###########################
# 1. 优化相关
###########################
-optimizationpasses 5
# 优化循环次数，次数越高优化越激进，但编译时间也会增加

-optimizations !code/simplification/arithmetic,!field/*,!class/merging/*,!code/allocation/variable
# 禁用特定优化：
# !code/simplification/arithmetic：禁用算术简化优化
# !field/*：禁用字段优化
# !class/merging/*：禁用类合并
# !code/allocation/variable：禁用局部变量分配优化

-dontpreverify
# 禁用字节码预验证，避免某些 JVM 或 Dalvik 检查失败

###########################
# 2. 类名、包名和混淆相关
###########################
-dontusemixedcaseclassnames
# 不使用大小写混合的类名，保持兼容性

-obfuscationdictionary dict1.txt
# 混淆类名时使用的字典文件(类名、方法名、字段名)

-classobfuscationdictionary dict1.txt
## 混淆类名时使用的字典文件（只针对 类名）
#
-packageobfuscationdictionary dict1.txt
## 混淆包名时使用的字典文件(只针对 包名)

###########################
# 3. 不优化/不删除/不混淆相关
###########################
-dontshrink
# 不移除未使用的类或成员

#-dontobfuscate
# 不混淆类名（当前注释掉，表示允许混淆）

#-dontoptimize
# 不优化字节码（当前注释掉，表示允许优化）

###########################
# 4. 输出相关
###########################
#-verbose
## 打印详细日志，便于调试
#
#-printseeds seeds.txt
## 打印保留的类和成员到 seeds.txt
#
#-printusage unused.txt
## 打印未使用的类和成员到 unused.txt
#
#-printmapping mapping.txt
## 打印混淆映射到 mapping.txt

###########################
# 5. 保留类属性
###########################
# 保留反射和注解相关属性
-keepattributes Exceptions, InnerClasses, Signature, Deprecated, *Annotation*, EnclosingMethod

#-renamesourcefileattribute SourceFile
## 重命名 SourceFile

# 删除源码文件名
-renamesourcefileattribute ""

# 删除行号信息（可选，调试用不到才删）
-keepattributes !LineNumberTable

###########################
# 6. 保留 Android 组件类
###########################
#-keep public class * extends android.app.Activity
# 保留 Activity 类（注释掉表示允许混淆）

#-keep public class * extends android.app.Service
# 保留 Service 类，防止混淆

#-keep public class * extends android.content.BroadcastReceiver
# 保留 BroadcastReceiver（注释掉表示允许混淆）

#-keep public class * extends android.content.ContentProvider
# 保留 ContentProvider 类，防止混淆

###########################
# 7. 忽略警告
###########################
-dontwarn java.lang.invoke.*
-dontwarn android.webkit.JavascriptInterface
-dontwarn android.**
# 忽略指定类的警告，避免编译被打断

###########################
# 9. 保留 Parcelable 实现
###########################
-keepnames class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
# 保留 Parcelable 的 CREATOR 字段，避免反序列化失败

###########################
# 13. 保留 native 方法
###########################

# 保留所有含 native 方法的类，类名和方法名都不混淆
-keep class * {
    native <methods>;
}

## 仅保持 native 方法的方法名不变，类名允许混淆
#-keepclasseswithmembernames class * {
#    native <methods>;
#}

-keep class com.phoenix.core.utils.SmartPowerQuietPrefs { *; }

###########################
-keepnames class *
# 保留全部类名，方法和字段允许混淆
-keep class com.phoenix.core.JvmGuard { *; }

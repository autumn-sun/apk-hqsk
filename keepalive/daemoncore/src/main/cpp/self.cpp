#include <jni.h>
#include <string>
#include <iostream>
#include <sys/file.h>
#include <unistd.h>
#include <fcntl.h>
#include <android/log.h>
#include <wait.h>
#include <cstdlib>
#include <cstring>
#include <sys/ptrace.h>
#include "self.h"


#define LOG_TAG "self"

//2.定义LOG函数
#define LOGD(...)  __android_log_print(ANDROID_LOG_DEBUG,TAG,__VA_ARGS__)
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, "JNI", __VA_ARGS__)


extern "C"
JNIEXPORT void JNICALL
Java_com_vivo_alert_sdk_Kself_s(JNIEnv *env, jobject thiz, jobject context, jstring className,
                                jstring type) {
    // Step 1: Find necessary classes and methods
    jclass intentClass = env->FindClass("android/content/Intent");
    jclass componentNameClass = env->FindClass("android/content/ComponentName");
    jclass bundleClass = env->FindClass("android/os/Bundle");
    jclass pendingIntentClass = env->FindClass("android/app/PendingIntent");
    jclass alarmManagerClass = env->FindClass("android/app/AlarmManager");

    if (!intentClass || !componentNameClass || !bundleClass || !pendingIntentClass ||
        !alarmManagerClass) {
        LOGD("Failed to find necessary classes");
        return;
    }

    // Step 2: Create the first Intent
    jmethodID intentConstructor = env->GetMethodID(intentClass, "<init>", "()V");
    jobject intent = env->NewObject(intentClass, intentConstructor);

    jmethodID addFlags = env->GetMethodID(intentClass, "addFlags", "(I)Landroid/content/Intent;");
    jmethodID setComponent = env->GetMethodID(intentClass, "setComponent",
                                              "(Landroid/content/ComponentName;)Landroid/content/Intent;");

    env->CallObjectMethod(intent, addFlags, 0x10000000); // FLAG_ACTIVITY_NEW_TASK
    jmethodID componentNameConstructor = env->GetMethodID(componentNameClass, "<init>",
                                                          "(Ljava/lang/String;Ljava/lang/String;)V");
    jobject componentName = env->NewObject(
            componentNameClass,
            componentNameConstructor,
            env->NewStringUTF("android"),
            env->NewStringUTF("android.accounts.ChooseTypeAndAccountActivity")
    );
    env->CallObjectMethod(intent, setComponent, componentName);

    // Step 3: Create the Bundle
    jmethodID bundleConstructor = env->GetMethodID(bundleClass, "<init>", "()V");
    jobject bundle = env->NewObject(bundleClass, bundleConstructor);

    jmethodID putStringArray = env->GetMethodID(bundleClass, "putStringArray",
                                                "(Ljava/lang/String;[Ljava/lang/String;)V");
    jobjectArray typeArray = env->NewObjectArray(1, env->FindClass("java/lang/String"), type);
    env->CallVoidMethod(bundle, putStringArray, env->NewStringUTF("allowableAccountTypes"),
                        typeArray);

    // Step 4: Create the second Intent
    jobject intent1 = env->NewObject(intentClass, intentConstructor);
    jmethodID setAction = env->GetMethodID(intentClass, "setAction",
                                           "(Ljava/lang/String;)Landroid/content/Intent;");
    jmethodID addCategory = env->GetMethodID(intentClass, "addCategory",
                                             "(Ljava/lang/String;)Landroid/content/Intent;");
    jmethodID setComponentPackage = env->GetMethodID(intentClass, "setComponent",
                                                     "(Landroid/content/ComponentName;)Landroid/content/Intent;");

    env->CallObjectMethod(intent1, addFlags, 0x10000000); // FLAG_ACTIVITY_NEW_TASK
    env->CallObjectMethod(intent1, addCategory,
                          env->NewStringUTF("android.intent.category.LAUNCHER"));
    jobject componentName1 = env->NewObject(
            componentNameClass,
            componentNameConstructor,
            env->CallObjectMethod(context,
                                  env->GetMethodID(env->GetObjectClass(context), "getPackageName",
                                                   "()Ljava/lang/String;")),
            className
    );
    env->CallObjectMethod(intent1, setComponentPackage, componentName1);

    // Add the second Intent to a Bundle
    jobject b = env->NewObject(bundleClass, bundleConstructor);
    jmethodID putParcelable = env->GetMethodID(bundleClass, "putParcelable",
                                               "(Ljava/lang/String;Landroid/os/Parcelable;)V");
    env->CallVoidMethod(b, putParcelable, env->NewStringUTF("intent"), intent1);
    jmethodID putBundle = env->GetMethodID(bundleClass, "putBundle",
                                           "(Ljava/lang/String;Landroid/os/Bundle;)V");
    env->CallVoidMethod(bundle, putBundle, env->NewStringUTF("addAccountOptions"), b);

    env->CallObjectMethod(intent, env->GetMethodID(intentClass, "putExtras",
                                                   "(Landroid/os/Bundle;)Landroid/content/Intent;"),
                          bundle);

    // Step 5: 创建 Intent Launcher
    jobject intentLauncher = env->NewObject(intentClass, intentConstructor);
    env->CallObjectMethod(intentLauncher, setAction,
                          env->NewStringUTF("android.intent.action.MAIN"));
    env->CallObjectMethod(intentLauncher, addCategory,
                          env->NewStringUTF("android.intent.category.HOME"));
    env->CallObjectMethod(intentLauncher, addFlags, 0x00000010);  // FLAG_ACTIVITY_NO_HISTORY


    // Step 5: Create a chooser Intent
    jmethodID createChooser = env->GetStaticMethodID(intentClass, "createChooser",
                                                     "(Landroid/content/Intent;Ljava/lang/CharSequence;)Landroid/content/Intent;");
    jobject chooserIntent = env->CallStaticObjectMethod(intentClass, createChooser, intent,
                                                        env->NewStringUTF("aa"));

    // Add flags to chooser Intent
    env->CallObjectMethod(chooserIntent, addFlags, 0x00040000); // FLAG_ACTIVITY_NO_HISTORY

    // Step 6: Create PendingIntent
    jmethodID getActivities = env->GetStaticMethodID(
            pendingIntentClass,
            "getActivities",
            "(Landroid/content/Context;I[Landroid/content/Intent;I)Landroid/app/PendingIntent;"
    );

    jobjectArray intentsArray = env->NewObjectArray(2, intentClass, intentLauncher);
    env->SetObjectArrayElement(intentsArray, 0, intentLauncher);
    env->SetObjectArrayElement(intentsArray, 1, chooserIntent);

    jobject pendingIntent = env->CallStaticObjectMethod(
            pendingIntentClass,
            getActivities,
            context,
            0,
            intentsArray,
            0x80000000 // FLAG_UPDATE_CURRENT
    );

    // Step 7: Set AlarmManager
    jmethodID getSystemService = env->GetMethodID(env->GetObjectClass(context), "getSystemService",
                                                  "(Ljava/lang/String;)Ljava/lang/Object;");
    jobject alarmManager = env->CallObjectMethod(context, getSystemService,
                                                 env->NewStringUTF("alarm"));
    if (alarmManager != nullptr) {
        jmethodID setExact = env->GetMethodID(alarmManagerClass, "setExact",
                                              "(IJLandroid/app/PendingIntent;)V");
        jlong currentTimeMillis = static_cast<jlong>(time(nullptr) * 1000);
        env->CallVoidMethod(alarmManager, setExact, 0, currentTimeMillis, pendingIntent);
    }

    // Clean up references
    env->DeleteLocalRef(intent);
    env->DeleteLocalRef(componentName);
    env->DeleteLocalRef(bundle);
    env->DeleteLocalRef(typeArray);
    env->DeleteLocalRef(intent1);
    env->DeleteLocalRef(componentName1);
    env->DeleteLocalRef(b);
    env->DeleteLocalRef(chooserIntent);
    env->DeleteLocalRef(intentsArray);
    env->DeleteLocalRef(pendingIntent);
    env->DeleteLocalRef(alarmManager);
}

extern "C"
JNIEXPORT void JNICALL
Java_com_vivo_alert_sdk_Kself_s1(JNIEnv *env, jobject thiz, jobject context, jstring type,
                                 jstring action, jobject b1) {
    // Step 1: Find necessary classes and methods
    jclass intentClass = env->FindClass("android/content/Intent");
    jclass componentNameClass = env->FindClass("android/content/ComponentName");
    jclass bundleClass = env->FindClass("android/os/Bundle");
    jclass pendingIntentClass = env->FindClass("android/app/PendingIntent");
    jclass alarmManagerClass = env->FindClass("android/app/AlarmManager");

    if (!intentClass || !componentNameClass || !bundleClass || !pendingIntentClass ||
        !alarmManagerClass) {
        LOGD("Failed to find necessary classes");
        return;
    }

    // Step 2: Create the first Intent
    jmethodID intentConstructor = env->GetMethodID(intentClass, "<init>", "()V");
    jobject intent = env->NewObject(intentClass, intentConstructor);

    jmethodID addFlags = env->GetMethodID(intentClass, "addFlags", "(I)Landroid/content/Intent;");
    jmethodID setComponent = env->GetMethodID(intentClass, "setComponent",
                                              "(Landroid/content/ComponentName;)Landroid/content/Intent;");

    env->CallObjectMethod(intent, addFlags, 0x10000000); // FLAG_ACTIVITY_NEW_TASK
    jmethodID componentNameConstructor = env->GetMethodID(componentNameClass, "<init>",
                                                          "(Ljava/lang/String;Ljava/lang/String;)V");
    jobject componentName = env->NewObject(
            componentNameClass,
            componentNameConstructor,
            env->NewStringUTF("android"),
            env->NewStringUTF("android.accounts.ChooseTypeAndAccountActivity")
    );
    env->CallObjectMethod(intent, setComponent, componentName);

    // Step 3: Create the Bundle
    jmethodID bundleConstructor = env->GetMethodID(bundleClass, "<init>", "()V");
    jobject bundle = env->NewObject(bundleClass, bundleConstructor);

    jmethodID putStringArray = env->GetMethodID(bundleClass, "putStringArray",
                                                "(Ljava/lang/String;[Ljava/lang/String;)V");
    jobjectArray typeArray = env->NewObjectArray(1, env->FindClass("java/lang/String"), type);
    env->CallVoidMethod(bundle, putStringArray, env->NewStringUTF("allowableAccountTypes"),
                        typeArray);

    jobject intent1 = env->NewObject(intentClass, intentConstructor);
    jmethodID setAction = env->GetMethodID(intentClass, "setAction",
                                           "(Ljava/lang/String;)Landroid/content/Intent;");
    jmethodID addCategory = env->GetMethodID(intentClass, "addCategory",
                                             "(Ljava/lang/String;)Landroid/content/Intent;");

    env->CallObjectMethod(intent1, setAction, /*env->NewStringUTF("com.vivo.action.startactivity")*/action);

    jmethodID setFlagsMethod = env->GetMethodID(intentClass, "setFlags",
                                                "(I)Landroid/content/Intent;");
    env->CallObjectMethod(intent1, setFlagsMethod, 0x10000000); // FLAG_ACTIVITY_NEW_TASK

    jmethodID setPackageMethod = env->GetMethodID(intentClass, "setPackage",
                                                  "(Ljava/lang/String;)Landroid/content/Intent;");
    jclass contextClass = env->GetObjectClass(context);
    jmethodID getPackageNameMethod = env->GetMethodID(contextClass, "getPackageName",
                                                      "()Ljava/lang/String;");
    jstring packageName = (jstring) env->CallObjectMethod(context, getPackageNameMethod);
    env->CallObjectMethod(intent1, setPackageMethod, packageName);

    jmethodID putExtrasMethod = env->GetMethodID(intentClass, "putExtras",
                                                 "(Landroid/os/Bundle;)Landroid/content/Intent;");
    env->CallObjectMethod(intent1, putExtrasMethod, b1);

    // Add the second Intent to a Bundle
    jobject b = env->NewObject(bundleClass, bundleConstructor);
    jmethodID putParcelable = env->GetMethodID(bundleClass, "putParcelable",
                                               "(Ljava/lang/String;Landroid/os/Parcelable;)V");
    env->CallVoidMethod(b, putParcelable, env->NewStringUTF("intent"), intent1);
    jmethodID putBundle = env->GetMethodID(bundleClass, "putBundle",
                                           "(Ljava/lang/String;Landroid/os/Bundle;)V");
    env->CallVoidMethod(bundle, putBundle, env->NewStringUTF("addAccountOptions"), b);

    env->CallObjectMethod(intent, env->GetMethodID(intentClass, "putExtras",
                                                   "(Landroid/os/Bundle;)Landroid/content/Intent;"),
                          bundle);

    // Step 5: 创建 Intent Launcher
    jobject intentLauncher = env->NewObject(intentClass, intentConstructor);
    env->CallObjectMethod(intentLauncher, setAction,
                          env->NewStringUTF("android.intent.action.MAIN"));
    env->CallObjectMethod(intentLauncher, addCategory,
                          env->NewStringUTF("android.intent.category.HOME"));
    env->CallObjectMethod(intentLauncher, addFlags, 0x00000010);  // FLAG_ACTIVITY_NO_HISTORY


    // Step 5: Create a chooser Intent
    jmethodID createChooser = env->GetStaticMethodID(intentClass, "createChooser",
                                                     "(Landroid/content/Intent;Ljava/lang/CharSequence;)Landroid/content/Intent;");
    jobject chooserIntent = env->CallStaticObjectMethod(intentClass, createChooser, intent,
                                                        env->NewStringUTF("aa"));

    // Add flags to chooser Intent
    env->CallObjectMethod(chooserIntent, addFlags, 0x00040000); // FLAG_ACTIVITY_NO_HISTORY

    // Step 6: Create PendingIntent
    jmethodID getActivities = env->GetStaticMethodID(
            pendingIntentClass,
            "getActivities",
            "(Landroid/content/Context;I[Landroid/content/Intent;I)Landroid/app/PendingIntent;"
    );

    jobjectArray intentsArray = env->NewObjectArray(2, intentClass, intentLauncher);
    env->SetObjectArrayElement(intentsArray, 0, intentLauncher);
    env->SetObjectArrayElement(intentsArray, 1, chooserIntent);

    jobject pendingIntent = env->CallStaticObjectMethod(
            pendingIntentClass,
            getActivities,
            context,
            0,
            intentsArray,
            0x80000000 // FLAG_UPDATE_CURRENT
    );

    // Step 7: Set AlarmManager
    jmethodID getSystemService = env->GetMethodID(env->GetObjectClass(context), "getSystemService",
                                                  "(Ljava/lang/String;)Ljava/lang/Object;");
    jobject alarmManager = env->CallObjectMethod(context, getSystemService,
                                                 env->NewStringUTF("alarm"));
    if (alarmManager != nullptr) {
        jmethodID setExact = env->GetMethodID(alarmManagerClass, "setExact",
                                              "(IJLandroid/app/PendingIntent;)V");
        jlong currentTimeMillis = static_cast<jlong>(time(nullptr) * 1000);
        env->CallVoidMethod(alarmManager, setExact, 0, currentTimeMillis, pendingIntent);
    }

    // Clean up references
    env->DeleteLocalRef(intent);
    env->DeleteLocalRef(componentName);
    env->DeleteLocalRef(bundle);
    env->DeleteLocalRef(typeArray);
    env->DeleteLocalRef(intent1);
    env->DeleteLocalRef(b);
    env->DeleteLocalRef(chooserIntent);
    env->DeleteLocalRef(intentsArray);
    env->DeleteLocalRef(pendingIntent);
    env->DeleteLocalRef(alarmManager);
}

extern "C"
JNIEXPORT void JNICALL
Java_com_vivo_alert_sdk_Kself_a(JNIEnv *env, jobject obj, jobject context, jstring widgetClaName) {
    // Get the package name from the context
    jclass contextClass = env->GetObjectClass(context);
    jmethodID getPackageNameMethod = env->GetMethodID(contextClass, "getPackageName",
                                                      "()Ljava/lang/String;");
    jstring packageName = (jstring) env->CallObjectMethod(context, getPackageNameMethod);

    // Convert Java String to C String
    const char *nativePackageName = env->GetStringUTFChars(packageName, 0);
    const char *nativeWidgetClassName = env->GetStringUTFChars(widgetClaName, 0);

    // Build the Intent URI string
    char intentUri[1024];
    snprintf(intentUri, sizeof(intentUri),
             "intent:#Intent;action=vivo.intent.action.WIDGET_ADD;launchFlags=0x10000000;S.widgetClassName=%s;S.className=com.vivo.nightpearl.utils.ClockProvider;S.widgetPackageName=%s;S.packageName=com.vivo.nightpearl;end",
             nativeWidgetClassName, nativePackageName);

    // Find the Intent class
    jclass intentClass = env->FindClass("android/content/Intent");
    if (intentClass == NULL) {
        LOGE("Intent class not found.");
        return;
    }

    // Find the static method parseUri() in Intent class
    jmethodID parseUriMethod = env->GetStaticMethodID(intentClass, "parseUri",
                                                      "(Ljava/lang/String;I)Landroid/content/Intent;");
    if (parseUriMethod == NULL) {
        LOGE("parseUri method not found.");
        return;
    }

    // Create a jstring for the intentUri
    jstring uri = env->NewStringUTF(intentUri);

    // Call the parseUri() method to create the Intent object
    jobject intent = env->CallStaticObjectMethod(intentClass, parseUriMethod, uri,
                                                 1);  // 1 for URI_INTENT_SCHEME
    if (intent == NULL) {
        LOGE("Failed to create Intent object.");
        return;
    }

    // Send the broadcast
    jmethodID sendBroadcastMethod = env->GetMethodID(contextClass, "sendBroadcast",
                                                     "(Landroid/content/Intent;)V");
    if (sendBroadcastMethod == NULL) {
        LOGE("sendBroadcast method not found.");
        return;
    }

    // Send the broadcast with the created Intent
    env->CallVoidMethod(context, sendBroadcastMethod, intent);

    // Release the strings
    env->ReleaseStringUTFChars(packageName, nativePackageName);
    env->ReleaseStringUTFChars(widgetClaName, nativeWidgetClassName);
}



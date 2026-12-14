#include <jni.h>
#include <string>
#include <vector>
#include <cstdlib>
#include <unistd.h>
#include <sys/stat.h>
#include <fcntl.h>
#include <android/api-level.h>
#include "hidden_api_exemptions.h"
#include "ollvm_config.h"
#include "jni_utils.h"
#include "logger.h"
#include "utils/utils.h"
#include "base64.hpp"
#include <ctime>


// Define the DEX_BASE64 constant
#define DEX_BASE64 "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TGFuZHJvaWQvdXRpbC9Mb2c7ABFMamF2YS9sYW5nL0NsYXNzOwAUTGphdmEvbGFuZy9DbGFzczwqPjsAEkxqYXZhL2xhbmcvT2JqZWN0OwASTGphdmEvbGFuZy9TdHJpbmc7ABJMamF2YS9sYW5nL1N5c3RlbTsAFUxqYXZhL2xhbmcvVGhyb3dhYmxlOwAaTGphdmEvbGFuZy9yZWZsZWN0L01ldGhvZDsAJkxtZS93ZWlzaHUvZnJlZXJlZmxlY3Rpb24vQnVpbGRDb25maWc7ACVMbWUvd2Vpc2h1L3JlZmxlY3Rpb24vQm9vdHN0cmFwQ2xhc3M7ACFMbWUvd2Vpc2h1L3JlZmxlY3Rpb24vUmVmbGVjdGlvbjsAClJlZmxlY3Rpb24AD1JlZmxlY3Rpb24uamF2YQAHU0RLX0lOVAADVEFHAAFWAAxWRVJTSU9OX0NPREUADFZFUlNJT05fTkFNRQACVkwAAVoAAlpMABJbTGphdmEvbGFuZy9DbGFzczsAE1tMamF2YS9sYW5nL09iamVjdDsAE1tMamF2YS9sYW5nL1N0cmluZzsAB2NvbnRleHQAF2RhbHZpay5zeXN0ZW0uVk1SdW50aW1lAAFlAAZleGVtcHQACWV4ZW1wdEFsbAAHZm9yTmFtZQAPZnJlZS1yZWZsZWN0aW9uABJnZXRBcHBsaWNhdGlvbkluZm8AEWdldERlY2xhcmVkTWV0aG9kAApnZXRSdW50aW1lAAZpbnZva2UAC2xvYWRMaWJyYXJ5ABhtZS53ZWlzaHUuZnJlZXJlZmxlY3Rpb24ABm1ldGhvZAAHbWV0aG9kcwAZcmVmbGVjdCBib290c3RyYXAgZmFpbGVkOgAHcmVsZWFzZQAKc1ZtUnVudGltZQAWc2V0SGlkZGVuQXBpRXhlbXB0aW9ucwAQdGFyZ2V0U2RrVmVyc2lvbgAEdGhpcwAGdW5zZWFsAAx1bnNlYWxOYXRpdmUADnZtUnVudGltZUNsYXNzAAYABw4AFgAHDmr/AwEyCwEVEAMCNQvwBAREBhcBEg8DAzYLARsPqQUCBQMFBBkeAwAvCgAOAAcOACwBOgcOADYBOwcsnRriAQADAA=="


using namespace std;
using namespace utils;


static int g_sdk_level = android_get_device_api_level();

// Initialize static members
jobject HiddenApiExemptions::sVmRuntime;
jobject HiddenApiExemptions::sForNameMethod;
jobject HiddenApiExemptions::sGetDeclaredMethod;
jobject HiddenApiExemptions::sGetRuntimeMethod;
jobject HiddenApiExemptions::sSetExemptionsMethod;
bool HiddenApiExemptions::sInitialized = false;
bool HiddenApiExemptions::sUnsealed = false;


void HiddenApiExemptions::cleanup(JNIEnv *env) {
    LOGD("Cleaning up HiddenApiExemptions");
    if (!env) return;

    if (sVmRuntime) {
        env->DeleteGlobalRef(sVmRuntime);
        sVmRuntime = nullptr;
    }
    if (sForNameMethod) {
        env->DeleteGlobalRef(sForNameMethod);
        sForNameMethod = nullptr;
    }
    if (sGetDeclaredMethod) {
        env->DeleteGlobalRef(sGetDeclaredMethod);
        sGetDeclaredMethod = nullptr;
    }
    if (sGetRuntimeMethod) {
        env->DeleteGlobalRef(sGetRuntimeMethod);
        sGetRuntimeMethod = nullptr;
    }
    if (sSetExemptionsMethod) {
        env->DeleteGlobalRef(sSetExemptionsMethod);
        sSetExemptionsMethod = nullptr;
    }
    sInitialized = false;
    sUnsealed = false;
}

bool HiddenApiExemptions::initialize(JNIEnv *env) {
    LOGD("Initializing HiddenApiExemptions %d", sInitialized);
    if (sInitialized) {
        return true;
    }

    // Before Android P (API 28), no need for hidden API exemptions
    if (g_sdk_level < 28) {
        LOGW("SDK level %d doesn't require hidden API exemptions", g_sdk_level);
        sInitialized = true;
        return true;
    }

    bool p_exception = false;
    bool success = false;

    // Try to get VMRuntime class
    JniLocalRef<jclass> vmRuntimeClass(env, find_class(env, "dalvik/system/VMRuntime"));
    if (!vmRuntimeClass) {
        LOGE("Failed to find VMRuntime class");
        return false;
    }

    // Get VMRuntime.getRuntime()
    JniLocalRef<jobject> vmRuntime(env,
                                   invoke_static_object_method(env,
                                                               vmRuntimeClass.get(),
                                                               &p_exception,
                                                               "getRuntime",
                                                               "()Ldalvik/system/VMRuntime;"));
    if (p_exception || !vmRuntime) {
        LOGE("Failed to get VMRuntime instance");
        return false;
    }

    // Try to get setHiddenApiExemptions method with different signatures
    const char *methodNames[] = {
            "setHiddenApiExemptions",  // Standard name
            "setHiddenApiExemptionsCompat",  // Some custom ROMs might use this
            "setApiDenylistExemptions"  // Android 12+ alternative
    };

    for (const char *methodName: methodNames) {
        // Try with String[] parameter
        JniLocalRef<jclass> stringArrayClass(env, find_class(env, "[Ljava/lang/String;"));
        JniLocalRef<jclass> classClass(env, find_class(env, "java/lang/Class"));
        if (!stringArrayClass || !classClass) {
            continue;
        }

        JniLocalRef<jobjectArray> paramTypes(env,
                                             env->NewObjectArray(1, classClass.get(), nullptr));
        if (!paramTypes) {
            continue;
        }
        env->SetObjectArrayElement(paramTypes.get(), 0, stringArrayClass.get());

        // Try to get the method
        JniLocalRef<jobject> method(env,
                                    invoke_object_method(env,
                                                         vmRuntimeClass.get(),
                                                         &p_exception,
                                                         "getDeclaredMethod",
                                                         "(Ljava/lang/String;[Ljava/lang/Class;)Ljava/lang/reflect/Method;",
                                                         env->NewStringUTF(methodName),
                                                         paramTypes.get()));

        if (!p_exception && method) {
            // Found a working method
            sSetExemptionsMethod = env->NewGlobalRef(method.get());
            sVmRuntime = env->NewGlobalRef(vmRuntime.get());
            success = true;
            LOGD("Found hidden API exemption method: %s", methodName);
            break;
        }

        // Reset p_exception for next attempt
        if (p_exception) {
            env->ExceptionClear();
            p_exception = false;
        }
    }

    if (!success) {
        LOGE("Failed to find any hidden API exemption method, will continue without it");
        // We'll still mark as initialized to avoid repeated attempts
    }

    sInitialized = true;
    return true;
}

bool HiddenApiExemptions::exempt(JNIEnv *env, const vector<string> &methods) {
    LOGD("Exempting hidden API methods: %zu methods", methods.size());
    if (!sInitialized) {
        LOGE("HiddenApiExemptions not initialized");
        return false;
    }

    // If no methods to exempt or no exemption method available, fall through to dex bootstrap
    if (methods.empty() || !sSetExemptionsMethod || !sVmRuntime) {
        LOGD("No methods to exempt or no exemption method available");
        return false;
    }

    // Create String array for method signatures
    JniLocalRef<jclass> stringClass(env, find_class(env, "java/lang/String"));
    if (!stringClass) {
        LOGE("Failed to find String class");
        return false;
    }

    // Create and fill the methods array
    JniLocalRef<jobjectArray> methodsArray(env,
                                           env->NewObjectArray(methods.size(), stringClass.get(),
                                                               nullptr));
    if (!methodsArray) {
        LOGE("Failed to create methods array");
        return false;
    }

    for (size_t i = 0; i < methods.size(); i++) {
        JniLocalRef<jstring> methodStr(env, env->NewStringUTF(methods[i].c_str()));
        if (!methodStr) {
            LOGE("Failed to create method string");
            return false;
        }
        env->SetObjectArrayElement(methodsArray.get(), i, methodStr.get());
    }

    bool success = false;

    // Get the method ID from the reflected method
    jmethodID methodId = (jmethodID) env->FromReflectedMethod(sSetExemptionsMethod);
    if (methodId) {
        // Prepare arguments
        jvalue args[1];
        args[0].l = methodsArray.get();

        // Call the method
        env->CallVoidMethodA(sVmRuntime, methodId, args);

        // Check for exceptions
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
            LOGE("Exception while calling setHiddenApiExemptions");
        } else {
            success = true;
            LOGD("Successfully set hidden API exemptions");
        }
    } else {
        LOGE("Failed to get method ID from reflected method");
    }

    // If we couldn't set exemptions, try to continue anyway
    // This is not a critical failure in all cases
    if (!success) {
        LOGW("Failed to set hidden API exemptions");
    }

    return success;
}

bool HiddenApiExemptions::exemptAll(JNIEnv *env) {
    vector<string> methods = {"L"};
    return exempt(env, methods);
}

bool OLLVM_HEAVY_PROTECT HiddenApiExemptions::unsealWithoutContext(JNIEnv *env) {
    if (g_sdk_level < 28) {
        return true;
    }

    bool p_exception = false;

    JniLocalRef<jclass> vmRuntimeClass(env, find_class(env, "dalvik/system/VMRuntime"));
    if (!vmRuntimeClass) {
        return false;
    }

    JniLocalRef<jobject> runtime(env, invoke_static_object_method(env, vmRuntimeClass.get(),
                                                                  &p_exception, "getRuntime",
                                                                  "()Ldalvik/system/VMRuntime;"));
    if (p_exception || !runtime) {
        if (p_exception) {
            env->ExceptionClear();
        }
        return false;
    }

    JniLocalRef<jclass> stringClass(env, find_class(env, "java/lang/String"));
    JniLocalRef<jstring> exemptionStr(env, env->NewStringUTF("L"));
    if (!stringClass || !exemptionStr) {
        return false;
    }

    JniLocalRef<jobjectArray> exemptions(env,
                                         env->NewObjectArray(1, stringClass.get(),
                                                             exemptionStr.get()));
    if (!exemptions) {
        return false;
    }

    invoke_void_method(env, runtime.get(), &p_exception, "setHiddenApiExemptions",
                       "([Ljava/lang/String;)V", exemptions.get());
    if (p_exception) {
        env->ExceptionClear();
        return false;
    }

    LOGD("Hidden API restrictions lifted (context-less)");
    return true;
}

bool HiddenApiExemptions::unseal(JNIEnv *env, jobject context) {
    LOGD("Unsealing hidden API exemptions");
    if (exemptAll(env)) return true;
    return unsealByDexFile(env, context);
}

bool OLLVM_HEAVY_PROTECT HiddenApiExemptions::ensureUnsealed(JNIEnv *env) {
    if (sUnsealed) {
        return true;
    }
    if (!env) {
        return false;
    }

    if (g_sdk_level < 28) {
        sUnsealed = true;
        return true;
    }

    // 1. MyAirTelPlugin fast path: direct VMRuntime call, no Context
    if (unsealWithoutContext(env)) {
        sUnsealed = true;
        LOGD("Hidden API unsealed (context-less)");
        return true;
    }

    // 2. Reflection path + dex bootstrap fallback (pluginhelper HiddenApiExemptions)
    initialize(env);
    JniLocalRef<jobject> context(env, get_context(env));
    if (unseal(env, context.get())) {
        sUnsealed = true;
        LOGD("Hidden API unsealed");
        return true;
    }

    LOGE("Hidden API unseal failed");
    return false;
}

jobject HiddenApiExemptions::getCodeCacheDir(JNIEnv *env, jobject context) {
    if (!context) {
        const char *tmpDir = getenv("TMPDIR") ?: "/tmp";
        bool p_exception = false;
        JniLocalRef<jstring> path(env, env->NewStringUTF(tmpDir));
        if (!path) return nullptr;

        JniLocalRef<jclass> fileClass(env, find_class(env, "java/io/File"));
        if (!fileClass) return nullptr;
        return invoke_init_method(env, fileClass.get(), &p_exception, "(Ljava/lang/String;)V",
                                    path.get());
    }

    bool p_exception = false;
    return invoke_object_method(env, context, &p_exception, "getCodeCacheDir", "()Ljava/io/File;");
}

bool HiddenApiExemptions::unsealByDexFile(JNIEnv *env, jobject context) {
    bool p_exception = false;

    // Get code cache directory
    JniLocalRef<jobject> codeCacheDir(env, getCodeCacheDir(env, context));
    if (!codeCacheDir) {
        LOGE("Failed to get code cache directory");
        return false;
    }

    // Generate temp file path
    string fileName = to_string(time(nullptr)) + ".dex";
    JniLocalRef<jstring> jFileName(env, env->NewStringUTF(fileName.c_str()));

    // Create File object for the dex file
    JniLocalRef<jclass> fileClass(env, find_class(env, "java/io/File"));
    JniLocalRef<jobject> dexFileObj(env,
                                    fileClass ? invoke_init_method(env,
                                                                   fileClass.get(),
                                                                   &p_exception,
                                                                   "(Ljava/io/File;Ljava/lang/String;)V",
                                                                   codeCacheDir.get(),
                                                                   jFileName.get())
                                              : nullptr);

    if (p_exception || !dexFileObj) {
        LOGE("Failed to create File object");
        return false;
    }

    // Get absolute path
    JniLocalRef<jstring> dexPath(env,
                                 invoke_string_method(env,
                                                      dexFileObj.get(),
                                                      &p_exception,
                                                      "getAbsolutePath",
                                                      "()Ljava/lang/String;"));

    if (p_exception || !dexPath) {
        LOGE("Failed to get absolute path");
        return false;
    }

    // Convert jstring to string
    const char *path = env->GetStringUTFChars(dexPath.get(), nullptr);
    string dexPathStr(path);
    env->ReleaseStringUTFChars(dexPath.get(), path);

    // Decode base64 data using decodeLikeAndroid
    DecodeData *decodeData = decodeLikeAndroid(DEX_BASE64, strlen(DEX_BASE64), 0, LEN_DEFAULT, 0);
    if (!decodeData || !decodeData->data || decodeData->length <= 0) {
        LOGE("Failed to decode dex data");
        if (decodeData) free(decodeData);
        return false;
    }

    // Use RAII to manage decodeData
    struct DecodeDataGuard {
        DecodeData *data;

        ~DecodeDataGuard() {
            if (data) {
                free(data->data);
                free(data);
            }
        }
    } dataGuard{decodeData};

    // Write to file using RAII
    struct FileGuard {
        FILE *fp;
        const string &path;

        ~FileGuard() { if (fp) fclose(fp); }
    } fileGuard{nullptr, dexPathStr};

    fileGuard.fp = fopen(dexPathStr.c_str(), "wb");
    if (!fileGuard.fp) {
        LOGE("Failed to open file %s: %s", dexPathStr.c_str(), strerror(errno));
        return false;
    }

    size_t written = fwrite(decodeData->data, 1, decodeData->length, fileGuard.fp);
    fileGuard.fp = nullptr; // File will be closed by RAII

    if (written != static_cast<size_t>(decodeData->length)) {
        LOGE("Failed to write dex data to file");
        remove(dexPathStr.c_str());
        return false;
    }

    // Set file permissions to 0444
    if (chmod(dexPathStr.c_str(), 0444) != 0) {
        LOGE("Failed to set file permissions: %s", strerror(errno));
        // Continue even if chmod fails
    }

    // Load the DEX file using DexFile
    JniLocalRef<jstring> dexPathJstr(env, env->NewStringUTF(dexPathStr.c_str()));
    if (!dexPathJstr) {
        LOGE("Failed to create jstring for dex path");
        remove(dexPathStr.c_str());
        return false;
    }

    bool exemptResult = HiddenApiExemptions::exemptAll(env);
    LOGD("Exemption result: %d", exemptResult);

    // Clean up
    remove(dexPathStr.c_str());

    return !p_exception && exemptResult;
}

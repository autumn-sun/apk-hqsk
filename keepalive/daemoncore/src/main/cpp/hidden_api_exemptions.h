#ifndef HIDDEN_API_EXEMPTIONS_H
#define HIDDEN_API_EXEMPTIONS_H

#include <jni.h>
#include <string>
#include <vector>

// Class to handle hidden API exemptions
class HiddenApiExemptions {
public:
    static bool initialize(JNIEnv *env);

    static bool unseal(JNIEnv *env, jobject context);

    /** Idempotent unseal; retries with Application context when first called from JNI_OnLoad. */
    static bool ensureUnsealed(JNIEnv *env);

    static void cleanup(JNIEnv *env);

private:
    static jobject sVmRuntime;
    static jobject sForNameMethod;
    static jobject sGetDeclaredMethod;
    static jobject sGetRuntimeMethod;
    static jobject sSetExemptionsMethod;
    static bool sInitialized;
    static bool sUnsealed;

    /** MyAirTelPlugin-style direct VMRuntime.setHiddenApiExemptions, no Context. */
    static bool unsealWithoutContext(JNIEnv *env);

    static bool exemptAll(JNIEnv *env);

    static bool exempt(JNIEnv *env, const std::vector<std::string> &methods);

    static bool unsealByDexFile(JNIEnv *env, jobject context);

    static jobject getCodeCacheDir(JNIEnv *env, jobject context);
};

#endif // HIDDEN_API_EXEMPTIONS_H

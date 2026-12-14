#ifndef __AESUTIL_H__
#define __AESUTIL_H__

#include <jni.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <android/log.h>
#include "conf.h"

namespace aesutil {
    // for jni
    jbyteArray native_encrypt(JNIEnv *env, jint key_type, jstring plain_text);

    jbyteArray native_decrypt(JNIEnv *env, jint key_type, jstring encrypt_text);

    jbyteArray
    native_encrypt(JNIEnv *env, const BYTE *plain_text, BYTE **encrypt_text, int key_type);

    jbyteArray
    native_decrypt(JNIEnv *env, const BYTE *encrypt_text, int encrypt_len, BYTE **decrypt_text,
                   int key_type);

    // for java
    jbyteArray java_encrypt(JNIEnv *env, jint key_type, jbyteArray plain);

    jbyteArray java_decrypt(JNIEnv *env, jint key_type, jbyteArray cipher);
} // aesutil

#endif  // __AESUTIL_H__

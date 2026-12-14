#include "aesutil.h"
#include "logger.h"
#include "utils.h"

#define AES_BLOCK_SIZE 16 // 128 / 8
const char *CIPHER = "AES";
const char *CIPHER_PATTERN = "AES/CBC/PKCS5Padding";

using namespace utils;

namespace aesutil {
    BYTE *generate_key(int key_type) {
        int key_size = AES_BLOCK_SIZE;

        char *raw_key = NULL;
        int raw_key_size = 0;
        switch (key_type) {
            case 0:
                raw_key_size = strlen(KEY0);
                raw_key = pnew_arr(raw_key_size + 1);
                memcpy(raw_key, KEY0, raw_key_size + 1);
                raw_key[raw_key_size] = 0;
                break;
            case 1:
                raw_key_size = strlen(KEY1);
                raw_key = pnew_arr(raw_key_size + 1);
                memcpy(raw_key, KEY1, raw_key_size + 1);
                raw_key[raw_key_size] = 0;
                break;
            case 2:
                raw_key_size = strlen(KEY2);
                raw_key = pnew_arr(raw_key_size + 1);
                memcpy(raw_key, KEY2, raw_key_size + 1);
                raw_key[raw_key_size] = 0;
                break;
            default:
                LOGE("Error key type!");
                return NULL;
        }

        BYTE *key = pnew_arr2(key_size + 1);
        //memset(key, 0, key_size + 1);

        if (raw_key_size <= key_size) {
            int i;
            for (i = 0; i < key_size; ++i) {
                if (raw_key_size > i)
                    key[i] = raw_key[i];
                else
                    key[i] = 0;
            }
        }

        return key;
    }

    jbyteArray native_decrypt(JNIEnv *env, jint key_type, jstring encrypt_text) {
        jbyteArray decrypt_text_arr = NULL;
        const char *encrypt_text_char = env->GetStringUTFChars(encrypt_text, NULL);
        LOGD("call native_decrypt:: cipher text: %s", encrypt_text_char);

        int numBytesRead = strlen(encrypt_text_char);
        int encrypt_hex_text_len = numBytesRead / 2;
        BYTE *encrypt_hex_text = pnew_arr2(encrypt_hex_text_len + 1);
        //memset(encrypt_hex_text, 0, encrypt_hex_text_len + 1);
        string2hex(encrypt_text_char, encrypt_hex_text);

        BYTE *decrypt_text = NULL;
        decrypt_text_arr = java_decrypt(env, (int) key_type,
                                        as_jbyte_array(env, encrypt_hex_text,
                                                       encrypt_hex_text_len));
        env->ReleaseStringUTFChars(encrypt_text, encrypt_text_char);
        return decrypt_text_arr;
    }

    jbyteArray
    native_decrypt(JNIEnv *env, const BYTE *encrypt_text, int encrypt_len, BYTE **decrypt_text,
                   int key_type) {
        jbyteArray decrypt_text_arr = NULL;
        LOGD("call native_decrypt:: key_type=%d", key_type);
        decrypt_text_arr = java_decrypt(env, (int) key_type,
                                        as_jbyte_array(env, encrypt_text, encrypt_len));
        return decrypt_text_arr;
    }

    jbyteArray native_encrypt(JNIEnv *env, jint key_type, jstring plain_text) {
        jbyteArray encrypt_text_arr = NULL;
        const char *plain_text_char = env->GetStringUTFChars(plain_text, NULL);
        LOGD("call native_encrypt:: plain text: %s", plain_text_char);
        encrypt_text_arr = java_encrypt(env, (int) key_type,
                                        as_jbyte_array(env, (const BYTE *) plain_text_char,
                                                       strlen(plain_text_char)));
        env->ReleaseStringUTFChars(plain_text, plain_text_char);
        return encrypt_text_arr;
    }

    jbyteArray
    native_encrypt(JNIEnv *env, const BYTE *plain_text, BYTE **encrypt_text, int key_type) {
        jbyteArray encrypt_text_arr = NULL;
        encrypt_text_arr = java_encrypt(env, (int) key_type,
                                        as_jbyte_array(env, (const BYTE *) plain_text,
                                                       str_len2(plain_text)));
        return encrypt_text_arr;
    }

    jbyteArray aesencrypt128bit(JNIEnv *env, BYTE *key, jbyteArray data) {
        jclass cls_SecretKeySpe = NULL;
        jobject myKey = NULL;
        jclass cls_Cipher = NULL;
        jfieldID fid = NULL;
        jint cipher_mode = 0;
        jobject obj_Cipher = NULL;
        jclass cls_IvParameterSpec = NULL;
        jint cipher_block_size = 0;
        jobject ivspec = NULL;
        jclass cls_Cipher_init = NULL;
        jbyteArray encrypted_data = NULL;
        bool has_exception;

        jstring aes_string = env->NewStringUTF(CIPHER);
        jstring aes_pattern = env->NewStringUTF(CIPHER_PATTERN);

        if (!key) {
            goto END;
        }

        if (!data) {
            goto END;
        }

        // SecretKeySpec skeySpec = new SecretKeySpec(key.getBytes("UTF-8"), "AES");
        cls_SecretKeySpe = find_class(env, "javax/crypto/spec/SecretKeySpec");
        if (!cls_SecretKeySpe) {
            goto END;
        }

        myKey = invoke_init_method(env, cls_SecretKeySpe, &has_exception,
                                   "([BLjava/lang/String;)V",
                                   as_jbyte_array(env, key, AES_BLOCK_SIZE),
                                   aes_string);
        if (has_exception) {
            LOGE("Failed to new SecretKeySpec.");
            goto END;
        }

        // Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        cls_Cipher = find_class(env, "javax/crypto/Cipher");
        if (!cls_Cipher) {
            goto END;
        }

        fid = env->GetStaticFieldID(cls_Cipher, "ENCRYPT_MODE", "I");
        if (!fid) {
            LOGE("Failed to get ENCRYPT_MODE.");
            goto END;
        }

        cipher_mode = env->GetStaticIntField(cls_Cipher, fid);

        obj_Cipher = invoke_static_object_method(env, cls_Cipher, &has_exception,
                                                 "getInstance",
                                                 "(Ljava/lang/String;)Ljavax/crypto/Cipher;",
                                                 aes_pattern);
        if (!obj_Cipher) {
            LOGE("Failed to new getInstance.");
            goto END;
        }

        // IvParameterSpec ivspec = new IvParameterSpec(new byte[cipher.getBlockSize()]))
        cls_IvParameterSpec = find_class(env, "javax/crypto/spec/IvParameterSpec");
        if (!cls_IvParameterSpec) {
            goto END;
        }

        cipher_block_size = invoke_int_method(env, obj_Cipher, &has_exception,
                                              "getBlockSize", "()I");

        ivspec = invoke_init_method(env, cls_IvParameterSpec, &has_exception,
                                    "([B)V", env->NewByteArray(cipher_block_size));
        if (has_exception) {
            LOGE("Failed to call getBlockSize.");
            goto END;
        }

        // cipher.init(Cipher.DECRYPT_MODE, skeySpec, ivspec);
        cls_Cipher_init = env->GetObjectClass(obj_Cipher);

        invoke_void_method(env, obj_Cipher, &has_exception, "init",
                           "(ILjava/security/Key;Ljava/security/spec/AlgorithmParameterSpec;)V",
                           cipher_mode, myKey, ivspec);

        // encrypted = cipher.doFinal(bytes);
        encrypted_data = (jbyteArray) invoke_object_method(env, obj_Cipher, &has_exception,
                                                           "doFinal", "([B)[B", data);
        if (has_exception) {
            LOGE("Failed to call doFinal.");
            goto END;
        }

        END:
        env->DeleteLocalRef(cls_Cipher); // Release Cipher
        env->DeleteLocalRef(myKey);
        env->DeleteLocalRef(cls_SecretKeySpe); // Release SecretKeySpec
        env->DeleteLocalRef(ivspec);
        env->DeleteLocalRef(cls_IvParameterSpec); // Release IvParameterSpec
        env->DeleteLocalRef(obj_Cipher);
        env->DeleteLocalRef(cls_Cipher_init);
        env->DeleteLocalRef(aes_string);
        env->DeleteLocalRef(aes_pattern);

        return encrypted_data;
    }

    jbyteArray java_encrypt(JNIEnv *env, jint key_type, jbyteArray plain) {
        BYTE *key_buf = generate_key(key_type);
        return aesencrypt128bit(env, key_buf, plain);
    }

    jbyteArray aesdecrypt128bit(JNIEnv *env, BYTE *key, jbyteArray data) {
        LOGD("call aesdecrypt128bit()");
        jclass cls_SecretKeySpe = NULL;
        jobject myKey = NULL;
        jclass cls_Cipher = NULL;
        jfieldID fid = NULL;
        jint cipher_mode = 0;
        jobject obj_Cipher = NULL;
        jclass cls_IvParameterSpec = NULL;
        jint cipher_block_size = 0;
        jobject ivspec = NULL;
        jclass cls_Cipher_init = NULL;
        jbyteArray decrypted_data = NULL;
        bool has_exception;

        jstring aes_string = env->NewStringUTF(CIPHER);
        jstring aes_pattern = env->NewStringUTF(CIPHER_PATTERN);

        // SecretKeySpec skeySpec = new SecretKeySpec(key.getBytes("UTF-8"), "AES");
        cls_SecretKeySpe = find_class(env, "javax/crypto/spec/SecretKeySpec");
        if (!cls_SecretKeySpe) {
            goto END;
        }

        myKey = invoke_init_method(env, cls_SecretKeySpe, &has_exception,
                                   "([BLjava/lang/String;)V",
                                   as_jbyte_array(env, key, AES_BLOCK_SIZE),
                                   aes_string);
        if (has_exception) {
            LOGE("Failed to new SecretKeySpec.");
            goto END;
        }

        // Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        cls_Cipher = find_class(env, "javax/crypto/Cipher");
        if (!cls_Cipher) {
            goto END;
        }

        fid = env->GetStaticFieldID(cls_Cipher, "DECRYPT_MODE", "I");
        if (!fid) {
            LOGE("Failed to get DECRYPT_MODE.");
            goto END;
        }

        cipher_mode = env->GetStaticIntField(cls_Cipher, fid);

        obj_Cipher = invoke_static_object_method(env, cls_Cipher, &has_exception,
                                                 "getInstance",
                                                 "(Ljava/lang/String;)Ljavax/crypto/Cipher;",
                                                 aes_pattern);
        if (!obj_Cipher) {
            LOGE("Failed to new getInstance.");
            goto END;
        }

        // IvParameterSpec ivspec = new IvParameterSpec(new byte[cipher.getBlockSize()]);
        cls_IvParameterSpec = find_class(env, "javax/crypto/spec/IvParameterSpec");
        if (!cls_IvParameterSpec) {
            goto END;
        }

        cipher_block_size = invoke_int_method(env, obj_Cipher, &has_exception,
                                              "getBlockSize", "()I");

        ivspec = invoke_init_method(env, cls_IvParameterSpec, &has_exception,
                                    "([B)V", env->NewByteArray(cipher_block_size));
        if (has_exception) {
            LOGE("Failed to call getBlockSize.");
            goto END;
        }

        // cipher.init(Cipher.DECRYPT_MODE, skeySpec, ivspec);
        cls_Cipher_init = env->GetObjectClass(obj_Cipher);

        invoke_void_method(env, obj_Cipher, &has_exception,
                           "init",
                           "(ILjava/security/Key;Ljava/security/spec/AlgorithmParameterSpec;)V",
                           cipher_mode, myKey, ivspec);

        // encrypted = cipher.doFinal(bytes);
        decrypted_data = (jbyteArray) invoke_object_method(env, obj_Cipher, &has_exception,
                                                           "doFinal", "([B)[B", data);
        if (has_exception) {
            LOGE("Failed to call doFinal.");
            goto END;
        }

        END:
        env->DeleteLocalRef(cls_Cipher); // Release Cipher
        env->DeleteLocalRef(myKey);
        env->DeleteLocalRef(cls_SecretKeySpe); // Release SecretKeySpec
        env->DeleteLocalRef(ivspec);
        env->DeleteLocalRef(cls_IvParameterSpec); // Release IvParameterSpec
        env->DeleteLocalRef(obj_Cipher);
        env->DeleteLocalRef(cls_Cipher_init);
        env->DeleteLocalRef(aes_string);
        env->DeleteLocalRef(aes_pattern);

        return decrypted_data;
    }

    jbyteArray java_decrypt(JNIEnv *env, jint key_type, jbyteArray cipher) {
        LOGD("call java_decrypt()");
        BYTE *key_buf = generate_key(key_type);
        return aesdecrypt128bit(env, key_buf, cipher);
    }
} // aesutuil

#ifndef __JNI_UTILS_H__
#define __JNI_UTILS_H__

#include <jni.h>
#include <type_traits>

/**
 * RAII wrapper for JNI local references.
 * Automatically deletes the local reference when the wrapper goes out of scope.
 */
template<typename T>
class JniLocalRef {
public:
    // Takes ownership of the object
    explicit JniLocalRef(JNIEnv *env, T obj = nullptr) : m_env(env), m_obj(obj) {}

    // Prevent copying to avoid double deletion
    JniLocalRef(const JniLocalRef &) = delete;

    JniLocalRef &operator=(const JniLocalRef &) = delete;

    // Move constructor
    JniLocalRef(JniLocalRef &&other) noexcept: m_env(other.m_env), m_obj(other.m_obj) {
        other.m_obj = nullptr;
    }

    // Move assignment
    JniLocalRef &operator=(JniLocalRef &&other) noexcept {
        if (this != &other) {
            reset();
            m_env = other.m_env;
            m_obj = other.m_obj;
            other.m_obj = nullptr;
        }
        return *this;
    }

    // Destructor - releases the local reference
    ~JniLocalRef() {
        reset();
    }

    // Get the underlying JNI object
    T get() const { return m_obj; }

    // Check if the reference is null
    explicit operator bool() const { return m_obj != nullptr; }

    // Release ownership of the reference without deleting it
    T release() {
        T obj = m_obj;
        m_obj = nullptr;
        return obj;
    }

    // Reset to a new reference (deleting the old one if it exists)
    void reset(T obj = nullptr) {
        if (m_obj != nullptr && m_env != nullptr) {
            m_env->DeleteLocalRef(static_cast<jobject>(m_obj));
        }
        m_obj = obj;
    }

    // Implicit conversion to the underlying type
    operator T() const { return m_obj; }

    // Arrow operator for method access
    T operator->() const {
        return m_obj;
    }

private:
    JNIEnv *m_env;
    T m_obj;
};


/**
 * RAII wrapper for JNI global references.
 * Automatically deletes the local reference when the wrapper goes out of scope.
 */
template<typename T>
class JniGlobalRef {
public:
    JniGlobalRef() : env_(nullptr), ref_(nullptr) {}

    JniGlobalRef(JNIEnv *env, T localRef) : env_(env), ref_(nullptr) {
        if (localRef) {
            ref_ = reinterpret_cast<T>(env_->NewGlobalRef(localRef));
            // 局部引用自己释放掉
            env_->DeleteLocalRef(localRef);
        }
    }

    // 禁止拷贝
    JniGlobalRef(const JniGlobalRef &) = delete;

    JniGlobalRef &operator=(const JniGlobalRef &) = delete;

    // 允许移动
    JniGlobalRef(JniGlobalRef &&other) noexcept
            : env_(other.env_), ref_(other.ref_) {
        other.ref_ = nullptr;
    }

    JniGlobalRef &operator=(JniGlobalRef &&other) noexcept {
        if (this != &other) {
            reset();
            env_ = other.env_;
            ref_ = other.ref_;
            other.ref_ = nullptr;
        }
        return *this;
    }

    ~JniGlobalRef() {
        reset();
    }

    T get() const { return ref_; }

    explicit operator bool() const { return ref_ != nullptr; }

    void reset() {
        if (ref_ && env_) {
            env_->DeleteGlobalRef(ref_);
            ref_ = nullptr;
        }
    }

private:
    JNIEnv *env_;
    T ref_;
};


#endif // __JNI_UTILS_H__

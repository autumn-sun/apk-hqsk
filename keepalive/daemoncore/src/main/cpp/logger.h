#ifndef __IAP_LOGGER_H__
#define __IAP_LOGGER_H__

#include <android/log.h>

#define TAG        "n"
#define LOGI(...)    __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGW(...)    __android_log_print(ANDROID_LOG_WARN, TAG, __VA_ARGS__)

// 如果定义了 NDEBUG 且没有强制启用日志，则禁用日志
#if defined(NDEBUG) && !defined(ENABLE_LOG)
// Release 版本 - 禁用所有日志
#define LOGV(...) ((void)0)
#define LOGD(...) ((void)0)
#define LOGI(...) ((void)0)
#define LOGW(...) ((void)0)
#define LOGE(...) ((void)0)
#else
// Debug 版本 或 强制启用日志 - 启用所有日志
#define LOGV(format, ...)   __android_log_print(ANDROID_LOG_VERBOSE, TAG, \
                                    "[%s] : %d ---> " format "%s", \
                                    __FUNCTION__, __LINE__, \
                                    ##__VA_ARGS__, "\n")

#define LOGD(format, ...)   __android_log_print(ANDROID_LOG_DEBUG, TAG, \
                                    "[%s] : %d ---> " format "%s", \
                                    __FUNCTION__, __LINE__, \
                                    ##__VA_ARGS__, "\n")

#define LOGE(format, ...)   __android_log_print(ANDROID_LOG_ERROR, TAG, \
                                    "[%s] : %d ---> " format "%s", \
                                    __FUNCTION__, __LINE__, \
                                    ##__VA_ARGS__, "\n")
#endif // NDEBUG

#endif  // __IAP_LOGGER_H__

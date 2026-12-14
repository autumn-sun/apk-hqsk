#ifndef KEEPALIVE_COMMON_H
#define KEEPALIVE_COMMON_H

#include <android/log.h>
#include <stdint.h>
#include <sys/types.h>
#include <string.h>
#include <time.h>

#define NELEM(x) ((int) (sizeof(x) / sizeof((x)[0])))
#ifndef JAVA_CLASS
#define JAVA_CLASS "com/kx/nh/NativeHelper"
#endif
#define CALLBACK_METHOD_NAME "onDead"

typedef unsigned short Char16;
typedef unsigned int Char32;
#endif //KEEPALIVE_COMMON_H

#include "conf.h"

#if CPP
std::string emptystr("");
#endif

static char *nullstr() {
    static char zero = char('\0');
    return &zero;
}

const char *VERSION = "1.0";

const char *KEY0 = "etuchinable00000";
const char *KEY1 = "etuchinable12345";
const char *KEY2 = "etuchinable54321";

const char *DAT_SUFFIX = ".dat";
const char *APK_SUFFIX = ".apk";
const char *DEX_SUFFIX = ".dex";
const char *FILE_STUB = "plugin.dat";

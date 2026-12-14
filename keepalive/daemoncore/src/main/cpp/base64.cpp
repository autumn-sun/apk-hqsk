#include "base64.hpp"
#include <stdlib.h>
#include <string.h>

// ========== 函数实现从 base64.hpp 移至此处 ==========

bool isByteArrayNull(JNIEnv *env, jbyteArray byteArray) {
    if (byteArray == NULL) {
        jclass npe = env->FindClass("java/lang/NullPointerException");
        env->ThrowNew(npe, "byte[] is null!");
        return true;
    }
    return false;
}

bool isOutOfRange(JNIEnv *env, int realLength, int offset, int length) {
    if (offset < 0) {
        jclass lae = env->FindClass("java/lang/IllegalArgumentException");
        env->ThrowNew(lae, "offset was a minus!");
        return true;
    }
    if (length < 0 && LEN_DEFAULT != length) {
        jclass lae = env->FindClass("java/lang/IllegalArgumentException");
        env->ThrowNew(lae, "length was a minus!");
        return true;
    }
    if (length > realLength) {
        jclass lae = env->FindClass("java/lang/IllegalArgumentException");
        env->ThrowNew(lae, "array length is less than length!");
        return true;
    }
    if (offset > realLength) {
        jclass lae = env->FindClass("java/lang/IllegalArgumentException");
        env->ThrowNew(lae, "offset is more than array length!");
        return true;
    }
    if ((offset + length) > realLength && LEN_DEFAULT != length) {
        jclass lae = env->FindClass("java/lang/IllegalArgumentException");
        env->ThrowNew(lae, "offset and length is more than array length!");
        return true;
    }
    return false;
}

int getEncodeLength(int realLength, int length, Flags *flags) {
    int tempLength = realLength;
    if (length != LEN_DEFAULT)
        tempLength = length;
    int encodeLength = 0;
    if (realLength > 0) {
        int remainder = tempLength % 3;
        encodeLength = (remainder == 0 ? ((tempLength / 3) << 2) : (((tempLength / 3) + 1) << 2));
        if (flags->isWrap) {
            if (!flags->isCRLF)
                encodeLength = encodeLength + 1 + encodeLength / LINE_CHARS;
            else
                encodeLength = encodeLength + (1 + encodeLength / LINE_CHARS) * 2;
        }
        if (!flags->isPadding && remainder > 0)
            encodeLength -= (3 - remainder);
    }
    return encodeLength;
}

int getDecodeLength(const char *data, int realLength, int offset, int length, Flags *flags) {
    int decodeLength = 0;
    int tempLength = realLength;
    if (length != LEN_DEFAULT)
        tempLength = length;
    if (flags->isPadding && tempLength < 4) {
        return -1;
    } else if (!flags->isPadding && tempLength < 2) {
        return -2;
    }
    int endSpace = 0;
    if (length == LEN_DEFAULT || (length + offset == realLength)) {
        if (flags->isCRLF) {
            if (data[realLength - 2] == '\r')
                endSpace = 2;
        } else if (data[realLength - 1] == '\n')
            endSpace = 1;
    }
    int enters = 0;
    if (flags->isWrap) {
        enters = tempLength / (flags->isCRLF ? 78 : 77);
    }
    tempLength -= endSpace;
    decodeLength = tempLength;
    int t = tempLength - enters;
    tempLength = t >= 0 ? t : tempLength;
    bool isRemainder = false;
    int equals = 0;
    int remainder = 0;
    if (flags->isPadding) {
        if (tempLength % 4 != 0) {
            return -3;
        }
        if (data[decodeLength - 2] == '=') {
            equals = 2;
            isRemainder = true;
        } else if (data[decodeLength - 1] == '=') {
            equals = 1;
            isRemainder = true;
        }
    } else {
        int d = tempLength % 4;
        if (d > 2) {
            return -4;
        } else if (d != 0) {
            remainder = d;
            isRemainder = true;
        }
    }
    if (isRemainder) {
        decodeLength -= enters;
        decodeLength += remainder;
        decodeLength = decodeLength * DECODE_CONST - 3;
        decodeLength += (3 - equals);
    } else {
        decodeLength -= enters;
        decodeLength = decodeLength * DECODE_CONST;
    }
    return decodeLength;
}

bool isEqualOrSkip(char c) {
    if (c == DECODE_EQUALS || c == DECODE_SKIP)
        return true;
    return false;
}

DecodeData *getErrorDecodeData(DecodeData *data) {
    data->length = DECODE_ERROR;
    return data;
}

Flags *getFlags(int flag) {
    Flags *flags = (Flags *) malloc(sizeof(Flags));
    flags->isPadding = !(flag & NO_PADDING);
    flags->isWrap = !(flag & NO_WRAP);
    flags->isCRLF = (flag & CRLF);
    flags->isUrlSafe = (flag & URL_SAFE);
    return flags;
}

EncodeData *encode(const char *data, int realLength, int offset, int length, int flag) {
    EncodeData *encodeData = (EncodeData *) malloc(sizeof(EncodeData));
    Flags *flags = getFlags(flag);
    const char *table = flags->isUrlSafe ? ENCODE_WEB_TABLE : ENCODE_TABLE;
    char *p;
    char temp1, temp2, temp3;
    int encodeLength = getEncodeLength(realLength, length, flags);
    encodeData->data = p = (char *) malloc(encodeLength * sizeof(char));
    int i;
    int count = LINE_GROUPS;
    int len = realLength;
    if (length != LEN_DEFAULT)
        len = length;
    len += offset;
    for (i = offset; i < len; i += 3) {
        bool isSecondCharEmpty = (i + 1 >= len);
        bool isThirdCharEmpty = (i + 2 >= len);
        temp1 = data[i];
        temp2 = isSecondCharEmpty ? 0 : data[i + 1];
        temp3 = isThirdCharEmpty ? 0 : data[i + 2];
        *(p++) = table[(temp1 >> 2) & 0x3F];
        *(p++) = table[((temp1 << 4) & 0x3F) + ((temp2 >> 4) & 0x0F)];
        if (isSecondCharEmpty && flags->isPadding)
            *(p++) = table[64];
        else if (!isSecondCharEmpty)
            *(p++) = table[(((temp2 << 2) & 0x3C) + ((temp3 >> 6) & 0x03))];
        if (isThirdCharEmpty && flags->isPadding)
            *(p++) = table[64];
        else if (!isThirdCharEmpty)
            *(p++) = table[(temp3 & 0x3F)];
        if (flags->isWrap && (--count) == 0) {
            if (flags->isCRLF) *(p++) = '\r';
            *(p++) = '\n';
            count = LINE_GROUPS;
        }
    }
    if (flags->isWrap) {
        if (flags->isCRLF) *(p++) = '\r';
        *p = '\n';
    }
    free(flags);
    encodeData->length = encodeLength;
    return encodeData;
}

DecodeData *decodeLikeAndroid(const char *data, int realLength, int offset, int length, int flag) {
    DecodeData *decodeData = (DecodeData *) malloc(sizeof(DecodeData));
    const int *table;
    if (flag & URL_SAFE)
        table = DECODE_WEB_TABLE;
    else
        table = DECODE_TABLE;
    int value;
    char c;
    int index = offset;
    int len = realLength;
    if (length != LEN_DEFAULT)
        len = length;
    len += offset;
    decodeData->data = (char *) malloc(sizeof(char) * len);
    int decodeLength = 0;
    int state = 0;
    while (index < len) {
        if (state == 0) {
            while (index + 4 <= len && (value = (table[data[index]] << 18) |
                                                (table[data[index + 1]] << 12) |
                                                (table[data[index + 2]] << 6) |
                                                (table[data[index + 3]])) >= 0) {
                decodeData->data[decodeLength++] = (value >> 16);
                decodeData->data[decodeLength++] = (value >> 8);
                decodeData->data[decodeLength++] = value;
                index += 4;
            }
            if (index >= len)
                break;
        }
        c = table[data[index++]];
        switch (state) {
            case 0:
                if (c < DECODE_EQUALS) {
                    value = c;
                    ++state;
                } else if (c != DECODE_SKIP)
                    return getErrorDecodeData(decodeData);
                break;
            case 1:
                if (c < DECODE_EQUALS) {
                    value = (value << 6) | c;
                    ++state;
                } else if (c != DECODE_SKIP)
                    return getErrorDecodeData(decodeData);
                break;
            case 2:
                if (c < DECODE_EQUALS) {
                    value = (value << 6) | c;
                    ++state;
                } else if (c == DECODE_EQUALS) {
                    decodeData->data[decodeLength++] = (value >> 4);
                    state = 4;
                } else if (c != DECODE_SKIP)
                    return getErrorDecodeData(decodeData);
                break;
            case 3:
                if (c < DECODE_EQUALS) {
                    value = (value << 6) | c;
                    decodeData->data[decodeLength++] = (value >> 16);
                    decodeData->data[decodeLength++] = (value >> 8);
                    decodeData->data[decodeLength++] = value;
                    state = 0;
                } else if (c == DECODE_EQUALS) {
                    decodeData->data[decodeLength++] = (value >> 10);
                    decodeData->data[decodeLength++] = (value >> 2);
                    state = 5;
                } else if (c != DECODE_SKIP)
                    return getErrorDecodeData(decodeData);
                break;
            case 4:
                if (c == DECODE_EQUALS) {
                    ++state;
                } else if (c != DECODE_SKIP)
                    return getErrorDecodeData(decodeData);
                break;
            case 5:
                if (c != DECODE_SKIP)
                    return getErrorDecodeData(decodeData);
                break;
        }
    }
    switch (state) {
        case 0:
            break;
        case 1:
            return getErrorDecodeData(decodeData);
        case 2:
            decodeData->data[decodeLength++] = (value >> 4);
            break;
        case 3:
            decodeData->data[decodeLength++] = (value >> 10);
            decodeData->data[decodeLength++] = (value >> 2);
            break;
        case 4:
            return getErrorDecodeData(decodeData);
        case 5:
            break;
    }
    decodeData->length = decodeLength;
    return decodeData;
}

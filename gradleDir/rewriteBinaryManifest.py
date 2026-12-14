#!/usr/bin/env python3
"""Replace class names in an aapt2 .ap_ AndroidManifest.xml string pool.

AGP links the binary manifest before R8. Patching the text XML later does not
change the APK. This rewrites UTF-16 string-pool entries in place (same
indices) so resource ids in the rest of the chunk stay valid.
"""
import struct
import sys
import zipfile


def load_mapping(path):
    mapping = {}
    with open(path, "r", encoding="utf-8", errors="replace") as f:
        for line in f:
            if " -> " not in line or not line.endswith(":\n") and not line.rstrip().endswith(":"):
                continue
            # class lines have no leading whitespace
            if line[:1].isspace():
                continue
            left, right = line.split(" -> ", 1)
            dest = right.strip()
            if dest.endswith(":"):
                dest = dest[:-1].strip()
            if left and dest and left != dest:
                mapping[left] = dest
    return mapping


def decode_pool(data):
    if struct.unpack_from("<H", data, 0)[0] != 0x0003:
        raise SystemExit("not a binary AndroidManifest.xml")
    file_size = struct.unpack_from("<I", data, 4)[0]
    pool_off = 8
    ptype, header_size, pool_size = struct.unpack_from("<HHI", data, pool_off)
    if ptype != 0x0001:
        raise SystemExit("string pool missing")
    string_count, style_count, flags, strings_start, styles_start = struct.unpack_from(
        "<IIIII", data, pool_off + 8
    )
    if flags & (1 << 8):
        raise SystemExit("UTF-8 string pool is not handled")
    if style_count:
        raise SystemExit("styled strings are not handled")
    offsets = list(
        struct.unpack_from("<" + "I" * string_count, data, pool_off + header_size)
    )
    strings = []
    base = pool_off + strings_start
    for off in offsets:
        p = base + off
        n = struct.unpack_from("<H", data, p)[0]
        p += 2
        if n & 0x8000:
            n = ((n & 0x7FFF) << 16) | struct.unpack_from("<H", data, p)[0]
            p += 2
        strings.append(data[p : p + n * 2].decode("utf-16-le"))
    rest = data[pool_off + pool_size :]
    return {
        "file_size": file_size,
        "header_size": header_size,
        "pool_size": pool_size,
        "flags": flags,
        "strings_start": strings_start,
        "strings": strings,
        "rest": rest,
    }


def encode_utf16(s):
    n = len(s)
    raw = s.encode("utf-16-le") + b"\x00\x00"
    if n > 0x7FFF:
        hdr = struct.pack("<HH", (n >> 16) | 0x8000, n & 0xFFFF)
    else:
        hdr = struct.pack("<H", n)
    return hdr + raw


def rebuild(info, strings):
    blobs = [encode_utf16(s) for s in strings]
    # offsets relative to string data start
    offsets = []
    cursor = 0
    for blob in blobs:
        offsets.append(cursor)
        cursor += len(blob)
    data = b"".join(blobs)
    pad = (4 - (len(data) % 4)) % 4
    data += b"\x00" * pad
    header_size = info["header_size"]
    string_count = len(strings)
    # stringsStart must match the offset we write (header + offset table)
    strings_start = header_size + string_count * 4
    if strings_start != info["strings_start"]:
        raise SystemExit(
            "stringsStart changed %s -> %s" % (info["strings_start"], strings_start)
        )
    pool_size = strings_start + len(data)
    # clear SORTED flag; indices in the XML tree are explicit
    flags = info["flags"] & ~1
    pool = struct.pack(
        "<HHI",
        0x0001,
        header_size,
        pool_size,
    )
    pool += struct.pack("<IIIII", string_count, 0, flags, strings_start, 0)
    pool += struct.pack("<" + "I" * string_count, *offsets)
    pool += data
    if len(pool) != pool_size:
        raise SystemExit("pool size mismatch %s != %s" % (len(pool), pool_size))
    body = pool + info["rest"]
    file_size = 8 + len(body)
    out = struct.pack("<HHI", 0x0003, 8, file_size) + body
    return out


def patch_bytes(data, mapping):
    info = decode_pool(data)
    replaced = 0
    new_strings = []
    for s in info["strings"]:
        if s in mapping:
            new_strings.append(mapping[s])
            replaced += 1
        else:
            new_strings.append(s)
    if replaced == 0:
        return data, 0
    return rebuild(info, new_strings), replaced


def patch_ap(ap_path, mapping):
    with zipfile.ZipFile(ap_path, "r") as zin:
        names = zin.namelist()
        if "AndroidManifest.xml" not in names:
            print("skip (no manifest): %s" % ap_path)
            return 0
        original = zin.read("AndroidManifest.xml")
        updated, n = patch_bytes(original, mapping)
        if n == 0:
            print("no class renames in %s" % ap_path)
            return 0
        # rewrite zip, keep compression type per entry
        tmp = ap_path + ".tmp"
        with zipfile.ZipFile(tmp, "w") as zout:
            for info in zin.infolist():
                payload = updated if info.filename == "AndroidManifest.xml" else zin.read(info.filename)
                zout.writestr(info, payload)
    import os
    os.replace(tmp, ap_path)
    print("rewrote %s (%d names)" % (ap_path, n))
    return n


def patch_so_jni(path, old_slash, new_slash):
    data = bytearray(open(path, "rb").read())
    old_b = old_slash.encode("utf-8")
    new_b = new_slash.encode("utf-8")
    if len(new_b) > len(old_b):
        raise SystemExit("JNI name longer than source slot: %s > %s" % (new_slash, old_slash))
    slot = new_b + (b"\x00" * (len(old_b) - len(new_b)))
    n = 0
    start = 0
    while True:
        idx = data.find(old_b, start)
        if idx < 0:
            break
        data[idx:idx + len(old_b)] = slot
        n += 1
        start = idx + len(old_b)
    if n:
        open(path, "wb").write(data)
        print("patched %s (%d) %s -> %s" % (path, n, old_slash, new_slash))
    return n


def main():
    if len(sys.argv) >= 2 and sys.argv[1] == "--patch-jni":
        if len(sys.argv) < 5:
            raise SystemExit("usage: rewriteBinaryManifest.py --patch-jni mapping.txt com.kx.nh.NativeHelper file.so ...")
        mapping = load_mapping(sys.argv[2])
        src = sys.argv[3]
        dest = mapping.get(src)
        if not dest or dest == src:
            raise SystemExit("mapping did not rename %s" % src)
        old_slash = src.replace(".", "/")
        new_slash = dest.replace(".", "/")
        total = 0
        for so in sys.argv[4:]:
            total += patch_so_jni(so, old_slash, new_slash)
        if total == 0:
            raise SystemExit("JNI class string not found in so")
        print("jni replacements %d" % total)
        return
    if len(sys.argv) < 3:
        raise SystemExit("usage: rewriteBinaryManifest.py mapping.txt file.ap_ [...]")
    mapping = load_mapping(sys.argv[1])
    total = 0
    for ap in sys.argv[2:]:
        total += patch_ap(ap, mapping)
    print("total replacements %d" % total)


if __name__ == "__main__":
    main()

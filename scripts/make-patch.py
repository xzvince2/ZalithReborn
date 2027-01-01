#!/usr/bin/env python3
"""Writes a patch that turns one release APK into another: make-patch.py old.apk new.apk out.patch

Zip entries whose stored bytes are unchanged are copied from the old APK, everything else is
carried in the patch. PatchApplier.java reads it."""
import gzip, hashlib, struct, sys, zipfile


def entries(path, data):
    """(offset, length) of every entry's stored bytes"""
    with zipfile.ZipFile(path) as archive:
        for info in archive.infolist():
            name_len, extra_len = struct.unpack_from("<HH", data, info.header_offset + 26)
            yield info.header_offset + 30 + name_len + extra_len, info.compress_size


old_path, new_path, out_path = sys.argv[1:4]
old, new = open(old_path, "rb").read(), open(new_path, "rb").read()
known = {hashlib.sha256(old[o:o + n]).digest(): o for o, n in entries(old_path, old) if n >= 64}

with open(out_path, "wb") as out:
    out.write(b"ZLPATCH1" + hashlib.sha256(old).digest() + hashlib.sha256(new).digest())
    out.write(struct.pack(">Q", len(new)))
    with gzip.GzipFile(fileobj=out, mode="wb", mtime=0) as ops:
        def literal(start, end):
            if end > start:
                ops.write(struct.pack(">BI", 0, end - start) + new[start:end])

        done = 0
        for offset, length in sorted(entries(new_path, new)):
            source = known.get(hashlib.sha256(new[offset:offset + length]).digest()) if length >= 64 else None
            if source is None:
                continue
            literal(done, offset)
            ops.write(struct.pack(">BQI", 1, source, length))
            done = offset + length
        literal(done, len(new))
        ops.write(struct.pack(">B", 2))

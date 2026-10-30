"""Minecraft 1.21.1 -> 26.3 NBT pass (CompoundTag getters return Optional).

Global, unambiguous rewrites:
  CustomData#getUnsafe()            -> .tag (made accessible in tacz.classtweaker)
  x.contains(key, Tag.TAG_*)        -> NbtCompat.contains(x, key, Tag.TAG_*)
  x.getList(key, Tag.TAG_*)         -> x.getListOrEmpty(key)
  Tag.TAG_ANY_NUMERIC               -> NbtCompat.TAG_ANY_NUMERIC

Getter rewrites (getInt -> getIntOr(key, 0), getCompound -> getCompoundOrEmpty, ...) are only
applied to lines javac reported as Optional mismatches, since other types (ByteBuf, Lua tables)
share the getter names.  Usage: python scripts/port_26_3_nbt.py <javac log> [src_dir]
"""
import os
import re
import sys

sys.path.insert(0, os.path.dirname(__file__))
from port_26_3_gui import rewrite_calls  # noqa: E402

RECEIVER = r"((?:\w+(?:\(\))?\.)*\w+(?:\(\))?)"

GETTER_DEFAULTS = {
    "getInt": "0", "getLong": "0L", "getFloat": "0F", "getDouble": "0D", "getByte": "(byte) 0",
    "getShort": "(short) 0", "getString": "\"\"", "getBoolean": "false",
}
ARRAY_GETTERS = {"getIntArray": "new int[0]", "getLongArray": "new long[0]", "getByteArray": "new byte[0]"}

LINE_ERRORS = ("Optional", "bad type in conditional expression", "Object cannot be converted")


def contains(m, args):
    if len(args) != 2:
        return None
    return f"NbtCompat.contains({m.group(1)}, {args[0]}, {args[1]})"


def get_list(m, args):
    if len(args) != 2:
        return None
    return f"{m.group(1)}.getListOrEmpty({args[0]})"


def getter(m, args):
    name = m.group(1)
    if len(args) != 1:
        return None
    if name in GETTER_DEFAULTS:
        return f".{name}Or({args[0]}, {GETTER_DEFAULTS[name]})"
    if name == "getCompound":
        return f".getCompoundOrEmpty({args[0]})"
    if name == "getList":
        return f".getListOrEmpty({args[0]})"
    if name in ARRAY_GETTERS:
        return f".{name}({args[0]}).orElse({ARRAY_GETTERS[name]})"
    return None


GETTER_RE = r"\.(" + "|".join(list(GETTER_DEFAULTS) + list(ARRAY_GETTERS) + ["getCompound", "getList"]) + r")\b"


def global_pass(text):
    text = re.sub(r"\.getUnsafe\(\)", ".tag", text)
    text = rewrite_calls(text, RECEIVER + r"\.contains\b(?=\([^,()]+,\s*(?:Tag\.|NbtCompat\.)?TAG_)", contains)
    text = rewrite_calls(text, RECEIVER + r"\.getList\b(?=\([^,()]+,\s*(?:Tag\.)?TAG_)", get_list)
    text = re.sub(r"\bTag\.TAG_ANY_NUMERIC\b", "NbtCompat.TAG_ANY_NUMERIC", text)
    return text


def parse_errors(log):
    lines = {}
    for l in open(log, encoding="utf-8", errors="replace"):
        m = re.match(r"\s*.*?src[\\/]main[\\/]java[\\/](.*?\.java):(\d+): error: (.*)", l)
        if m and any(e in m.group(3) for e in LINE_ERRORS):
            lines.setdefault(m.group(1).replace("\\", "/"), set()).add(int(m.group(2)))
    return lines


def main():
    log = sys.argv[1]
    root = sys.argv[2] if len(sys.argv) > 2 else "src/main/java"
    error_lines = parse_errors(log)
    changed = 0
    for dp, _, fs in os.walk(root):
        for f in fs:
            if not f.endswith(".java") or f == "NbtCompat.java":
                continue
            p = os.path.join(dp, f)
            rel = os.path.relpath(p, root).replace("\\", "/")
            with open(p, encoding="utf-8", newline="") as fh:
                orig = fh.read()
            text = global_pass(orig)
            if rel in error_lines:
                ls = text.split("\n")
                for n in error_lines[rel]:
                    if n - 1 < len(ls):
                        ls[n - 1] = rewrite_calls(ls[n - 1], GETTER_RE, getter)
                text = "\n".join(ls)
            if "NbtCompat." in text and "import com.tacz.guns.util.NbtCompat;" not in text \
                    and not re.search(r"^package com\.tacz\.guns\.util;", text, re.M):
                text = re.sub(r"^(package [\w.]+;\r?\n)", r"\1\nimport com.tacz.guns.util.NbtCompat;", text, count=1, flags=re.M)
            if text != orig:
                with open(p, "w", encoding="utf-8", newline="") as fh:
                    fh.write(text)
                changed += 1
    print(f"changed {changed} files")


if __name__ == "__main__":
    main()

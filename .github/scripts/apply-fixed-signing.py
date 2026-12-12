#!/usr/bin/env python3
"""Apply a fixed signing config to app/build.gradle.kts files.

Usage: apply-fixed-signing.py <password> <build.gradle.kts> [...]
Idempotent: any existing signingConfigs block and signingConfig
assignments are removed first, then the fixed config is inserted.
Both debug and release use ../keystore/release.jks, alias "release".
"""
import re
import sys


def block_end(s, brace):
    depth = 0
    in_str = False
    esc = False
    for i in range(brace, len(s)):
        c = s[i]
        if in_str:
            if esc:
                esc = False
            elif c == "\\":
                esc = True
            elif c == '"':
                in_str = False
        else:
            if c == '"':
                in_str = True
            elif c == "{":
                depth += 1
            elif c == "}":
                depth -= 1
                if depth == 0:
                    return i + 1
    raise ValueError("unbalanced braces")


def remove_block(s, keyword):
    m = re.search(r"(?m)^[ \t]*" + keyword + r"\s*\{", s)
    if not m:
        return s
    end = block_end(s, s.index("{", m.start()))
    if end < len(s) and s[end] == "\n":
        end += 1
    return s[:m.start()] + s[end:]


def patch(path, password):
    with open(path) as f:
        s = f.read()
    s = remove_block(s, "signingConfigs")
    s = re.sub(r"(?m)^[ \t]*signingConfig\s*=.*\n", "", s)
    entry = (
        '            storeFile = file("../keystore/release.jks")\n'
        '            storePassword = "' + password + '"\n'
        '            keyAlias = "release"\n'
        '            keyPassword = "' + password + '"\n'
    )
    signing = (
        "    signingConfigs {\n"
        '        getByName("debug") {\n' + entry + "        }\n"
        '        create("release") {\n' + entry + "        }\n"
        "    }\n"
    )
    m = re.search(r"(?m)^android\s*\{[ \t]*\n", s)
    if not m:
        raise ValueError(path + ": android block not found")
    s = s[:m.end()] + signing + s[m.end():]
    m = re.search(r"(?m)^([ \t]*)buildTypes\s*\{[ \t]*\n", s)
    if not m:
        raise ValueError(path + ": buildTypes block not found")
    bt_end = block_end(s, s.index("{", m.start()))
    bt = s[m.start():bt_end]
    for name in ("debug", "release"):
        line = 'signingConfig = signingConfigs.getByName("' + name + '")\n'
        mm = re.search(r"(?m)^([ \t]*)" + name + r"\s*\{[ \t]*\n", bt)
        if mm:
            bt = bt[:mm.end()] + mm.group(1) + "    " + line + bt[mm.end():]
        else:
            opening = re.search(r"(?m)^[ \t]*buildTypes\s*\{[ \t]*\n", bt)
            block = (
                m.group(1) + "    " + name + " {\n"
                + m.group(1) + "        " + line
                + m.group(1) + "    }\n"
            )
            bt = bt[:opening.end()] + block + bt[opening.end():]
    s = s[:m.start()] + bt + s[bt_end:]
    if not s.endswith("\n"):
        s += "\n"
    with open(path, "w") as f:
        f.write(s)
    print("patched", path)


if __name__ == "__main__":
    for p in sys.argv[2:]:
        patch(p, sys.argv[1])

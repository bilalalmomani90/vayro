#!/usr/bin/env python3
"""نص فيه %1$s و%2$d يحتاج عدداً مطابقاً من الوسائط في getString؛ نقصانها يُسقط التطبيق وقت التشغيل
(MissingFormatArgumentException). نفحص كل استدعاء R.string.<اسم>."""
import glob
import re
import sys

strings = {}
for path in ("app/src/main/res/values/strings.xml", "app/src/main/res/values-ar/strings.xml"):
    for name, value in re.findall(r'<string\s+name="(\w+)"[^>]*>(.*?)</string>', open(path, encoding="utf-8").read(), re.S):
        idx = [int(i) for i in re.findall(r"%(\d+)\$", value)]
        plain = len(re.findall(r"%[sd]", value))
        need = max(idx) if idx else plain
        strings[name] = max(strings.get(name, 0), need)


def call_args(text, start):
    """عدد الوسائط بعد R.string.X في استدعاء getString(...): نقرأ حتى القوس المغلق للاستدعاء."""
    depth, i, args, cur = 1, start, 0, ""
    while i < len(text) and depth:
        ch = text[i]
        if ch in "([{":
            depth += 1
        elif ch in ")]}":
            depth -= 1
            if depth == 0:
                break
        elif ch == "," and depth == 1:
            args += 1
        elif ch == '"':
            i += 1
            while i < len(text) and text[i] != '"':
                i += 2 if text[i] == "\\" else 1
        i += 1
    return args


errors = []
for f in sorted(glob.glob("app/src/main/**/*.kt", recursive=True)):
    text = open(f, encoding="utf-8").read()
    for m in re.finditer(r"getString\(\s*R\.string\.(\w+)", text):
        name = m.group(1)
        need = strings.get(name, 0)
        if need == 0:
            continue
        given = call_args(text, m.end())
        if given < need:
            line = text.count("\n", 0, m.start()) + 1
            errors.append(f"{f}:{line}: النص '{name}' يحتاج {need} وسيطاً وأُعطي {given}")
    # استعمال النص مباشرة (setText/setTitle...) وهو يحتاج وسائط: يُعرض خاماً
for e in errors:
    print("::error::" + e)
print("وسائط النصوص: كل الاستدعاءات سليمة." if not errors else f"وسائط النصوص: {len(errors)} مشكلة.")
sys.exit(1 if errors else 0)

#!/usr/bin/env python3
"""يفحص ملفات Kotlin بحثاً عن تعليق غير مغلق. Kotlin يدعم التعليقات المتداخلة، فأي تتابع بشرطة ونجمة
داخل تعليق (مثل نمط موقع) يفتح تعليقاً جديداً لا يُغلق ويكسر الملف."""
import glob
import sys


def scan(path):
    s = open(path, encoding="utf-8").read()
    i, n, depth, line, start = 0, len(s), 0, 1, None
    instr = None
    while i < n:
        c = s[i]
        if c == "\n":
            line += 1
        if depth == 0 and instr is None:
            if s.startswith("//", i):
                j = s.find("\n", i)
                i = n if j < 0 else j
                continue
            if s.startswith("/*", i):
                depth, start = 1, line
                i += 2
                continue
            if s.startswith('"""', i):
                instr = '"""'
                i += 3
                continue
            if c == '"':
                instr = '"'
                i += 1
                continue
            if c == "'":
                j = i + 1
                j = j + 2 if (j < n and s[j] == "\\") else j + 1
                if j < n and s[j] == "'":
                    i = j + 1
                    continue
            i += 1
            continue
        if depth > 0:
            if s.startswith("/*", i):
                depth += 1
                i += 2
                continue
            if s.startswith("*/", i):
                depth -= 1
                i += 2
                continue
            i += 1
            continue
        if instr == '"""':
            if s.startswith('"""', i):
                instr = None
                i += 3
                continue
            i += 1
            continue
        if instr == '"':
            if c == "\\":
                i += 2
                continue
            if c == '"':
                instr = None
            i += 1
            continue
    return depth, start


bad = []
for f in sorted(glob.glob("app/src/**/*.kt", recursive=True)):
    depth, start = scan(f)
    if depth:
        bad.append((f, start))
for f, line in bad:
    print(f"::error file={f},line={line}::تعليق غير مغلق (غالباً تتابع شرطة ونجمة داخل تعليق). أعد كتابة التعليق دون هذا التتابع.")
print("ملفات Kotlin: لا تعليقات غير مغلقة." if not bad else f"وُجد {len(bad)} ملف بتعليق غير مغلق.")
sys.exit(1 if bad else 0)

#!/usr/bin/env python3
"""يكشف تعريفات الأصناف المكررة في الحزمة نفسها (Redeclaration)، حتى لو كانت في ملفين مختلفين.
هذا الخطأ لا تلتقطه فحوص الاستيراد ويكسر الترجمة."""
import collections
import glob
import re
import sys

DECL = re.compile(
    r"^(?:(?:public|internal|private|data|sealed|enum|abstract|open|annotation|inner|value|fun)\s+)*"
    r"(?:class|interface|object|typealias)\s+(\w+)", re.M)
seen = collections.defaultdict(list)
for f in sorted(glob.glob("app/src/**/*.kt", recursive=True)):
    text = open(f, encoding="utf-8").read()
    pkg = re.search(r"^package\s+([\w.]+)", text, re.M)
    if not pkg:
        continue
    scope = "test" if "/test/" in f else "main"
    for name in DECL.findall(text):  # الأعلى مستوى فقط: التعريف يبدأ من أول السطر
        seen[(scope, pkg.group(1), name)].append(f)
errors = 0
for (scope, pkg, name), files in seen.items():
    if len(files) > 1:
        errors += 1
        print(f"::error file={files[0]}::الصنف '{name}' معرَّف أكثر من مرة في الحزمة {pkg}: " + "، ".join(files))
print("التعريفات: لا تكرار." if not errors else f"التعريفات: {errors} تكرار.")
sys.exit(1 if errors else 0)

#!/usr/bin/env python3
"""يفحص موارد أندرويد قبل البناء: أسماء مكررة في ملفات values، ونصوص مستعملة ولا تعريف لها،
وفروق بين النصوص الإنجليزية والعربية. هذه أخطاء تكسر البناء أو تظهر نصاً ناقصاً في اللغة الأخرى."""
import collections
import glob
import re
import sys

errors = []

def names_in(path):
    text = open(path, encoding="utf-8").read()
    return re.findall(r'<(?:string|color|dimen|style|plurals|string-array|integer|bool)\s+name="([\w.]+)"', text)

# 1) أسماء مكررة داخل كل ملف values
for f in sorted(glob.glob("app/src/main/res/values*/*.xml")):
    for name, count in collections.Counter(names_in(f)).items():
        if count > 1:
            errors.append(f"{f}: المورد '{name}' معرَّف {count} مرات")

# 2) كل نص مستعمل في الكود أو التخطيطات معرَّف، والنصوص متطابقة بين اللغتين
en = set(re.findall(r'<string\s+name="(\w+)"', open("app/src/main/res/values/strings.xml", encoding="utf-8").read()))
ar = set(re.findall(r'<string\s+name="(\w+)"', open("app/src/main/res/values-ar/strings.xml", encoding="utf-8").read()))
used = set()
for f in glob.glob("app/src/main/**/*", recursive=True):
    if f.endswith((".kt", ".xml")) and "/values" not in f:
        used |= set(re.findall(r'(?:R\.string\.|@string/)(\w+)', open(f, encoding="utf-8").read()))
for name in sorted(used - en):
    errors.append(f"النص '{name}' مستعمل ولا تعريف له في values/strings.xml")
for name in sorted(en - ar):
    errors.append(f"النص '{name}' ينقصه تعريف عربي")
for name in sorted(ar - en):
    errors.append(f"النص '{name}' عربي فقط ولا مقابل إنجليزي له")

for e in errors:
    print("::error::" + e)
print("الموارد: سليمة." if not errors else f"الموارد: {len(errors)} مشكلة.")
sys.exit(1 if errors else 0)

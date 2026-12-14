#!/usr/bin/env python3
"""يفحص استدعاءات app.<عضو>.<دالة> في الواجهات: العضو معرَّف في VayroApplication وغير خاص،
والدالة معرَّفة في صنف ذلك العضو. هذه أخطاء ترجمة لا تلتقطها فحوص الاستيراد."""
import glob
import re
import sys

APP = "app/src/main/java/com/vayro/browser/VayroApplication.kt"
STD = {"let", "also", "apply", "run", "takeIf", "takeUnless", "toString", "hashCode", "equals", "with", "to"}


def strip(text):
    text = re.sub(r"/\*.*?\*/", "", text, flags=re.S)
    return re.sub(r"//[^\n]*", "", text)


app_text = strip(open(APP, encoding="utf-8").read())
members = {}   # اسم العضو -> نوعه (إن عُرف) أو None
private = set()
for m in re.finditer(r"^\s*(private\s+)?(?:lateinit\s+)?(?:va[lr]|fun)\s+(?:<[^>]*>\s*)?(\w+)\s*(?:[:(=]|\s+by\b|\s+get\b)", app_text, re.M):
    (private if m.group(1) else set()).add(m.group(2)) if m.group(1) else None
    if not m.group(1):
        members.setdefault(m.group(2), None)
for m in re.finditer(r"^\s*(?:va[lr])\s+(\w+)\s*:\s*([\w.]+)", app_text, re.M):
    if m.group(1) in members:
        members[m.group(1)] = m.group(2)

# أعضاء كل صنف مشروع: ملفه + ما يعرّفه (دوال وخصائص)
class_members = {}
for f in glob.glob("app/src/main/**/*.kt", recursive=True):
    text = strip(open(f, encoding="utf-8").read())
    for m in re.finditer(r"\b(?:class|object|interface)\s+(\w+)", text):
        class_members.setdefault(m.group(1), set()).update(
            x for x in re.findall(r"\b(?:fun|va[lr])\s+(?:<[^>]*>\s*)?(?:[\w.<>?]+\.)?(\w+)\s*[:(=<\n ]", text)
        )
        # معاملات المُنشئ val/var تصير خصائص
        class_members[m.group(1)].update(re.findall(r"(?:va[lr])\s+(\w+)\s*:", text))

errors = []
for f in sorted(glob.glob("app/src/main/**/*.kt", recursive=True)):
    if f == APP:
        continue
    text = strip(open(f, encoding="utf-8").read())
    for m in re.finditer(r"(?<![\w.])app\.(\w+)(?:\.(\w+))?", text):
        name, sub = m.group(1), m.group(2)
        if name in private:
            errors.append(f"{f}: app.{name} خاص في VayroApplication")
            continue
        if name not in members:
            errors.append(f"{f}: app.{name} غير معرَّف في VayroApplication")
            continue
        typ = members[name]
        if sub and typ and sub not in STD:
            base = typ.split(".")[-1]
            known = class_members.get(base)
            if known is not None and sub not in known:
                errors.append(f"{f}: app.{name}.{sub}: الدالة/الخاصية غير معرَّفة في {base}")

seen = set()
unique = [e for e in errors if not (e in seen or seen.add(e))]
for e in unique:
    print("::error::" + e)
print("الأعضاء: كل استدعاءات app.* سليمة." if not unique else f"الأعضاء: {len(unique)} مشكلة.")
sys.exit(1 if unique else 0)

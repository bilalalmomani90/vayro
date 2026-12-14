#!/usr/bin/env python3
"""يتحقق أن كل صنف ينفّذ واجهة من واجهات المشروع يطبّق كل دوالّها المجردة (ما لا جسم افتراضي له).
نقص دالة واحدة يكسر الترجمة، ولا تلتقطه فحوص الاستيراد ولا الموارد."""
import glob
import re
import sys


def strip(text):
    """يزيل التعليقات والنصوص ليبقى الكود وحده، مع الحفاظ على الأقواس."""
    out, i, n = [], 0, len(text)
    while i < n:
        if text.startswith("//", i):
            j = text.find("\n", i)
            i = n if j < 0 else j
        elif text.startswith("/*", i):
            depth = 1
            i += 2
            while i < n and depth:
                if text.startswith("/*", i):
                    depth += 1
                    i += 2
                elif text.startswith("*/", i):
                    depth -= 1
                    i += 2
                else:
                    i += 1
        elif text.startswith('"""', i):
            j = text.find('"""', i + 3)
            i = n if j < 0 else j + 3
            out.append('""')
        elif text[i] == '"':
            i += 1
            while i < n and text[i] != '"':
                i += 2 if text[i] == "\\" else 1
            i += 1
            out.append('""')
        elif text[i] == "'" and i + 2 < n and (text[i + 2] == "'" or text[i + 1] == "\\"):
            j = text.find("'", i + 2 if text[i + 1] != "\\" else i + 3)
            i = n if j < 0 else j + 1
            out.append("'x'")
        else:
            out.append(text[i])
            i += 1
    return "".join(out)


def block_end(code, open_index):
    depth = 0
    for i in range(open_index, len(code)):
        if code[i] == "{":
            depth += 1
        elif code[i] == "}":
            depth -= 1
            if depth == 0:
                return i
    return len(code) - 1


HEADER = re.compile(r"\b(interface|class|object)\s+(\w+)([^{=;]*?)\{", re.S)

interfaces = {}   # الاسم المؤهل -> مجموعة الأعضاء المجردة
impls = []        # (ملف، اسم الصنف، نص الإعلان، جسمه)

files = sorted(glob.glob("app/src/main/**/*.kt", recursive=True))
parsed = {f: strip(open(f, encoding="utf-8").read()) for f in files}


def walk(code, path, outer, file):
    for m in HEADER.finditer(code):
        kind, name, rest = m.group(1), m.group(2), m.group(3)
        open_i = m.end() - 1
        close_i = block_end(code, open_i)
        body = code[open_i + 1:close_i]
        qualified = (outer + "." + name) if outer else name
        if kind == "interface":
            members = set()
            depth = 0
            top = []
            cur = []
            for ch in body:
                if ch == "{":
                    depth += 1
                elif ch == "}":
                    depth -= 1
                    if depth == 0:
                        cur.append("{}")
                        continue
                if depth == 0:
                    cur.append(ch)
            top_text = "".join(cur)
            for line in top_text.split("\n"):
                s = line.strip()
                fm = re.match(r"fun\s+(?:<[^>]*>\s*)?(\w+)\s*\(", s)
                if fm and "{}" not in s and "=" not in s.split(")")[-1]:
                    members.add(fm.group(1))
                vm = re.match(r"(?:va[lr])\s+(\w+)\s*:", s)
                if vm and "=" not in s and "get()" not in s:
                    members.add(vm.group(1))
            all_members = set(members)
            for line in top_text.split("\n"):
                fm2 = re.match(r"\s*fun\s+(?:<[^>]*>\s*)?(\w+)\s*\(", line)
                if fm2:
                    all_members.add(fm2.group(1))
                vm2 = re.match(r"\s*va[lr]\s+(\w+)\s*:", line)
                if vm2:
                    all_members.add(vm2.group(1))
            entry = {"abstract": members, "all": all_members}
            interfaces[qualified] = entry
            interfaces.setdefault(name, entry)
        impls.append((file, qualified, rest, body, kind))
        # الأصناف المتداخلة
        walk(body, path, qualified, file)
        return_after = close_i
    # ملاحظة: finditer يعيد تداخلاً؛ نتجاهل التكرار لأن impls تُرشَّح لاحقاً


for f, code in parsed.items():
    walk(code, f, "", f)

def supertypes_of(rest):
    """الأنواع الأب من ترويسة الصنف: نتجاوز المعاملات العامة ووسائط المُنشئ، ثم نقرأ ما بعد النقطتين."""
    text = rest.strip()
    if text.startswith("<"):
        depth = 0
        for i, ch in enumerate(text):
            depth += (ch == "<") - (ch == ">")
            if depth == 0:
                text = text[i + 1:].strip()
                break
    if text.startswith("("):
        depth = 0
        for i, ch in enumerate(text):
            depth += (ch == "(") - (ch == ")")
            if depth == 0:
                text = text[i + 1:].strip()
                break
    if not text.startswith(":"):
        return []
    text = text[1:]
    parts, depth, cur = [], 0, []
    for ch in text:
        if ch in "<(":
            depth += 1
        elif ch in ">)":
            depth -= 1
        if ch == "," and depth == 0:
            parts.append("".join(cur))
            cur = []
        else:
            cur.append(ch)
    parts.append("".join(cur))
    names = []
    for part in parts:
        m = re.match(r"\s*((?:\w+\.)*\w+)", part)
        if m:
            names.append(m.group(1))
    return names


def resolve(name):
    return interfaces.get(name) if name in interfaces else interfaces.get(name.split(".")[-1])


def top_level_text(body):
    """نص مستوى الصنف: نطوي ما بداخل الأقواس المعقوفة، فتختفي الكائنات المتداخلة (مثل object : GeckoSession.X)."""
    depth, out = 0, []
    for ch in body:
        if ch == "{":
            if depth == 0:
                out.append("{}")
            depth += 1
        elif ch == "}":
            depth -= 1
        elif depth == 0:
            out.append(ch)
    return "".join(out)


errors = []
seen = set()
for file, cls, rest, body, kind in impls:
    if kind == "interface":
        continue
    supers = supertypes_of(rest)
    body = top_level_text(body)  # فحص ما يعرّفه الصنف نفسه فقط
    resolved = [(sup, resolve(sup)) for sup in supers]
    project = [(sup, members) for sup, members in resolved if members is not None]
    if not project:
        continue
    for sup, members in project:
        for member in members["abstract"]:
            if not re.search(r"override\s+(?:fun|va[lr])\s+(?:<[^>]*>\s*)?" + re.escape(member) + r"\b", body):
                key = (file, cls, sup, member)
                if key not in seen:
                    seen.add(key)
                    errors.append(f"{file}: الصنف {cls} ينفّذ {sup} ولا يطبّق '{member}'")
    # فحص معاكس: لا نتحقق إلا إن كانت كل الأنواع الأب من واجهات المشروع (وإلا فقد تأتي الدوال من أندرويد أو Gecko)
    if len(project) == len(supers):
        known = set()
        for _, members in project:
            known |= members["all"]
        for om in re.finditer(r"override\s+(?:suspend\s+)?fun\s+(?:<[^>]*>\s*)?(\w+)\s*\(", body):
            if om.group(1) not in known:
                key = (file, cls, "override", om.group(1))
                if key not in seen:
                    seen.add(key)
                    errors.append(f"{file}: الصنف {cls} يعرّف override لدالة '{om.group(1)}' ليست في {', '.join(s for s, _ in project)}")

for e in errors:
    print("::error::" + e)
print("الواجهات: كل المنفِّذين يطبّقون كل الدوال المجردة ولا override زائد." if not errors else f"الواجهات: {len(errors)} مشكلة.")
sys.exit(1 if errors else 0)

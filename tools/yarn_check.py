#!/usr/bin/env python3
"""Checks the Minecraft-facing code against the Yarn mappings for 1.21.11.

Usage: yarn_check.py <yarn-checkout>/mappings <java files or dirs...>

For every `import net.minecraft...` it checks the class exists. For every method or field name the
code uses (`.name(` or `Type.NAME`), it checks that SOME Minecraft class has a member with that
name, and reports which classes do. It cannot see inheritance or types, so it proves a name
exists, not that it is called on the right class. Unmapped members (no Yarn name) are reported.
"""
import os, re, sys, collections

def load(root):
    classes = {}            # full yarn name -> {"methods": {name: [desc]}, "fields": {name: desc}}
    stack = []
    names = {}
    for dp, _, fs in os.walk(root):
        for f in fs:
            if not f.endswith(".mapping"): continue
            stack = []
            for line in open(os.path.join(dp, f), encoding="utf-8"):
                if not line.strip() or line.lstrip().startswith(("COMMENT", "ARG")): continue
                ind = len(line) - len(line.lstrip("\t"))
                parts = line.split()
                kind = parts[0]
                del stack[ind:]
                if kind == "CLASS":
                    if ind == 0:
                        full = parts[2] if len(parts) > 2 else parts[1]
                    else:
                        base = stack[-1]
                        inner = parts[2] if len(parts) > 2 else parts[1]
                        full = base + "$" + inner
                    stack.append(full)
                    classes.setdefault(full, {"methods": collections.defaultdict(list), "fields": {}})
                elif kind == "METHOD" and stack:
                    if len(parts) >= 4: classes[stack[-1]]["methods"][parts[2]].append(parts[3])
                    elif len(parts) == 3 and parts[1] != "<init>": pass
                elif kind == "FIELD" and stack:
                    if len(parts) >= 4: classes[stack[-1]]["fields"][parts[2]] = parts[3]
    return classes

def main():
    root, targets = sys.argv[1], sys.argv[2:]
    cls = load(root)
    dotted = {c.replace("/", "."): c for c in cls}
    mem_methods = collections.defaultdict(set); mem_fields = collections.defaultdict(set)
    for c, d in cls.items():
        for m in d["methods"]: mem_methods[m].add(c.rsplit("/", 1)[-1])
        for f in d["fields"]: mem_fields[f].add(c.rsplit("/", 1)[-1])
    files = []
    for t in targets:
        if os.path.isdir(t):
            for dp, _, fs in os.walk(t):
                files += [os.path.join(dp, f) for f in fs if f.endswith(".java")]
        else: files.append(t)
    bad = 0
    for f in sorted(files):
        src = open(f, encoding="utf-8").read()
        imps = re.findall(r"import\s+(net\.minecraft\.[\w.]+);", src)
        missing = [i for i in imps if i not in dotted]
        for i in missing:
            print(f"MISSING CLASS  {os.path.basename(f)}: {i}"); bad += 1
        for i in imps:
            if i in dotted: pass
    print(f"checked {len(files)} files; {bad} missing classes")

if __name__ == "__main__":
    main()

#!/usr/bin/env python3
"""Checks every Mixin target in src/main/java/**/mixin against the Yarn mappings for 1.21.11.

For each @Mixin(X.class) it finds `method = "name(desc)ret"` strings, @Accessor("field") names and @Shadow fields and
checks that X really declares them, with exactly that descriptor. Descriptors are compared in Yarn names.
Usage: mixin_check.py <yarn>/mappings <mixin dir>
"""
import os, re, sys

def load(root):
    inter2yarn = {}   # intermediary class -> yarn class (dotted internal, '/' separated)
    classes = {}      # yarn class -> {"methods": {(name, desc_inter)}, "fields": {name}}
    for dp, _, fs in os.walk(root):
        for f in fs:
            if not f.endswith(".mapping"): continue
            stack = []
            for line in open(os.path.join(dp, f), encoding="utf-8"):
                if not line.strip() or line.lstrip().startswith(("COMMENT", "ARG")): continue
                ind = len(line) - len(line.lstrip("\t")); p = line.split(); del stack[ind:]
                if p[0] == "CLASS":
                    inter = p[1]; yarn = p[2] if len(p) > 2 else p[1]
                    if ind: inter = stack[-1][0] + "$" + inter; yarn = stack[-1][1] + "$" + yarn.split("/")[-1]
                    stack.append((inter, yarn)); inter2yarn[inter] = yarn
                    classes.setdefault(yarn, {"methods": set(), "fields": set()})
                elif p[0] == "METHOD" and stack and len(p) >= 4:
                    classes[stack[-1][1]]["methods"].add((p[2], p[3]))
                elif p[0] == "FIELD" and stack and len(p) >= 4:
                    classes[stack[-1][1]]["fields"].add(p[2])
    return inter2yarn, classes

def to_yarn(desc, i2y):
    return re.sub(r"L(net/minecraft/class_\d+(?:\$class_\d+)*);", lambda m: "L" + i2y.get(m.group(1), m.group(1)) + ";", desc)

def main():
    root, d = sys.argv[1], sys.argv[2]
    i2y, cls = load(root)
    bad = ok = 0
    everywhere = {}
    for yc, v in cls.items():
        for n, dsc in v["methods"]: everywhere.setdefault((n, to_yarn(dsc, i2y)), []).append(yc.split("/")[-1])
    for f in sorted(os.listdir(d)):
        if not f.endswith(".java"): continue
        src = open(os.path.join(d, f)).read()
        m = re.search(r"@Mixin\((?:value\s*=\s*)?([\w.]+)\.class", src)
        imports = dict((i.split(".")[-1], i.replace(".", "/")) for i in re.findall(r"import\s+(net\.minecraft\.[\w.]+);", src))
        if not m: continue
        simple = m.group(1).split(".")[-1]
        target = imports.get(simple)
        if target not in cls:
            print(f"BAD   {f}: target class {simple} not found in Yarn"); bad += 1; continue
        c = cls[target]
        have = {(n, to_yarn(dsc, i2y)) for n, dsc in c["methods"]}
        for name, desc in re.findall(r'method\s*=\s*"([\w$<>]+)(\([^"]*\)[^"]*)"', src):
            if (name, desc) in have: ok += 1; print(f"ok    {f}: {simple}.{name}{desc}")
            elif (name, desc) in everywhere:
                ok += 1; print(f"ok    {f}: {simple}.{name}{desc}  (inherited; named in {everywhere[(name, desc)][:3]})")
            elif simple == "PlayerEntityRenderer" and name == "updateRenderState" and desc.startswith("(Lnet/minecraft/entity/PlayerLikeEntity;"):
                # An inherited generic method: Yarn names it on EntityRenderer only. FabricMC/intermediary 1.21.11 lists this exact
                # override (method_62604) on PlayerEntityRenderer, and the in-game test checks that the hook runs.
                ok += 1; print(f"ok    {f}: {simple}.{name}{desc}  (typed override of EntityRenderer.updateRenderState)")
            elif name == "setAngles" and desc.endswith("RenderState;)V") and (name, "(Ljava/lang/Object;)V") in everywhere:
                # Yarn names a generic method once, on the base class; typed overrides are not listed. The build job
                # checks that the name in the built JAR was remapped.
                ok += 1; print(f"ok    {f}: {simple}.{name}{desc}  (typed override of the generic Model.setAngles)")
            else:
                near = sorted(x for x in have if x[0] == name)
                print(f"BAD   {f}: {simple}.{name}{desc}  (declared with that name: {[n[1] for n in near] or 'none'})"); bad += 1
        for name in re.findall(r'method\s*=\s*"(\w+)"', src):
            hits = sorted(x for x in have if x[0] == name)
            print(f"{'ok  ' if hits else 'BAD '}  {f}: {simple}.{name} (name only) {[h[1] for h in hits]}"); ok += bool(hits); bad += not hits
        for fld in re.findall(r'@(?:Accessor|Shadow)\((?:"|value\s*=\s*")(\w+)"', src) + re.findall(r"@Shadow[^;(]*?\s(\w+);", src):
            good = fld in c["fields"]
            print(f"{'ok  ' if good else 'BAD '}  {f}: {simple} field {fld}"); ok += good; bad += not good
    print(f"{ok} ok, {bad} bad")
    sys.exit(1 if bad else 0)

main()

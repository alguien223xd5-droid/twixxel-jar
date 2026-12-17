#!/usr/bin/env python3
"""Saca escenas de jumpscare (tabla Qo) del main.js del addon y las mete en data/twixxel/jumpscares.json.

Uso:  python3 tools/extract_jumpscares.py <main.js> [escena ...]   (sin escenas: solo lista las que hay y las diferencias)

- Busca "Qo={" (tabla inicial) y las reasignaciones "Qo.<nombre>={"; cada literal se evalua con node (necesita node).
- "Qo.run_evil = copia de Qo.run" se resuelve aqui.
- ENT dice que entidad del mod hace de titere en cada escena (en el addon: spawnEntity(r==="vendado"?QC:...)); sin ENT
  se usa la entidad "jumpscare" (prop js = modelo).
"""
import json
import os
import re
import subprocess
import sys

ENT = {
    "run": "js_run", "run_evil": "js_run_evil", "vendado": "js_vendado", "doctor": "js_doctor",
    "creador": "js_creador", "boiled": "js_boiled", "sangre": "js_sangre", "amarilla": "js_amarilla",
    "estrella": "js_estrella",
}
# sonidos que el addon corta al terminar la escena (d3: stopsound a los 30 ticks)
STOP = {"boiled": ["stalker.boiled_aparece", "stalker.js_screamer"]}

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "src", "main", "resources", "data", "twixxel", "jumpscares.json")


def literal(src, start):
    """Devuelve el literal {...} que empieza en src[start] (respeta cadenas)."""
    depth, i, q = 0, start, None
    while i < len(src):
        c = src[i]
        if q:
            if c == "\\":
                i += 2
                continue
            if c == q:
                q = None
        elif c in "\"'`":
            q = c
        elif c == "{":
            depth += 1
        elif c == "}":
            depth -= 1
            if depth == 0:
                return src[start:i + 1]
        i += 1
    raise ValueError("literal sin cerrar")


def evaluate(lit):
    r = subprocess.run(["node", "-e", "process.stdout.write(JSON.stringify(eval('('+require('fs').readFileSync(0,'utf8')+')')))"],
                       input=lit, capture_output=True, text=True, check=True)
    return json.loads(r.stdout)


def scenes(src):
    out = {}
    m = re.search(r"\bQo\s*=\s*\{", src)
    if m:
        out.update(evaluate(literal(src, m.end() - 1)))
    for m in re.finditer(r"\bQo\.(\w+)\s*=\s*\{", src):
        out[m.group(1)] = evaluate(literal(src, m.end() - 1))
    if "run" in out and re.search(r"Qo\.run_evil\s*=\s*JSON\.parse\(JSON\.stringify\(Qo\.run\)\)", src):
        out["run_evil"] = json.loads(json.dumps(out["run"]))
    return out


def main():
    src = open(sys.argv[1], encoding="utf-8").read()
    want = sys.argv[2:]
    found = scenes(src)
    cur = json.load(open(OUT, encoding="utf-8"))
    if not want:
        for k, v in found.items():
            mine = cur.get(k)
            state = "falta" if mine is None else ("igual" if {a: b for a, b in mine.items() if a not in ("ent", "stop")} == v else "distinta")
            print(f"{k:12s} len={v.get('len'):4} {state}")
        return
    for k in want:
        sc = dict(found[k])
        if k in ENT:
            sc["ent"] = ENT[k]
        if k in STOP:
            sc["stop"] = STOP[k]
        cur[k] = sc
        print("escena", k, "len", sc["len"], "ent", sc.get("ent", "jumpscare"))
    with open(OUT, "w", encoding="utf-8") as f:
        json.dump(cur, f, ensure_ascii=False, separators=(",", ":"))


if __name__ == "__main__":
    main()

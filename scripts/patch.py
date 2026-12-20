#!/usr/bin/env python3
"""Sisipkan panggilan EdgePanelHook.init(this) ke Application.onCreate MiuiHome."""
import glob, re, sys

work = sys.argv[1] if len(sys.argv) > 1 else "work"
files = glob.glob(f"{work}/smali*/com/miui/home/launcher/Application.smali")
if not files:
    sys.exit("ERROR: Application.smali tidak ditemukan di " + work)

CALL = "    invoke-static {p0}, Lcom/edgepanel/inject/EdgePanelHook;->init(Landroid/content/Context;)V\n"
done = False
for f in files:
    s = open(f, encoding="utf-8").read()
    if "EdgePanelHook" in s:
        print("sudah dipatch:", f); done = True; continue
    m = re.search(r"(\.method [^\n]*onCreate\(\)V\n)(.*?)(\.end method)", s, re.S)
    if not m:
        print("onCreate tidak ada di", f); continue
    body = m.group(2)
    sup = re.search(r"[ \t]*invoke-super \{p0\}, L[^;]+;->onCreate\(\)V\n", body)
    if sup:
        body = body[:sup.end()] + CALL + body[sup.end():]
    else:
        reg = re.search(r"[ \t]*\.(?:locals|registers) \d+\n", body)
        if not reg:
            sys.exit("ERROR: .locals/.registers tidak ketemu di onCreate")
        body = body[:reg.end()] + CALL + body[reg.end():]
    s = s[:m.start(2)] + body + s[m.end(2):]
    open(f, "w", encoding="utf-8").write(s)
    print("dipatch:", f); done = True
if not done:
    sys.exit("ERROR: patch gagal")

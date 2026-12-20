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


# ---------- patch gesture back: tahan = buka panel, batalkan back ----------
def patch_method(path, header_re, snippet, tag):
    s = open(path, encoding="utf-8").read()
    if tag in s:
        print("sudah dipatch:", path); return
    m = re.search(header_re + r"\n(\s*\.locals \d+\n)", s)
    if not m:
        sys.exit("ERROR: method tidak ketemu di " + path)
    s = s[:m.end()] + snippet + s[m.end():]
    open(path, "w", encoding="utf-8").write(s)
    print("dipatch:", path, header_re)

def find(work, rel):
    r = glob.glob(f"{work}/smali*/{rel}")
    if not r:
        sys.exit("ERROR: tidak ketemu " + rel)
    return r[0]

EV = ("    # EDGEPANEL_EVENT\n"
      "    invoke-static {p1}, Lcom/edgepanel/inject/EdgePanelHook;->onBackEvent(Landroid/view/MotionEvent;)V\n")
patch_method(find(work, "com/miui/home/recents/GesturesBackController.smali"),
             r"\.method public onPointerEvent\(Landroid/view/MotionEvent;Lcom/miui/home/recents/GestureStubView;\)V", EV, "EDGEPANEL_EVENT")

STOP = ("    # EDGEPANEL_STOP\n"
        "    invoke-static {}, Lcom/edgepanel/inject/EdgePanelHook;->consumeBack()Z\n"
        "    move-result v0\n"
        "    if-eqz v0, :ep_keep\n"
        "    const/4 p1, 0x0\n"
        "    :ep_keep\n")
stub3 = find(work, "com/miui/home/recents/GestureStubView$3.smali")
patch_method(stub3, r"\.method public onSwipeStop\(ZFZ\)V", STOP, "EDGEPANEL_STOP")

DIRECT = ("    # EDGEPANEL_DIRECT\n"
          "    invoke-static {}, Lcom/edgepanel/inject/EdgePanelHook;->consumeBack()Z\n"
          "    move-result v0\n"
          "    if-eqz v0, :ep_go\n"
          "    return-void\n"
          "    :ep_go\n")
patch_method(stub3, r"\.method public onSwipeStopDirect\(\)V", DIRECT, "EDGEPANEL_DIRECT")

# ---------- toggle Edge Panel di setelan Home screen ----------
settings = find(work, "com/miui/home/settings/MiuiHomeSettings.smali")
t = open(settings, encoding="utf-8").read()
if "EDGEPANEL_SETTINGS" in t:
    print("sudah dipatch:", settings)
else:
    pat = r"([ \t]*invoke-virtual \{p0, p1, p2\}, Lcom/miui/home/settings/MiuiHomeSettings;->setPreferencesFromResource\(ILjava/lang/String;\)V\n)"
    m = re.search(pat, t)
    if not m:
        sys.exit("ERROR: setPreferencesFromResource tidak ketemu di MiuiHomeSettings")
    ins = ("\n    # EDGEPANEL_SETTINGS\n"
           "    invoke-static {p0}, Lcom/edgepanel/inject/EdgePanelHook;->addSettings(Ljava/lang/Object;)V\n")
    t = t[:m.end()] + ins + t[m.end():]
    open(settings, "w", encoding="utf-8").write(t)
    print("dipatch:", settings)

# MiuiHome Edge Panel

Patch langsung ke MiuiHome (Android 10): panel tepi melengkung + setelan "Jarak panel tepi".

- Kode panel: `src/com/edgepanel/inject/` (dikompilasi jadi `classes3.dex`, disuntik ke APK)
- Hook: `scripts/patch.py` menyisipkan `EdgePanelHook.init(this)` ke `Application.onCreate`
- Build: tab Actions > "Build MiuiHome + Edge Panel" > Run workflow, ambil artifact `MiuiHome-edgepanel`

Pakai: geser dari handle tepi kanan (atau ketuk) untuk buka panel; ikon roda gigi di ujung panel = setelan.
Kalau handle tidak muncul: `su -c "appops set com.miui.home SYSTEM_ALERT_WINDOW allow"` lalu kill launcher.
Log: `logcat -s EdgePanel`.

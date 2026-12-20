# MiuiHome Edge Panel

Patch langsung ke MiuiHome (Android 10): panel tepi melengkung + setelan "Jarak panel tepi".

- Kode panel: `src/com/edgepanel/inject/` (dikompilasi jadi `classes3.dex`, disuntik ke APK)
- Hook: `scripts/patch.py` menyisipkan `EdgePanelHook.init(this)` ke `Application.onCreate`
- Build: tab Actions > "Build MiuiHome + Edge Panel" > Run workflow, ambil artifact `MiuiHome-edgepanel`

Pakai: dari tepi layar, geser seperti gesture back lalu TAHAN jari (sekitar 0,35 detik) sampai bergetar. Panel muncul di sisi yang sama dengan jari, setinggi jari, dan gesture back dibatalkan. Tanpa mengangkat jari, geser ke ikon lalu lepas untuk membuka app. Atau lepas dulu, lalu ketuk ikon. Ikon roda gigi di ujung panel = setelan (termasuk "Waktu tahan"). Swipe back biasa tetap berfungsi. Log: `logcat -s EdgePanel`.

Hook gesture: `scripts/patch.py` juga menyisipkan panggilan ke `GesturesBackController.onPointerEvent` (baca sentuhan tepi) dan `GestureStubView$3.onSwipeStop`/`onSwipeStopDirect` (batalkan back kalau panel baru dibuka).

Isi panel = daftar recent apps (bisa diganti ke pilihan manual di setelan). Ketuk ikon melanjutkan task seperti di layar recent apps. Riwayat perubahan: lihat CHANGELOG.md.

Nyala/mati: toggle "Edge Panel" di setelan Home screen MiuiHome (paling atas).

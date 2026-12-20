# Changelog

Semua perubahan penting pada MiuiHome Edge Panel dicatat di sini.
Format mengikuti [Keep a Changelog](https://keepachangelog.com/id/1.1.0/); versi memakai penomoran semantik.

## [1.3.1] - 2026-12-20

### Diperbaiki
- Toggle "Edge Panel" tidak muncul karena `Preference.setKey`, `setPersistent`, dan `getIcon` sudah dibuang R8 dari APK MiuiHome, sehingga refleksi gagal. Kunci dan status persisten kini diisi lewat field `mKey` dan `mPersistent`, dan ikon dicek lewat `mIconResId`.
- Build gagal karena `RecentTaskInfo.taskId` tidak tersedia di semua versi SDK. ID task kini dibaca lewat refleksi (`taskId`, `persistentId`, lalu `id`).

## [1.3.0] - 2026-12-20

### Ditambahkan
- Toggle "Edge Panel" di layar setelan Home screen MiuiHome, di bagian paling atas. Mematikannya membuat tahan gesture back kembali normal dan menutup panel yang sedang terbuka. Mengaktifkannya berlaku langsung tanpa restart launcher. Status disimpan di `edge_panel_prefs` (kunci `enabled`, bawaan aktif).
- Kelas baru `EdgePanelSettings` yang menyisipkan toggle lewat refleksi (`com.miui.home.settings.preference.CheckBoxPreference`), memakai layout dan ikon preferensi di sekitarnya agar tampilannya serasi. Kalau penyisipan gagal, hanya muncul log `EdgePanel` dan launcher tetap normal.
- Hook smali baru di `scripts/patch.py`: `MiuiHomeSettings.onCreatePreferences` memanggil `EdgePanelHook.addSettings` sesudah `setPreferencesFromResource`.
- `EdgePanelController.onEnabledChanged()` dan pemeriksaan `enabled()` di `onBackEvent`.

### Catatan
- Resource APK tidak diubah, jadi proses build tetap memakai `apktool d -r` seperti sebelumnya.
- Toggle belum diuji di perangkat. Kalau tidak muncul, cek `logcat -s EdgePanel`.

## [1.2.0] - 2026-12-20

### Ditambahkan
- Isi panel kini sama dengan recent apps: terbaru di depan, satu ikon per app, maksimal 8. Daftar diambil dari `ActivityManagerWrapper.getRecentTasks()` milik MiuiHome (cadangan: `ActivityManager.getRecentTasks`).
- Mengetuk ikon melanjutkan task yang masih hidup lewat `startActivityFromRecents`, seperti di layar recent apps. Kalau task sudah tidak ada, app dibuka dari intent aslinya.
- Setelan "Isi panel = recent apps" (aktif secara bawaan). Kalau dimatikan, panel memakai daftar yang dipilih manual lewat "Pilih aplikasi (mode manual)".
- Setelan "Sembunyikan app yang sedang dibuka" (aktif secara bawaan). App di task teratas disembunyikan, kecuali saat sedang di home.
- `CHANGELOG.md` dan ringkasan changelog di tab Actions (job summary), serta disertakan di artifact build.

### Diubah
- Jendela setelan sekarang bisa digulir dan tingginya dibatasi 80% layar, karena jumlah opsi bertambah.
- Tombol "Pilih aplikasi" diganti namanya menjadi "Pilih aplikasi (mode manual)".
- Daftar app dibangun oleh `makeItem()` yang dipakai bersama oleh mode recent dan mode manual.

### Catatan
- Belum diuji di perangkat. Build pertama di Actions yang akan menunjukkan apakah ada error kompilasi.
- Kalau panel kosong, cek `logcat -s EdgePanel` untuk pesan `getRecentTasks`.

## [1.1.0] - 2026-12-20

### Ditambahkan
- Panel muncul dengan menahan gesture back: geser dari tepi seperti back, lalu tahan jari (bawaan 350 ms) sampai bergetar.
- Panel muncul di sisi yang sama dengan jari dan setinggi jari. Setelan "Muncul di posisi jari" bisa dimatikan untuk memakai slider "Posisi vertikal".
- Geser ke ikon tanpa mengangkat jari lalu lepas untuk membuka app. Melepas di area kosong membiarkan panel tetap terbuka.
- Slider "Waktu tahan (ms)" (200-800) di setelan.
- Hook smali baru di `scripts/patch.py`:
  - `GesturesBackController.onPointerEvent` meneruskan sentuhan tepi ke panel.
  - `GestureStubView$3.onSwipeStop` dan `onSwipeStopDirect` membatalkan aksi back kalau panel baru dibuka.
- `ArcPanelView`: `hitScreen()`, `highlight()`, dan `fire()` untuk pemilihan lewat geser.

### Diubah
- Handle tipis di tepi layar dihapus. Panel tidak lagi dibuka dengan geser atau ketuk pada handle.
- Setelan "Panel di sisi kanan" dihapus. Sisi mengikuti tepi tempat gesture dimulai.
- Posisi vertikal panel dibatasi agar tidak keluar layar.
- Swipe back biasa tetap berfungsi seperti semula.

## [1.0.0] - 2026-12-20

### Ditambahkan
- Panel tepi melengkung berisi ikon app dan tombol roda gigi di ujung.
- Handle tipis di tepi kanan untuk membuka panel (geser ke dalam atau ketuk).
- Setelan: jarak panel dari tepi, posisi vertikal, ukuran ikon, sisi kiri atau kanan, dan pilihan app (maksimal 8).
- Panel langsung bergeser saat slider setelan digeser.
- Pemilih app dengan daftar centang.
- Patch `Application.onCreate` MiuiHome (`scripts/patch.py`) untuk menyuntik `EdgePanelHook.init`.
- Workflow GitHub Actions "Build MiuiHome + Edge Panel": kompilasi kode panel ke `classes3.dex`, decode APK dengan apktool, patch, build ulang, zipalign, tanda tangan, dan upload artifact `MiuiHome-edgepanel`.

# Inventaris Gudang (Android)

Aplikasi Android sederhana untuk mencatat stok barang di gudang.

## Fitur
- **Tambah barang**: nama, jumlah, dan satuan (pcs, box, kg, dll.).
- **Restock (barang masuk dalam jumlah banyak)**: tombol *Restock* di tab Stok.
  - Semua barang tampil dalam satu daftar. Isi jumlah yang masuk pada setiap barang, dan stok langsung bertambah saat disimpan.
  - **Isi ke semua yang tampil**: ketik satu angka untuk mengisi semua barang sekaligus (bisa dikombinasikan dengan pencarian).
  - **+ Barang baru**: tambah barang yang belum ada langsung dari layar restock.
  - Setiap baris memperlihatkan perubahan stoknya (mis. `Stok: 120 → 170 pcs`). Tanggal dan keterangan/supplier ikut dicatat.
- **Edit jumlah dengan cepat**: tombol **−** / **+** di setiap baris, atau ketuk barang untuk mengubah nama, jumlah, dan satuan.
- **Hapus barang**: tekan lama pada barang, atau pilih **Hapus** di jendela edit.
- **Cari barang** lewat kotak pencarian.
- **Nama ganda dicegah**: jika menambah barang yang namanya sudah ada, aplikasi menawarkan untuk menambahkan jumlahnya ke stok yang ada.
- **Ringkasan**: jumlah jenis barang dan total stok tampil di bagian atas.
- **Event (barang keluar otomatis)** — tab *Event*:
  - Buat event (nama, tanggal, catatan), lalu isi jumlah barang yang dibawa.
  - Saat disimpan, **stok gudang langsung berkurang otomatis**. Jumlah tidak bisa melebihi stok yang ada.
  - Ketuk event untuk melihat detailnya, lalu **Kembalikan Barang**: isi jumlah yang kembali, stok bertambah lagi. Sisanya dihitung sebagai terpakai / belum kembali.
  - Menghapus event: pilih **Hapus & kembalikan** (event batal, barang masuk lagi ke stok) atau **Hapus saja** (barang memang terpakai).
- **Riwayat (log stok)** — tab *Riwayat*: setiap perubahan stok tercatat otomatis (barang baru, restock, edit, +/−, diambil untuk event, dikembalikan, dihapus) beserta waktu dan stok setelahnya.
- **Ekspor ke Excel (.xlsx)** dengan 5 sheet:
  1. **Stok**: No, Nama Barang, Jumlah, Satuan, Terakhir Diubah + TOTAL
  2. **Restock**: tanggal, keterangan/supplier, barang, jumlah masuk, penanda barang baru
  3. **Rekap Event**: per event, berisi tanggal, jumlah jenis barang, total keluar, dikembalikan, terpakai/belum kembali, catatan
  4. **Detail Event**: setiap barang di setiap event
  5. **Riwayat Stok**: log lengkap pergerakan stok (+ hijau / − merah)

  Kamu bisa memilih lokasi simpan (Download, Google Drive, dll.), lalu langsung **Buka** atau **Bagikan** (WhatsApp, email, dsb.).
- Data tersimpan di perangkat (SQLite), jadi tetap ada walaupun aplikasi ditutup. Bisa dipakai tanpa internet.

Kebutuhan: Android 8.0 (Oreo) ke atas. Tidak memakai library tambahan.

---

## Update dari versi sebelumnya
Pasang APK baru di atas aplikasi lama. Semua data yang sudah ada (stok, event, riwayat) tetap aman.

---

## Cara membuat APK

### Opsi A: Android Studio
1. Ekstrak ZIP ini, lalu buka Android Studio → **Open** → pilih folder `InventarisGudang`.
2. Tunggu proses *Gradle Sync* selesai (perlu internet saat pertama kali).
3. Untuk mencoba di HP: aktifkan **USB debugging**, sambungkan HP, lalu klik **Run ▶**.
4. Untuk membuat file APK: menu **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
   File ada di `app/build/outputs/apk/debug/app-debug.apk`.

### Opsi B: Tanpa Android Studio (GitHub Actions, gratis)
1. Buat repository baru di GitHub, lalu upload seluruh isi folder ini (termasuk folder `.github`).
2. Buka tab **Actions**. Workflow **Build APK** berjalan otomatis (atau klik **Run workflow**).
3. Setelah selesai (sekitar 3–5 menit), buka hasil build itu dan unduh **InventarisGudang-apk** di bagian *Artifacts*.
4. Ekstrak, salin `app-debug.apk` ke HP, lalu pasang (izinkan "Instal dari sumber tidak dikenal").

### Opsi C: Command line
Butuh JDK 17 dan Android SDK (variabel `ANDROID_HOME` sudah diatur):
```
./gradlew assembleDebug
```

---

## Struktur kode
| File | Fungsi |
|---|---|
| `MainActivity.java` | Tampilan utama, dialog tambah/edit/hapus, pencarian, ekspor |
| `DbHelper.java` | Database SQLite: stok, restock, event (ambil/kembalikan otomatis), riwayat |
| `RestockActivity.java` | Layar *Restock*: tambah stok banyak barang sekaligus |
| `EventActivity.java` | Layar *Event Baru*: pilih barang dan jumlah yang diambil |
| `XlsxWriter.java` | Pembuat file Excel `.xlsx` multi-sheet (tanpa library luar) |
| `Ui.java` | Utilitas tampilan bersama |
| `Item.java`, `EventRec.java`, `EventLine.java`, `LogEntry.java`, `RestockLine.java` | Model data |
| `res/layout/*.xml` | Tata letak layar, baris barang, dan form |

## Ide pengembangan
- Kolom tambahan: kode/SKU, lokasi rak, stok minimum (dengan peringatan)
- Scan barcode untuk menambah/mengurangi stok
- Impor data dari Excel

# AfterlifeCorpse v1.2.0 (Paper 1.21.11 - 100% Native API)

Plugin Minecraft tanpa ketergantungan PacketEvents dengan sistem kematian bertahap (layar berkedip anti-Fullbright + detak jantung + tombol menyerah), animasi jiwa tertarik ke awan menuju world `Gladiator`, dan mayat pemain terbaring dengan kepala skin asli yang berfungsi sebagai peti terkunci berbasis waktu.

## Daftar Command (`/crpdeath`)
- `/crpdeath help` — Menampilkan daftar perintah
- `/crpdeath locate` — Cek koordinat dan status kunci mayat milikmu (`crpdeath.locate`)
- `/crpdeath revive <player>` — Menghidupkan kembali pemain secara instan (`crpdeath.admin`)
- `/crpdeath test [full|corpse]` — Uji coba animasi kematian atau memunculkan mayat test tanpa kehilangan item (`crpdeath.admin`)
- `/crpdeath tp <player>` — Teleport ke lokasi mayat aktif pemain (`crpdeath.admin`)
- `/crpdeath unlock <player>` — Membuka kunci peti mayat pemain lebih awal (`crpdeath.admin`)
- `/crpdeath clearcorpse [all|<player>]` — Menghapus semua mayat aktif atau mayat pemain tertentu (`crpdeath.admin`)
- `/crpdeath deaths <player> [set <jumlah>|reset]` — Melihat, mengatur, atau mereset data jumlah mati pemain (`crpdeath.admin`)
- `/crpdeath setspawn` — Mengatur titik spawn alam baka (`Gladiator`) di posisimu saat ini (`crpdeath.admin`)
- `/crpdeath reload` — Memuat ulang konfigurasi `config.yml` (`crpdeath.admin`)

## PlaceholderAPI
Mendukung prefix `%crpdeath_...%` maupun `%afterlife_...%`:
- `%crpdeath_deaths%` / `%crpdeath_jumlah_mati%` -> Total jumlah mati pemain
- `%crpdeath_time%` / `%crpdeath_waktu%` -> Sisa waktu tunggu hidup kembali di world `Gladiator`
- `%crpdeath_corpse_loc%` / `%crpdeath_lokasi_mayat%` -> Koordinat mayat terakhir pemain

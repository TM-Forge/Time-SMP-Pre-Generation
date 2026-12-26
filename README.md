# Time SMP Pre-Generation (`timesmp-pregen`)

ม็อด pre-generation **อิสระจาก Time SMP โดยสมบูรณ์** — repo นี้มีโค้ดของ pregen
ล้วน ๆ (`studio.timeandtime.pregen` 4 คลาส, ไม่มี mixin, ไม่มีโค้ด timesmp):
สร้าง chunk ของโลกล่วงหน้าและรู้จักโลก Time WorldGen

- **mod id:** `timesmp-pregen` — ต่างจาก `timesmp` จึง**ติดตั้งคู่กับ
  `timesmp.jar` ได้**ใน `mods/` โดยไม่ชนกัน
- **คำสั่ง** (แอดมิน; จุดกึ่งกลางของทุกงาน = ตำแหน่งผู้สั่ง):
  - `/pregen` / `/pregen status [world]` — ดูสถานะ
  - `/pregen start <radius>` — เจน**โลกที่ผู้สั่งยืนอยู่** ไม่ต้องระบุโลก
    (เช่น ยืนใน Nether แล้วสั่ง `/pregen start 5000` = เจน Nether)
  - `/pregen start <world> <radius>` — เจนโลกชื่อนั้น (`main`, `overworld`,
    `the_nether`, หรือชื่อโลก `worlds/<name>`)
  - `/pregen start nether|end|all <radius>` — มิติแชร์ของเซิร์ฟ:
    - `nether` = The Nether (`the_nether` / `DIM-1`)
    - `end` = The End (`the_end` / `DIM1`)
    - `all` = ทั้งสามมิติ (Overworld + Nether + End) **คนละงาน** — สั่งทีเดียว
      แล้วคุม/หยุดทีละมิติได้ (งานชื่อ `overworld`, `the_nether`, `the_end`)
  - `/pregen pause|resume|cancel [world]` — **ไม่ใส่โลกก็ได้**: ระบบใช้งานที่
    กำลังวิ่งอยู่งานเดียวอัตโนมัติ ถ้ามีหลายงานพร้อมกันจะขึ้นรายการให้ระบุ
    โลก (เช่น `/pregen pause the_nether`)
- **โหมดผู้เล่นคนเดียว (singleplayer):** mod ตั้ง `environment: "*"` จึงโหลดทั้ง
 บนเซิร์ฟเวอร์จริงและใน client ที่เล่นคนเดียว (integrated server) — และใน
  โหมดคนเดียว**ไม่ต้องเปิด cheats** เจ้าของโลกสั่ง `/pregen` ได้ทันที
  (permission เต็มเฉพาะเจ้าของโลกคนเดียวเท่านั้น เซิร์ฟจริงยังต้องเป็น op 4)
- **state ของงาน:** `config/timesmp/pregen/<world>.properties` (อ้างอิง
  game directory ของเซิร์ฟ/client ไม่ใช่ working directory ของ process)
- **โลก:** โฟลเดอร์ `worlds/<name>` ข้าง level root (เดิมของ timesmp)
- **ติดตั้ง:** วาง `timesmp-pregen.jar` ใน `mods/` — `setup.sh` ของ
  [`Time-SMP-Server`](https://github.com/TM-Forge/Time-SMP-Server)
  ติดตั้งให้เอง (repo นี้ไม่มี `setup.sh`)
- **CI / release:** push เข้า `main` → release **`latest`** (ชื่อ "Latest build",
  ไม่ใช่ prerelease) — asset: **`timesmp-pregen.jar`**
- **Licence:** GPL-3.0-or-later — ดู [`LICENSE`](LICENSE)

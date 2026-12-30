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
  - `/pregen start <world> <radius>` — เจนโลก/มิติชื่อนั้น (`main`,
    `overworld`, `the_nether`, `the_end` หรือชื่อโลก `worlds/<name>`);
    ชื่อที่ไม่มีมิติโหลดอยู่จะถูกปฏิเสธทันที ไม่สร้างงานค้าง
  - `/pregen pause|resume|cancel [world]` — **ไม่ใส่โลกก็ได้**: ระบบใช้งานที่
    กำลังวิ่งอยู่งานเดียวอัตโนมัติ ถ้ามีหลายงานพร้อมกันจะขึ้นรายการให้ระบุ
    โลก (เช่น `/pregen pause the_nether`)
- **โหมดผู้เล่นคนเดียว (singleplayer):** mod ตั้ง `environment: "*"` จึงโหลดทั้ง
 บนเซิร์ฟเวอร์จริงและใน client ที่เล่นคนเดียว (integrated server) — และใน
  โหมดคนเดียว**ไม่ต้องเปิด cheats** เจ้าของโลกสั่ง `/pregen` ได้ทันที
  (permission เต็มเฉพาะเจ้าของโลกคนเดียวเท่านั้น เซิร์ฟจริงยังต้องเป็น op 4)
- **world border (บาเรียสีฟ้า):** ตอนสั่ง `/pregen start` mod จะตั้งขอบเขตโลก
  วานิลลา (เส้นสีฟ้า) ไว้ที่ขอบนอกสี่เหลี่ยมที่ pregen — ผู้เล่นจะไม่เดินเลยเข้าไป
  ในพื้นที่ที่ยังไม่ถูกเจน ตั้งค่า `worldBorderOnPregen=false` ใน
  `pregen-settings.properties` เพื่อปิด
- **state ของงาน:** `config/timesmp/pregen/<world>.properties` (อ้างอิง
  game directory ของเซิร์ฟ/client ไม่ใช่ working directory ของ process)
- **โลก:** โฟลเดอร์ `worlds/<name>` ข้าง level root (เดิมของ timesmp)
- **ติดตั้ง:** วาง `timesmp-pregen.jar` ใน `mods/` — `setup.sh` ของ
  [`Time-SMP-Server`](https://github.com/TM-Forge/Time-SMP-Server)
  ติดตั้งให้เอง (repo นี้ไม่มี `setup.sh`)
- **CI / release:** push เข้า `main` → release **`latest`** (ชื่อ "Latest build",
  ไม่ใช่ prerelease) — asset: **`timesmp-pregen.jar`**
- **Licence:** GPL-3.0-or-later — ดู [`LICENSE`](LICENSE)

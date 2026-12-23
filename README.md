# Time SMP Pre-Generation (`timesmp-pregen`)

ม็อด pre-generation **อิสระจาก Time SMP โดยสมบูรณ์** — repo นี้มีโค้ดของ pregen
ล้วน ๆ (`studio.timeandtime.pregen` 4 คลาส, ไม่มี mixin, ไม่มีโค้ด timesmp):
สร้าง chunk ของโลกล่วงหน้าและรู้จักโลก Time WorldGen

- **mod id:** `timesmp-pregen` — ต่างจาก `timesmp` จึง**ติดตั้งคู่กับ
  `timesmp.jar` ได้**ใน `mods/` โดยไม่ชนกัน
- **คำสั่ง** (แอดมิน):
  - `/pregen` / `/pregen status [world]` — ดูสถานะ
  - `/pregen start <world> <radius> [nether|end|all]` — เริ่ม pregen (จุดกึ่งกลาง = ตำแหน่งผู้สั่ง)
  - `/pregen pause|resume|cancel <world>`
- **โลก:** โฟลเดอร์ `worlds/<name>` ข้าง level root (เดิมของ timesmp)
- **ติดตั้ง:** วาง `timesmp-pregen.jar` ใน `mods/` — `setup.sh` ของ
  [`Time-SMP-Server`](https://github.com/TMOS-Ecosystem/Time-SMP-Server)
  ติดตั้งให้เอง (repo นี้ไม่มี `setup.sh`)
- **CI / release:** push เข้า `main` → release **`latest`** (ชื่อ "Latest build",
  ไม่ใช่ prerelease) — asset: **`timesmp-pregen.jar`**
- **Licence:** GPL-3.0-or-later — ดู [`LICENSE`](LICENSE)
- **แผนพัฒนา:** [`PLAN-scale-pregen-modmerge.md`](PLAN-scale-pregen-modmerge.md)

# Time SMP — Pre-Generation mod

ม็อด Time SMP สำหรับเซิร์ฟ pre-generation: สร้างโลกไว้ล่วงหน้าและรู้จักโลก
Time WorldGen (`PregenManager`, `TwgWorldInfo`, `RegionChunkChecker`) —
โค้ดหลักเป็น codebase เดียวกับม็อด Time SMP

- **CI / release:** GitHub Actions build บน push → release **`latest`**
  (ชื่อ "Latest build", ไม่ใช่ prerelease) — assets:
  `timesmp-openworld.jar`, `timesmp.jar`, `resourcepack.zip`
- **การติดตั้งเซิร์ฟ:** ใช้ `setup.sh` จาก
  [`TMOS-Ecosystem/Time-SMP-Server`](https://github.com/TMOS-Ecosystem/Time-SMP-Server)
  — repo นี้ไม่มี `setup.sh` (ระบบนั้นอยู่ที่ server repo เท่านั้น)
  ถ้าจะติดตั้งด้วยม็อดแบรนด์นี้:
  `REPO=TMOS-Ecosystem/Time-SMP-Pre-Generation ./setup.sh`
- **แผนพัฒนาที่เกี่ยวกับ pregen:** [`PLAN-scale-pregen-modmerge.md`](PLAN-scale-pregen-modmerge.md)
- **Licence:** GPL-3.0-or-later — ดู [`LICENSE`](LICENSE)

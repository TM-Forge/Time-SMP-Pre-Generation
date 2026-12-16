# ม็อดประสิทธิภาพที่ฝังใน timesmp.jar

ไฟล์นี้คือที่เดียวที่ต้องดูเวลาถามว่า **"ใน jar มีม็อดอะไร เวอร์ชันไหน"**
รายการทั้งหมดถูกฝัง (Jar-in-Jar) ตอน build — ไม่มีกลไกอัปเดตเอง และไม่ปรากฏใน `mods/`

ไฟล์ข้อมูลจริง: [`libs/perf/MANIFEST.json`](libs/perf/MANIFEST.json) (มี sha256 ของทุกไฟล์)
ในตัว jar เองก็มีสำเนาอยู่ที่ `META-INF/timesmp/perf-manifest.json` และหน้าเว็บ `/integrations` แสดงตารางเดียวกัน

## เวอร์ชันปัจจุบัน

| ม็อด | id | เวอร์ชัน | ไฟล์ |
|---|---|---|---|
| Lithium | `lithium` | 0.26.4+mc26.3 | `lithium-fabric-0.26.4+mc26.3.jar` |
| C2ME | `c2me` | 0.4.2-alpha.0.126+26.3 | `c2me-fabric-mc26.3-0.4.2-alpha.0.126.jar` |
| FerriteCore | `ferritecore` | 9.0.0 | `ferritecore-9.0.0-fabric.jar` |
| Krypton | `krypton` | 0.3.2 | `krypton-0.3.2.jar` |
| ModernFix | `modernfix` | 5.27.20-build.2 | `modernfix-5.27.20-build.2.jar` |
| ServerCore | `servercore` | 1.5.21+26.3 | `servercore-fabric-1.5.21+26.3.jar` |
| VMP | `vmp` | 0.2.0+beta.7.238+26.3 | `vmp-fabric-mc26.3-0.2.0+beta.7.238-all.jar` |
| ScalableLux | `scalablelux` | 0.3.0-alpha.0.7+26.3 | `ScalableLux-fabric-mc26.3-0.3.0-alpha.0.7-all.jar` |
| Alternate Current | `alternate-current` | 1.9.0 | `alternate-current-mc26.3-1.9.0.jar` |
| zfastnoise | `zfastnoise` | 1.1.3+26.3 | `zfastnoise-1.1.3+26.3.jar` |
| zconfig | `zconfig` | 1.0.0+26.x | `zconfig-1.0.0+26.x.jar` |
| Structure Layout Optimizer | `structure_layout_optimizer` | 1.1.5+26.3-fabric | `structure_layout_optimizer-1.1.5+26.3-fabric.jar` |
| ResourcefulConfig | `resourcefulconfig` | 6.0.2 | `ResourcefulConfig-6.0.2.jar` |

ทั้งหมด 13 ม็อด · เป้าหมาย Minecraft 26.3 · loader 0.20.1 · Fabric API 0.165.2

**ResourcefulConfig ไม่ใช่ "ม็อดประสิทธิภาพ" แต่ต้องมี**: `structure_layout_optimizer`
ประกาศ `depends: resourcefulconfig *` เป็น hard dependency ถ้าไม่มี เซิร์ฟเวอร์จะบูตไม่ขึ้น

**Clumps ไม่อยู่ในรายการ** เพราะถูกแทนด้วย `ClumpOptimizer` ที่เขียนไว้ในตัวม็อดเอง (`src/main/java/.../perf/ClumpOptimizer.java`) — คุมรัศมีและ config เองได้

## วิธีอัปเดตเวอร์ชัน

```bash
cd Mod
# 1) วางไฟล์ใหม่ทับของเดิมใน libs/perf/ (ลบไฟล์เก่าออกด้วย อย่าให้เหลือสองเวอร์ชัน)
# 2) อัปเดต MANIFEST.json + ตารางด้านบน
python3 tools/perf-manifest.py
# 3) build — ถ้าลืมข้อ 2 build จะล้มพร้อมบอกว่าอะไรไม่ตรง
./gradlew build
```

`verifyPerfManifest` ผูกกับ task `jar` จึงกันสามกรณี:
- มี jar ใน `libs/perf/` ที่ยังไม่ลงทะเบียนใน MANIFEST
- ไฟล์ใน MANIFEST หายไปจากโฟลเดอร์
- sha256 หรือเวอร์ชันใน MANIFEST ไม่ตรงกับ `fabric.mod.json` ใน jar จริง

หลัง build แล้วตรวจได้จากตัว jar เองโดยไม่ต้องมี checkout:

```bash
unzip -p mods/timesmp.jar META-INF/timesmp/perf-manifest.json | jq '.mods[] | "\(.id) \(.version)"'
unzip -p mods/timesmp.jar build-info.json | jq '.builtFor'
```

## ทำไมต้องมีกลไกนี้

ม็อดชุดนี้ไม่ได้อยู่ใน `mods/` จึงไม่ถูกสแกนโดยตัวตรวจอัปเดต (ซึ่งอ่านแค่ `mods/*.jar`)
และไม่มีการอัปเดตตัวเอง — เวอร์ชันที่ได้คือเวอร์ชันที่นั่งอยู่ใน jar ตอน build เท่านั้น
ถ้าไม่มีบันทึกไว้ ก็ต้อง unzip ดูทุกครั้ง หรือไม่มีทางรู้เลย

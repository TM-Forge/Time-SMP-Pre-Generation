# ระบบทั้งหมด แยกตามแบรนด์ (Time SMP)

สองแบรนด์ใช้ฐานโค้ดเดียวกัน (`src/main/java/studio/timeandtime/claimmap`) ต่างกันที่ระบบที่ถอด/เพิ่ม — ตารางนี้คือที่เดียวที่ใช้ดูว่าแบรนด์ไหนมีอะไร ทุกแถวตรวจกับโค้ดจริงแล้ว

- **main** = `timesmp.jar` (รีลีส `latest`) — เซิร์ฟเวอร์ที่รันในเครื่องนี้
- **openworld** = `timesmp-openworld.jar` (รีลีส `openworld-latest`) — ไม่ได้ติดตั้งบนเครื่องนี้

| | main | openworld |
|---|---|---|
| ไฟล์ Java (`src/main`) | 178 | 152 |
| คำสั่งระดับบนสุด (top-level) | 29 | 24 |
| คำสั่งย่อยทั้งหมด (`literal` ไม่ซ้ำ) | 78 | 69 |
| ไฟล์ Mixin | 32 | 28 |
| เทสต์ | 390 | 356 |

`✓` = มีในแบรนด์นั้น · `—` = ไม่มี

## เศรษฐกิจ

| ระบบ | main | openworld | ที่ใช้ |
|---|:---:|:---:|---|
| เงิน/บัญชี + ล็อกอินด้วยรหัส (PBKDF2) | ✓ | ✓ | `/money` `/pay` `/auth` |
| ตลาดผู้เล่น (ตั้งขาย/ซื้อ) | ✓ | ✓ | `/ah` `/buy` |
| ประมูลโฉนดที่ดิน (`/ah cell`) | ✓ | — | `/claim at` |
| ล็อก 1 ชม. ก่อนยกเลิกประมูล/ตลาด | ✓ | ✓ | `marketCancelLockSeconds` |
| ออเดอร์ซื้อ/ขาย (order board) | ✓ | ✓ | `/order` |
| ร้านค้าเซิร์ฟเวอร์ / ราคากลาง | ✓ | ✓ | `/price` → GUI |
| คลังสินค้าเซิร์ฟเวอร์ | ✓ | ✓ | GUI จาก `/price` / `/buy` |
| กล่องจดหมาย (ไอเท็มคืนจากการยกเลิก) | ✓ | ✓ | `/mail` |
| รายงานรายได้/ค่าธรรมเนียมบนเว็บ | ✓ | ✓ | หน้าเว็บ `/economy` `/fees` + `/api/fees.csv` (ไม่ใช่คำสั่งในเกม) |

## ที่อยู่อาศัยและการเดินทาง

| ระบบ | main | openworld | ที่ใช้ |
|---|:---:|:---:|---|
| บ้าน 5 ช่อง (ช่องแรกฟรี) | ✓ | ✓ | `/sethome` `/home` `/delhome` |
| ราคาบ้านแยกตามมิติ (overworld/nether/end) | ✓ | ✓ | `HomeManager.costsFor` |
| วาร์ปหาผู้เล่น | ✓ | ✓ | `/tpa` `/tpaccept` `/tpdeny` `/tpacancel` |
| จุดตายครั้งล่าสุด | ✓ | ✓ | `/d` (พิกัดล่าสุด) · `/sb deaths` (อันดับผู้ตายมากสุด) |
| หลายโลก / หลายมิติ + ป้ายชื่อโลก | ✓ | ✓ | `/main` + `/lobby` (ลงทะเบียนตามชื่อโลกอัตโนมัติ) |
| เลือกโลกผ่าน GUI | ✓ | — | `/wo` |
| โลก `find` (โหลดโดย `setup.sh` จากรีลีส `findmap`) | ✓ | — | `/find` หรือ `/wo` |
| สนาม End (EndArena) | ✓ | — | `world/EndArenaManager` |

## ผู้เล่นและสังคม

| ระบบ | main | openworld | ที่ใช้ |
|---|:---:|:---:|---|
| อันดับ/ป้ายชื่อ/แท็บลิสต์ | ✓ | ✓ | `/sb` |
| เวลาเล่นและกิจกรรม | ✓ | ✓ | `/playtime` |
| สถิติ ขุด/วาง/คราฟต์/ตกปลา/ค้า | ✓ | ✓ | `/mined` `/placed` `/crafted` `/fish` `/traded` |
| สถิติการเดินทาง (เดิน/วิ่ง/ว่าย/เรือ/บิน/ขี่สัตว์) | ✓ | ✓ | `/sb travel` (เหมือน `/walked` `/walk` `/distance`) |
| สกิน | ✓ | ✓ | `/skin` |
| เมนูช่วยเหลือ | ✓ | ✓ | `/help` `/timesmp` |
| แจ้งเตือนแบบ dialog | ✓ | ✓ | `KickNotices` |
| กันบอท/กรองคำสั่ง | ✓ | ✓ | `CommandFilter` |

## เขตที่ดิน (เฉพาะ main)

| ระบบ | main | openworld | ที่ใช้ |
|---|:---:|:---:|---|
| เขต 500×500 ช่อง (จอง/ซื้อ) | ✓ | — | `/map` `/claim` |
| ดูว่าเรายืนช่องไหน | ✓ | — | `/here` |
| เพิ่ม/ลบสมาชิกในเขต | ✓ | — | `/claim add` `/claim remove` |
| โอนกรรมสิทธิ์ | ✓ | — | `/claim tf` |
| วาร์ปไปยังเขต | ✓ | — | `/claim tp` |
| นำโฉนดขึ้นประมูล | ✓ | — | `/claim at` |
| ราคาที่ดินตามทำเล | ✓ | — | `LandPriceService` |
| เปิด/ปิด PvP รายเขต | ✓ | — | `/pvp` |
| สิทธิ์สร้าง/ทำลายในเขต | ✓ | — | `Protection` |
| ล็อกม้า/พาหนะในเขต | ✓ | — | `ClaimRideGuard` `ClaimRidePolicy` |
| กันการบุกรุกเขต | ✓ | — | `claimintrusion/ClaimIntrusionPolicy` |
| ป้องกันฟาร์มในเขต | ✓ | — | `FarmProtectionPolicy` |
| ประกาศเจ้าของเขต | ✓ | — | `ZoneAnnouncer` |
| ประมูลโฉนด (`AuctionManager` อ้าง RegionManager) | ✓ | — | `/ah cell` |

## การต่อสู้

| ระบบ | main | openworld | ที่ใช้ |
|---|:---:|:---:|---|
| แท็กการต่อสู้ (กันหนีกลางไฟต์) | ✓ | ✓ | `CombatTagManager` |
| กฎการฆ่า/ของรางวัล | ✓ | ✓ | `CombatKillPolicy` |
| ดูเอลตัวต่อตัว | ✓ | — | `/duel` `/pl` (สนามอยู่ใน `find`) |
| พอร์ทัล Nether/End | ✓ | — | `PortalGate` `PortalRouting` `PortalReturn` |
| บังคับพอร์ทัล End ในโลกหลัก | ✓ | — | `mixin/EndPortalBlockMixin` |
| ล็อกพอร์ทัลตามโลก | ✓ | — | `mixin/PortalGateMixin` |

## ประสิทธิภาพ

| ระบบ | main | openworld | ที่ใช้ |
|---|:---:|:---:|---|
| รวม XP orb | ✓ | ✓ | `perf/ClumpOptimizer` |
| ลด view distance เมื่อ mspt สูง | ✓ | ✓ | `perf/DynamicDistanceManager` |
| เพดานซิลเวอร์ฟิชแบบไม่ฆ่า | ✓ | ✓ | `perf/SilverfishSoftCap` + `mixin/InfestedSpawnCapMixin` |
| ม็อดประสิทธิภาพฝังใน jar (13 ตัว) | ✓ | ✓ | [PERF_MODS.md](PERF_MODS.md) |

## ของตกพื้น

สองชั้นทำงานเสริมกัน: ชั้นแรกไล่ลบของใน chunk ที่โหลดอยู่ ชั้นที่สองกันของใน chunk ที่ไม่มีคนอยู่ไม่ให้กลับมา

| ระบบ | main | openworld | ที่ใช้ |
|---|:---:|:---:|---|
| ล้างของบนพื้นทุก 30 นาที (เฉพาะ chunk ที่โหลดอยู่) | ✓ | ✓ | `itemClear*` / `GroundItemCleaner.tick` |
| ล้างของทั้งโลกตอนปิดเซิร์ฟเวอร์ | ✓ | ✓ | `itemClearOnShutdown` / `GroundItemCleaner.sweepOnShutdown` |
| ของที่หมด chunk หายเมื่อ chunk กลับมาโหลด | ✓ | ✓ | `itemVanishOnReturn` / `GroundItemVanisher` |

### ล้างของตอนปิดเซิร์ฟเวอร์

เรียกจาก `ClaimMap` ใน `ServerLifecycleEvents.SERVER_STOPPING` ก่อน `worldBackup` — จุดนี้สำคัญเพราะ backup จะได้เก็บโลกที่ล้างแล้ว ไม่ใช่เก็บของที่พรุ่งนี้จะหาย

```properties
itemClearOnShutdown=true
```

ตั้ง `false` ได้ถ้าไม่อยากให้ของบนพื้นหายตอนรีสตาร์ท

**ขอบเขตที่ทำได้จริง** — เก็บได้เท่าที่ `level.getAllEntities()` เห็น คือ chunk ที่ยังโหลดอยู่ เท่านั้น chunk ที่หลุดจาก memory ไปแล้วเรียกคืนไม่ได้ เพราะทุก query สาธารณะวิ่งผ่าน `EntitySectionStorage.forEachAccessibleNonEmptySection` ซึ่งข้าม section ที่ `Visibility.isAccessible()` เป็น false — ไม่มีทางลิสต์ได้ถ้าไม่บังคับโหลด

ของใน chunk ที่หลุด memory ไปแล้วจึงเป็นหน้าที่ `GroundItemVanisher` (ติด tag ตอน demote, ปฏิเสธตอนโหลดกลับ)

### ลำดับการทำงานของ `GroundItemVanisher`

ไม่มีการบังคับโหลด chunk เลย — อาศัยจุดที่ของ *ออกจาก* และ *กลับเข้า* หน่วยความจำ

| ขั้น | จุดในโค้ด | เกิดอะไร |
|---|---|---|
| 1 | `ServerLevel$EntityCallbacks.onTrackingEnd` → `PersistentEntitySectionManager.stopTracking` | Fabric ยิง `ServerEntityEvents.ENTITY_UNLOAD` (inject ที่ `TAIL`) |
| 2 | `GroundItemVanisher.onUnload` → `mark` → `Entity.addTag` | ติด tag `timesmp_stale_drop` ให้ `Tag` set ของ entity |
| 3 | `PersistentEntitySectionManager.processChunkUnload` → `EntityStorage.storeEntities` | serialize NBT — **tag ติดไปกับดิสก์** เพราะ `Entity.save` เขียน `Tags` |
| 4 | `processPendingLoads` → `addEntity(entity, loadedFromDisk=true)` | Fabric ยิง `SERVEREntityEvents.ALLOW_LOAD` (inject ที่ `HEAD`) |
| 5 | `GroundItemVanisher.onAllowLoad` คืน `false` | `CallbackInfoReturnable.cancel()` → entity ไม่ถูกเพิ่มเข้าโลก |

จุดที่ต้องระวัง: `storeChunkSections` เรียก `storeEntities` **ก่อน** `unloadEntity` แต่ `stopTracking` (จุดที่ยิง `ENTITY_UNLOAD`) มาจาก `updateChunkStatus(..., HIDDEN)` ซึ่งเกิดตอน `demoteFullChunk` — คนละจังหวะกับการเซฟ ของที่อยู่ใน chunk ที่กำลังจะเซฟจึงติด tag ทันก่อนเขียน NBT ในรอบถัดไป ไม่ใช่หลังเซฟ

ยืนยันกับโลกจริง: chunk ใน `world/dimensions/minecraft/overworld/entities` 24 chunk มี `Tags: ["timesmp_stale_drop"]` อยู่บนดิสก์แล้ว (เส้นทาง `Entities → Tags → Item → id`)

## โลกและสภาพแวดล้อม

| ระบบ | main | openworld | ที่ใช้ |
|---|:---:|:---:|---|
| เวลาจริง / อากาศจริง | ✓ | ✓ | `world/RealWorldSync` |
| นาฬิกาโลก + งานตามเวลา | ✓ | ✓ | `/time` `world/GameClock` |
| สำรองโลกอัตโนมัติ | ✓ | ✓ | `world/WorldBackupManager` |
| สร้างโลกล่วงหน้า (pregen) | ✓ | ✓ | `/pregen` `world/PregenManager` |
| รีสตาร์ทเซิร์ฟเวอร์ตามเวลา | ✓ | ✓ | `AutoRestartScheduler` |
| โหลด/ปลดโหลดโลกที่ไม่ได้ใช้ | ✓ | ✓ | `worldIdleUnloadSeconds` `WorldScanner` |
| กันโพรแทกต์พื้นที่ spawn | ✓ | ✓ | `WorldSpawnProtection` |
| ตกแต่ง lobby | ✓ | ✓ | `LobbyDecorationGuard` `LobbyDecorPolicy` |
| ระเบิดไม่ทำลายบล็อกใน lobby | ✓ | — | `mixin/ServerExplosionMixin` |
| กันเหยียบฟาร์มแลนด์ | ✓ | — | `mixin/FarmlandTrampleMixin` |

## Discord

| ระบบ | main | openworld | ที่ใช้ |
|---|:---:|:---:|---|
| บอท Discord (คำสั่ง/ประกาศ) | ✓ | ✓ | `DiscordBridge` `DiscordGateway` `DiscordRest` |
| กระดานประมูล/ออเดอร์ลง Discord | ✓ | ✓ | `AuctionBoardDiscord` `OrderBoardDiscord` |
| ผูกบัญชีเกมกับ Discord | ✓ | ✓ | `LinkManager` (ผ่าน `AuthGate`) |

## หน้าเว็บสถานะ (read-only)

| ระบบ | main | openworld | ที่ใช้ |
|---|:---:|:---:|---|
| เว็บ `:8010` (ย้ายพอร์ตตอน reload ได้) | ✓ | ✓ | `status/StatusHttpServer` |
| เก็บสถิติย้อนหลัง + CSV | ✓ | ✓ | `StatusHistoryStore` `StatusCsv` |
| ตรวจอัปเดตม็อดผ่าน Modrinth | ✓ | ✓ | `ModrinthUpdater` |
| แสดงม็อดที่ฝังใน jar | ✓ | ✓ | `/integrations` |
| อัปเดต timesmp.jar จากหน้าเว็บ | ✓ | ✓ | `ModUpdateService` |
| บันทึกการกระทำ (audit) | ✓ | ✓ | `AuditLog` |
| วัดไฟ/CPU จากข้อมูลจริง | ✓ | ✓ | `EnergyMeter` `PowerModel` `HostMetrics` |

## การเข้าถึงเซิร์ฟเวอร์

| ระบบ | main | openworld | ที่ใช้ |
|---|:---:|:---:|---|
| คนที่ 11+ ถูกปฏิเสธ (`server_full`) | ✓ | — | ไม่มี `PlayerListFullRelayMixin` |
| คิวเมื่อคนเต็ม (ไม่เตะทิ้ง) | — | ✓ | `/queue` `LoginQueue` + `mixin/PlayerListFullRelayMixin` |
| นอนแล้วข้ามคืน (vanilla) | ✓ | — | ไม่มี mixin |
| นอนแล้วข้ามคืนไม่ได้ | — | ✓ | `mixin/SleepNoSkipMixin` |

## รูปภาพ/แผนที่ศิลปะ (เฉพาะ main)

| ระบบ | main | openworld | ที่ใช้ |
|---|:---:|:---:|---|
| แปลงรูปเป็นแผนที่ | ✓ | — | `/img` (`image/ImageStore` `MapArtConverter`) |

## ระบบที่ฝังในตัวม็อดแทนม็อดภายนอก (ทั้งสองแบรนด์)

| เดิม | แทนด้วย | เหตุผล |
|---|---|---|
| Clumps | `perf/ClumpOptimizer` | คุมรัศมี/ค่าเองได้ ไม่ต้องพึ่งม็อดนอก |
| `modo.zip` | `libs/perf/` 13 ม็อด | modo ส่งเวอร์ชันเก่ากว่าและซ้ำกับที่ฝังอยู่แล้ว |

ดูเวอร์ชันม็อดประสิทธิภาพทั้งหมดที่ [PERF_MODS.md](PERF_MODS.md)
การเทียบสองแบรนด์แบบละเอียด (ขนาด, mixin, config, คำสั่ง ที่ต่างกัน) อยู่ที่ [BRANDS.md](BRANDS.md)
คำสั่งทั้งหมดที่ผู้เล่นใช้ได้อยู่ที่ [COMMANDS.md](COMMANDS.md)

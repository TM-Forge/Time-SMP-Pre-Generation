# ระบบทั้งหมดในม็อด Time SMP

สองแบรนด์ใช้ฐานโค้ดเดียวกัน (`src/main/java/studio/timeandtime/claimmap`) ต่างกันที่ระบบที่ถอด/เพิ่ม
ตารางนี้คือที่เดียวที่ใช้ดูว่าแบรนด์ไหนมีอะไร

- **main** = `timesmp.jar` (รีลีส `latest`) — เซิร์ฟเวอร์ที่รันในเครื่องนี้
- **openworld** = `timesmp-openworld.jar` (รีลีส `openworld-latest`) — ไม่ได้ติดตั้งบนเครื่องนี้

## สรุปตัวเลข

| | main | openworld |
|---|---|---|
| ไฟล์ Java (`src/main`) | 178 | 152 |
| คำสั่งที่ลงทะเบียน (ไม่ซ้ำ) | 78 | 69 |
| เทสต์ | 390 | 356 |

## ระบบที่มีทั้งสองแบรนด์

### เศรษฐกิจ
| ระบบ | คำสั่ง / ที่ใช้ | คลาสหลัก |
|---|---|---|
| เงินและบัญชี (login ด้วยรหัส, PBKDF2) | `/money` `/pay` `/auth` | `EconomyManager` `AccountManager` `PasswordHasher` |
| ตลาดผู้เล่น (ตั้งขาย/ซื้อ) | `/ah` `/buy` `/cancel` | `PlayerMarket` `BuyGui` |
| ประมูลที่ดิน (มีค่าธรรมเนียม, anti-snipe, ล็อก 1 ชม.) | `/ah` (แท็บประมูล) | `AuctionManager` `AuctionGui` |
| ออเดอร์ซื้อ/ขาย (order board) | `/order` | `OrderManager` `OrderGui` |
| ร้านค้าเซิร์ฟเวอร์ | `/shop` ผ่าน GUI | `ShopManager` `SellGui` `PriceGui` |
| ราคาไดนามิก + ประวัติราคา | `/price` | `PriceService` `PriceHistoryStore` `PriceMath` |
| ส่งของ/คลังส่วนตัว | `/warehouse` | `ServerWarehouse` `WarehouseShop` `PlayerItemStore` |
| กล่องจดหมาย (ของคืนจากการยกเลิก) | `/mail` | `MailboxManager` `MailGui` |
| ค่าธรรมเนียม/รายงานรายได้ | หน้าเว็บ `/economy` `/fees` | `IncomeReport` `PlayerLedgerReport` |

### ที่อยู่อาศัยและการเดินทาง
| ระบบ | คำสั่ง | คลาสหลัก |
|---|---|---|
| บ้าน (มีค่าซื้อเพิ่มตามจำนวน) | `/sethome` `/home` `/delhome` | `HomeManager` `HomeGui` |
| วาร์ปหาผู้เล่น | `/tpa` `/tpaccept` `/tpdeny` `/tpacancel` | `TeleportManager` `TpaGui` |
| สถานที่ตายครั้งล่าสุด | `/death` `/deaths` | `LastDeathStore` |
| หลายโลก / หลายมิติ + ป้ายชื่อโลก | — | `WorldManager` `WorldDefinition` `WorldLabels` |
| โลก `find` (โหลดโดย `setup.sh` จากรีลีส `findmap`) | มี | ไม่มี (ถ้ามีจะถูกลบ) |

### ผู้เล่นและสังคม
| ระบบ | คำสั่ง / ที่ใช้ | คลาสหลัก |
|---|---|---|
| อันดับ/ป้ายชื่อ/แท็บ | `/sb` | `ScoreboardGui` `TabListManager` `ActionBar` |
| เวลาเล่นและกิจกรรม | `/playtime` | `PlaytimeStore` `PlayerActivityTracker` |
| สถิติการขุด/วาง/คราฟต์/ตกปลา/ค้า | `/mined` `/placed` `/crafted` `/fish` `/traded` | `PlacedTracker` `SalesTracker` `PurchaseTracker` |
| สกิน | `/skin` | `SkinUrlGuard` `skin/` |
| ช่วยเหลือ / รายการคำสั่ง | `/help` `/timesmp` | `HelpGui` `ClaimCommands` |
| แจ้งเตือนแบบ dialog | — | `KickNotices` `NotifySounds` |
| ระบบล็อกอิน/กันบอท | — | `AuthGate` `CommandFilter` |

### ประสิทธิภาพ
| ระบบ | ที่ใช้ | คลาสหลัก |
|---|---|---|
| รวม XP orb | อัตโนมัติ | `ClumpOptimizer` |
| ลด view distance เมื่อ mspt สูง | `dynamicDistance*` | `DynamicDistanceManager` |
| เพดานซิลเวอร์ฟิชแบบไม่ฆ่า | `silverfishSoftCap*` | `SilverfishSoftCap` |
| โหลดม็อดประสิทธิภาพ 13 ตัว | ฝังใน jar | ดู [PERF_MODS.md](PERF_MODS.md) |

### ของตกพื้น
| ระบบ | ที่ใช้ | คลาสหลัก |
|---|---|---|
| ล้างของทุก 30 นาที (เฉพาะ chunk ที่โหลด) | `itemClear*` | `GroundItemCleaner` |
| ของหายเมื่อ chunk ถูกโหลดใหม่ | `itemVanishOnReturn` | `GroundItemVanisher` |

### โลกและสภาพแวดล้อม
| ระบบ | ที่ใช้ | คลาสหลัก |
|---|---|---|
| เวลาจริง / อากาศจริง | `lobbyRealTime`, `lobbyWeather*` | `RealWorldSync` `GameClock` |
| นาฬิกาโลก + งานตามเวลา | `/time` | `GameClock` `WorldConfig` |
| สำรองโลกอัตโนมัติ | — | `WorldBackupManager` |
| สร้างโลกล่วงหน้า (pregen) | `/pregen` | `PregenManager` `RegionChunkChecker` |
| รีสตาร์ทเซิร์ฟเวอร์ตามเวลา | `autoRestart*` | `AutoRestartScheduler` |
| โหลด/บันทึกโลกที่ไม่ได้ใช้ | `worldIdleUnloadSeconds` | `WorldScanner` `WorldState` |

### Discord
| ระบบ | ที่ใช้ | คลาสหลัก |
|---|---|---|
| บอท Discord (คำสั่ง, ประกาศ) | `discord*` | `DiscordBridge` `DiscordGateway` `DiscordRest` |
| กระดานประมูล/ออเดอร์ลง Discord | — | `AuctionBoardDiscord` `OrderBoardDiscord` |
| ผูกบัญชีเกมกับ Discord | `/link` | `LinkManager` |

### หน้าเว็บสถานะ (read-only)
| ระบบ | ที่ใช้ | คลาสหลัก |
|---|---|---|
| เว็บ `:8010` (ตั้งพอร์ตได้, ย้ายพอร์ตตอน reload ได้) | `statusWeb*` | `StatusHttpServer` `StatusJson` |
| เก็บสถิติย้อนหลัง + CSV | `statusHistory*` | `StatusHistoryStore` `StatusCsv` |
| ตรวจอัปเดตม็อดผ่าน Modrinth | `statusModrinth*` | `ModrinthUpdater` |
| ดูม็อดฝังใน jar | หน้า `/integrations` | `ModrinthUpdater.bundledJson()` |
| อัปเดต timesmp.jar จากหน้าเว็บ | `statusModUpdate*` | `ModUpdateService` |
| ไฟล์บันทึกการกระทำ (audit) | หน้า `/admin` | `AuditLog` |
| วัดไฟ/CPU จากข้อมูลจริง | `statusPower*` | `EnergyMeter` `PowerModel` `HostMetrics` |

### ระบบป้องกันและกฎ
| ระบบ | ที่ใช้ | คลาสหลัก |
|---|---|---|
| แท็กการต่อสู้ (กันหนีกลางไฟต์) | `combatTag*` | `CombatTagManager` |
| กฎการฆ่า/ของรางวัล | — | `CombatKillPolicy` |
| กันโพรแทกต์พื้นที่ spawn | — | `WorldSpawnProtection` |
| ล็อกประตู/nether ตามโลก | — | `PortalGate` `PortalRouting` `PortalReturn` |

## ระบบที่มีเฉพาะ main

ระบบที่ถอดออกจาก openworld เพราะเป็นเซิร์ฟเวอร์เปิด ไม่มีการจองที่ดิน

| ระบบ | คำสั่ง | คลาสหลัก |
|---|---|---|
| เขตที่ดิน 500×500 ช่อง (จอง/ซื้อ/โอน/เพิ่มเพื่อน) | `/map` `/claim` `/here` `/cell` | `RegionManager` `ClaimMapGui` `ClaimListGui` `ClaimMembersGui` `ZoneAnnouncer` |
| กฎการป้องกันเขต (PvP, สิทธิ์สร้าง/ทำลาย) | `/pvp` | `Protection` `ClaimRideGuard` `ClaimRidePolicy` |
| ราคาที่ดินตามทำเล | `/claim at` | `LandPriceService` |
| ระบบต่อสู้ตัวต่อตัว | `/duel` | `duel/DuelManager` `DuelGui` `DuelCommands` |
| รูปภาพ/แผนที่ศิลปะ | `/image` | `image/ImageStore` `MapArtConverter` `ImageCommands` |
| กันการบุกรุกเขต | — | `claimintrusion/ClaimIntrusionPolicy` |
| ป้องกันฟาร์มในเขต | — | `FarmProtectionPolicy` |
| บังคับพอร์ทัล End ในโลกหลัก | — | `mixin/EndPortalBlockMixin` |

## ระบบที่มีเฉพาะ openworld

| ระบบ | คำสั่ง / ที่ใช้ | คลาสหลัก |
|---|---|---|
| คิวเข้าคิวเมื่อเต็ม (10 คน → คนต่อไปรอ ไม่ถูกเตะทิ้ง) | `/queue` | `LoginQueue` + `mixin/PlayerListFullRelayMixin` |
| นอนแล้วข้ามคืนไม่ได้ (กันข้ามกลางวัน) | — | `mixin/SleepNoSkipMixin` |

## ระบบที่ฝังในตัวม็อดแทนม็อดภายนอก

| เดิม | แทนด้วย | เหตุผล |
|---|---|---|
| Clumps | `perf/ClumpOptimizer` | คุมรัศมี/ค่าเองได้ ไม่ต้องพึ่งม็อดนอก |
| mods/ modo.zip | `libs/perf/` 13 ม็อด | modo ส่งเวอร์ชันเก่ากว่าและซ้ำกับที่ฝังอยู่แล้ว |

ดูเวอร์ชันม็อดประสิทธิภาพทั้งหมดที่ [PERF_MODS.md](PERF_MODS.md)
คำสั่งทั้งหมดที่ผู้เล่นใช้ได้อยู่ที่ [COMMANDS.md](COMMANDS.md)

# Time SMP — สรุปงานรอบล่าสุด (2026-12-13 → 2026-12-14)

> เอกสารสรุปการเปลี่ยนแปลง (changelog) ของม็อด Time SMP (`TimeAndTimeStudio/Mod`)
> และการตั้งค่าเซิร์ฟเวอร์ที่เกี่ยวข้อง จัดทำเมื่อ **2026-12-14**
> ยังคง TML identifier และเครดิต upstream ไว้ครบถ้วน

- **Repo:** `TimeAndTimeStudio/Mod` (branch `main`)
- **Commit ล่าสุด:** `402a4d5`
- **Jar release `latest` (ล่าสุด):** commit `402a4d5` — sha256 `c80e65e11f2372e0a1f45344c1a4170b853e65254f15a5ad948c71683c3610d9`
- **Jar ที่ติดตั้งบนเซิร์ฟเวอร์:** `mcserver/mods/timesmp.jar` — sha256 `68d9bbe224fb073d65dc2d779c5a548190db6b98c69a7cebe142408a69e1aacd` (commit `dc88bb6`) → **ยังไม่ deploy fix `d35136b`/`402a4d5`** (ต้อง restart)
- **CI รอบสุดท้าย:** `49197720722` (success)
- **สถานะเซิร์ฟเวอร์:** กำลังรันอยู่ (healthz OK) — รัน jar เก่า

---

## 1. สรุป Commit ทั้งหมด

| Commit | หัวข้อ | ไฟล์ที่แตะ (สรุป) |
|---|---|---|
| `402a4d5` | test: ทำเทสต์ราคาที่ดินให้ deterministic (ฉีดนาฬิกา) | `LandPriceService.java`, `LandPriceServiceTest.java` |
| `d35136b` | fix: anti-xray crash เมื่อขุดบล็อกติดขอบล่างโลก | `antixray/AntiXrayUpdater.java`, `AntiCheatAndXrayTest.java` |
| `dc88bb6` | kick: แจ้งเตือนการเตะ anti-fly ของ vanilla ไปช่อง Discord | `KickNotices.java`, `mixin/FlyingKickNoticeMixin.java`, `timesmp.mixins.json`, `KickNoticesTest.java` |
| `2ba12e7` | discord: บล็อก mention + DM แจ้งเตือน; combat-log ไปช่อง anticheat | `CombatTagManager.java`, `DiscordBridge.java`, `DiscordRest.java`, `DiscordMentionTest.java` |
| `c4c8ab4` | chore: ลบ method ที่ไม่ใช้ + ลบ SVG icon ต้นฉบับ | ไฟล์ `.java` หลายไฟล์, `icons/svg/*` |
| `1fe1a1a` | icons: ย้าย texture UI ไป `icons/` แล้ว build pack จากโฟลเดอร์นั้น | `build.gradle`, `build.yml`, `icons/*`, `README.md` |
| `e43f9ca` | announce: ตัดไอคอนนำหน้า; โพสต์การ์ด Discord embed | `DiscordBridge.java`, `StatusHttpServer.java`, `admin.html`, `AnnounceMessageTest.java` |
| `6654159` | admin: แสดงสถานะตารางราคาบนแดชบอร์ด | `StatusHttpServer.java`, `admin.html`, `app.js`, `PriceServiceTest.java` |
| `931959a` | prices: ประทับเวลา rebalance; ตาราง local ไม่มีวัน stale | `PriceService.java`, `default-prices.json` |
| `46aa2d1` | fix: combat-log penalty ถูกข้ามหลังผู้เล่นถูก remove | `ClaimMap.java`, `CombatTagManager.java` |
| `fc6c3b9` | anticheat: กัน rubberband flag ซ้ำการเคลื่อนไหวเดิม | `AntiCheatManager.java` |
| `adaff2b` | rebalance ราคาฐานตาม rarity; ทำตารางราคาเต็ม | `docs/PRICES.md`, `default-prices.json` |
| `f23c6aa` | fix: combat-log kill ยกเลิกกลางทาง (logger รอด) | `CombatTagManager.java` |
| `78deb7e` | fix: เสียงแจ้งเตือนไม่ถึงผู้เล่น; เพิ่ม cue เศรษฐกิจ/ออเดอร์ | `NotifySounds.java` + GUI หลายไฟล์ |
| `0fe947f` | web: ส่งประกาศไปเซิร์ฟเวอร์ + Discord จากหน้าแอดมิน | `StatusHttpServer.java`, `admin.html`, `app.js`, `DiscordBridge.java` |
| `f5d2f7d` | threads: ตั้งชื่อ background task ให้อ่านง่าย/ไม่ซ้ำ | `Threads.java` + หลายไฟล์ |
| `9adc7a5` | discord: offline wipe ลบทุกข้อความตาม rate limit | `DiscordRest.java`, `ClaimMapConfig.java`, `DiscordBridge.java` |

---

## 2. ราคา (Price Rebalance by Rarity)

**ปัญหา:** ราคาฐานไม่สอดคล้องกับความหายาก (หญ้า/ของพื้นๆ แพงเกิน, ลูทหายากถูกเกิน)

| หัวข้อ | รายละเอียด |
|---|---|
| ไอเท็มที่มีราคาทั้งหมด | **1,551** รายการ |
| ปรับในรอบนี้ | **325** รายการ |
| เอกสารอ้างอิง | `Mod/docs/PRICES.md` (ตารางเต็ม) |
| ไฟล์ที่เกมอ่านจริง | `config/timesmp/prices.json` |
| เทมเพลตติดตั้งใหม่ | `Mod/src/main/resources/default-prices.json` |

### สูตรราคา (ระบบเศรษฐกิจ / ราคากลาง)
| รายการ | สูตร | ใช้ที่ไหน |
|---|---|---|
| ผู้เล่นขายให้เซิร์ฟ | `base × 70% × demandMultiplier` | `/sell` (ร้านรับซื้อ) |
| ราคา "ซื้อ" อ้างอิง | `base × 130% × demandMultiplier` | แสดงราคา/กระดานออเดอร์ (`OrderGui`) |
| ตัวคูณอุปสงค์ | `max(0.20, 1 / (1 + sold × 0.0015))` | มีผลทั้งสองฝั่ง |

> ⚠️ **อย่าสับสน:** `130%` เป็นเพียง **ราคาอ้างอิง** ที่ใช้แสดงผล/ตั้งออเดอร์ — **ร้านที่ผู้เล่นซื้อของจริงคือ "ร้านคลังเซิร์ฟเวอร์"** ซึ่งคิดราคา **5 เท่าของราคารับซื้อ** (ดูหัวข้อถัดไป)

### ร้านคลังเซิร์ฟเวอร์ (Warehouse Shop = ร้านที่ซื้อของจริง)
| รายการ | ค่า/สูตร |
|---|---|
| ราคาที่ผู้เล่นซื้อ | `warehouseShopMultiplier(5) × sellPrice` = `5 × (base × 70% × demand)` |
| surge | +`warehouseShopSurgePerUnitPercent` (2)% ต่อชิ้นที่ถูกซื้อไปแล้ว, เพดาน +`warehouseShopSurgeMaxPercent` (300)% |
| ตัวอย่าง (base 100) | ผู้เล่นขายได้ 70 · ร้านคลังขาย **350** · ถ้า surge เต็ม → 1,400 |
| ของที่ขาย | ของในคลังที่ผู้เล่นขายให้เซิร์ฟ (`/sell`) |
| วิธีเปิด | เมนู `/buy` → GUI ตลาด → ปุ่มร้านคลัง (`WarehouseShopGui`) |
| เหตุผล | เป็น "ร้านสะดวกซื้อ" ให้ซื้อของกลับคืนได้ แต่แพง (5×) + ยิ่งมีคนซื้อราคายิ่งขึ้น → กันปั่นของผ่านคลัง + ดูดเงินออกระบบ |

### ชั้นความหายาก (Rarity Tiers)
| Tier | ช่วงราคาฐาน | ตัวอย่าง |
|---|---|---|
| **SS** | 1000+ | Dragon Egg, Block of Netherite, Elytra |
| **S** | 250–999 | Shulker Box, Trident, Totem of Undying |
| **A** | 80–249 | Saddle, Name Tag, Bundle |
| **B** | 25–79 | Bucket, Iron Ingot, Gunpowder |
| **C** | 10–24 | Gold Ingot, Glowstone, Blue Orchid |
| **D** | 5–9 | Coal, Copper Ingot, Glass |
| **E** | 2–4 | Oak Log, Cobblestone, Poppy |
| **F** | 1 | Dirt, Short Grass, Oak Leaves, Wheat Seeds |

### ตัวอย่างการปรับที่สำคัญ
| กลุ่ม | ตัวอย่าง |
|---|---|
| พืชคลุมดิน/วัชพืช | หญ้า-เฟิร์น 15 → 1, pink_petals 15 → 4 |
| ลูทเฉพาะจุด | อานม้า 20 → 120, ป้ายชื่อ 3 → 80, ไข่สนิฟเฟอร์ 15 → 650 |
| เกราะสัตว์ | เกราะม้าเหล็ก 90 → 60, เพชร 450 → 1,000 |
| กล่องโชร์กเกอร์ (ย้อมสี) | 600 → 260 (เท่ากล่องเปล่า) |
| เศษเครื่องปั้น | 180 → 50 |

### พฤติกรรม staleness
| แหล่งราคา | พฤติกรรม |
|---|---|
| `prices.json` (local) | **ไม่มีวัน stale** (ใช้ทันที) |
| Remote (default จาก release) | stale หลัง 1 ชั่วโมง |
| `fetchedAt` | ประทับเวลา rebalance เพื่อตรวจความสด |

---

## 3. ระบบ Claim (เขตที่ดิน) — อ้างอิง

> ระบบนี้มีอยู่ก่อนรอบนี้ (ไม่ใช่การเปลี่ยนแปลงใหม่) แต่เดิมตกหล่นจากเอกสาร จึงเพิ่มไว้ให้ครบ

**แนวคิด:** โลกที่ claim ได้ถูกแบ่งเป็นช่อง (cell) ขนาด `cellSize = 500` บล็อก ผู้เล่นเป็นเจ้าของช่องได้ และให้สิทธิ์สมาชิกได้

### โครงสร้าง
| หัวข้อ | รายละเอียด |
|---|---|
| หน่วยที่ดิน | ช่อง (cell) id = `"cx,cz"` ; ขนาด `cellSize=500` บล็อก (ตั้งได้ 16–10000) |
| ข้อมูล cell | `ownerUuid`, `ownerName`, `members[]`, `pvp` (เปิด/ปิด PvP, ค่าเริ่ม `true`) |
| สิทธิ์ | เจ้าของ + สมาชิก (`hasAccess`) เท่านั้น |
| จำกัดจำนวน | `maxCellsPerPlayer=0` (0 = ไม่จำกัด) |
| โลกที่ใช้ระบบ | เฉพาะ claimable worlds (`RegionManager.isClaimableWorld`) — lobby/โลกอื่นไม่มีการคุ้มกัน |
| ไฟล์ข้อมูล | `config/timesmp/regions.json` (จัดการโดย `RegionManager`) |

### คำสั่ง
| คำสั่ง | ความหมาย |
|---|---|
| `/claim` | เปิดเมนู/help จัดการเขต |
| `/claim add <ผู้เล่น>` | เพิ่มสมาชิกในเขตที่ยืนอยู่ |
| `/claim remove <ผู้เล่น>` | ลบสมาชิก |
| `/claim tp <cellId>` | วาปไปเขตที่ระบุ (มี warmup) |
| `/claim tf <ผู้เล่น>` | โอนเขต (transfer) |
| `/claim at <startPrice> [hours]` | เปิดประมูลเขต (claim auction) |
| `/timesmp transfer <cx> <cz> <player>` | (แอดมิน) โอนเขต |
| `/timesmp reload` | (แอดมิน) โหลด config ใหม่ |

### การป้องกัน (Protection)
| การกระทำในเขตคนอื่น | ถูกบล็อก |
|---|---|
| ขุดบล็อก | ✅ |
| วาง/ใช้บล็อก | ✅ |
| โจมตีบล็อก | ✅ |
| เปิดหีบ/ใช้ไอเทมกับบล็อก | ✅ |
| ใช้/ตี entity (สัตว์, ป้าย, ภาพ, กรอบรูป, โมเดล) | ✅ (ยกเว้นผู้เล่น) |
| PvP | ตาม `pvp` flag ของเขตนั้น (wilderness = เปิดเสมอ) |
| แอดมิน (`COMMANDS_ADMIN`) | ข้ามได้ |
| ข้อยกเว้น | lobby เดินได้/ใช้ประตู-ปุ่มได้; The End เกาะหลักมีกฎแยก; โลกที่ไม่ claim ได้ = ไม่บล็อก |

### ราคาที่ดิน (LandPriceService)
| หัวข้อ | ค่า |
|---|---|
| ใช้ตอน | ซื้อเขตผ่านเมนู `ClaimMapGui` (`currentPrice()`) |
| ไฟล์เก็บ | `config/timesmp/land-price.json` |
| ราคาต่ำสุด (floor) | 100,000 eria |
| ราคาสูงสุด (ceiling) | 1,000,000 eria |
| เมื่อมีคนซื้อ | +30,000 eria |
| decay | −15,000 eria/ชั่วโมง เมื่อไม่มีคนซื้อ (ลงถึง floor) |

### กันพาหนะเข้าเขต (ClaimRideGuard)
| หัวข้อ | รายละเอียด |
|---|---|
| จับอะไร | เรือ/รถราง (`VehicleEntity`), ม้าเชื่อง, สัตว์ที่มีอาน (ไม่จับ pet) |
| ตอนขี่เข้าเขตต่างถิ่น | เตือน + **วาปกลับออกนอกเขต** (ไม่แบน/ไม่เตะ) |
| Sweep | ทุก `claimRideSweepSeconds` (5 วิ) กวาดพาหนะไร้คนขี่ที่ค้างในเขต |
| คีย์คอนฟิก | `claimRideGuard=true`, `claimRideSweepSeconds=5`, `claimRideGuardMessage` |
| การแจ้ง | ในเกมเท่านั้น (ActionBar + แชท) — **ไม่มี Discord** |
| ผู้ข้ามได้ | แอดมิน, spectator |

---

## 4. Combat-Log (การหนีการต่อสู้)

| หัวข้อ | ก่อน | หลัง |
|---|---|---|
| Kill path | ถูกยกเลิกกลางทาง / ถูกข้ามหลังผู้เล่น remove | แก้ให้ kill ทำงานถูกต้อง (`46aa2d1`, `f23c6aa`) |
| การประกาศ | ประกาศในแชทเกมให้ **ทุกคน** เห็น | ส่งเข้า Discord `1580882988621635625` + server log |
| ฟังก์ชันที่ใช้ | `broadcastSystemMessage` | `notifyCombatLog()` → `DiscordBridge.sendAnticheat()` |
| ตัวนับของ ray_ | 4 ครั้ง | 12-12 18:49, 12-13 17:58, 12-13 19:23, 12-13 20:25 |
| ตัวนับของ KOPEKUP | 2 ครั้ง | 12-11 22:17, 12-13 13:42 |

> หมายเหตุ: การตายเองยังมีข้อความ death ปกติอยู่; ที่ย้ายคือ "ประกาศโทษ combat-log" เท่านั้น

---

## 5. Anti-Cheat / Anti-Xray

### Anti-Cheat
| หัวข้อ | รายละเอียด |
|---|---|
| ปัญหา | rubberband ทำให้ตรวจ movement เดิมซ้ำ → flag ทับถม |
| แก้ | `fc6c3b9` — flag ได้สูงสุดครั้งเดียวต่อหน้าต่าง 2 วินาที |
| โหมด | `antiCheatMode=enforce` (`monitor` / `enforce` / `off`) |
| Checks ที่มี | `Fly` (ลอย/ค้างกลางอากาศ, flag 7), `Speed` (6), `VClip` (6), `Timer` (4), `BadPackets` (10), `AutoClicker` (5), `Reach`/`ReachBreak`/`FastBreak`, `WallHit`/`MultiAura`/`Nuker` (8), `XRayRatio` (แจ้งเตือน) |
| เกณฑ์เตะ | `VL ≥ max(10, antiCheatKickVl)` — ตั้งไว้ **20** |
| การแจ้งเตือน | เข้า Discord `discordAnticheatChannelId` เท่านั้น (ไม่เข้าแชทเกม) |
| ยกเว้น (skip) | elytra, mayfly, levitation, slow falling, water/lava, climbable, grace หลังโดนดาเมจ |

### Anti-Xray
| หัวข้อ | รายละเอียด |
|---|---|
| แนวคิด | ซ่อนแร่/หีบที่ฝังอยู่ตอน serialize chunk packet (โหมด 1 = ไม่ใส่แร่ปลอม) |
| Engine | `antixray/AntiXrayEngine` — ทำบน **สำเนา** section ไม่แก้ chunk จริง → ปลอดภัยกับ C2ME/Lithium |
| reveal | `antixray/AntiXrayUpdater.revealAround` — บังคับ block update รอบจุดที่ขุด/ตี/ระเบิด ให้แร่ที่ซ่อนอยู่เผยทันที |
| ข้อยกเว้น | lobby และ The End ไม่ obfuscate; Nether ไม่จำกัดความสูง (`antiXrayMaxY`) |
| คีย์คอนฟิก (live) | `antiXrayEnabled=true`, `antiXrayMode=1`, `antiXrayMaxY=128`, `antiXrayUpdateRadius=2`, `antiXrayHideChests=true` |
| คีย์เก่า | `antiXrayFakeDensity` เป็นของเก่า ถูกลบออกจาก config อัตโนมัติ (ไม่ใช้แล้ว) |

#### Fix: crash เมื่อขุดบล็อกติดขอบล่างโลก (`d35136b`)
| หัวข้อ | รายละเอียด |
|---|---|
| อาการ | `[Server thread/ERROR]: Failed to handle packet ... ServerboundPlayerActionPacket` → `ArrayIndexOutOfBoundsException: Index -1 out of bounds for length 24` ที่ `ChunkHolder.blockChanged` |
| ต้นตอ | `revealAround` กวาดทุก offset รอบบล็อกโดยไม่จำกัด Y → ขุดที่ y=-63 เรียก `blockChanged` ที่ y=-65/-66 ซึ่งต่ำกว่า min build height (-64) → section index = -1 |
| แก้ | ข้ามตำแหน่งที่ Y อยู่นอกช่วง build height ของโลก (`level.getMinY()` … `level.getMaxY()-1`) |
| เทสต์ | `AntiCheatAndXrayTest.revealAroundSkipsPositionsOutsideBuildHeight` |

---

## 6. ประกาศ / ไอคอน / UI

| หัวข้อ | รายละเอียด | Commit |
|---|---|---|
| ประกาศจากเว็บ | ตัดไอคอน emoji นำหน้าออก (`stripLeadingIcons`) | `e43f9ca` |
| ประกาศ Discord | เปลี่ยนเป็น **การ์ด embed** สวยงาม | `e43f9ca` |
| การ์ดสถานะราคา | แสดงบนแดชบอร์ดแอดมิน (`/api/admin/...`) | `6654159` |
| ไอคอนในเกม | PNG อยู่โฟลเดอร์ `icons/` (สลับง่าย); build ประกอบ pack จาก `icons/*.png` + template | `1fe1a1a` |
| template zip เก่า | ไม่ถูกฝังใน jar อีกต่อไป | `1fe1a1a` |
| เสียงแจ้งเตือน | ส่งแบบ **ส่วนตัว** (`ClientboundSoundPacket`) ถึงผู้รับเท่านั้น; เพิ่ม cue เศรษฐกิจ/ออเดอร์ | `78deb7e` |
| Toggle แชท | มีผลกับ HUD เท่านั้น (ไม่แตะ `chat_visibility`) | — |

---

## 7. Discord Bridge

| หัวข้อ | ก่อน | หลัง | Commit |
|---|---|---|---|
| ข้อความ mention (`@`) | ส่งเข้าเกมเป็น `<@ไอดี>` ดิบ | **ลบข้อความ + DM แจ้งว่าไม่รองรับ** | `2ba12e7` |
| การจับ mention | ไม่มี | `containsMention()` จับ `<@id>`, `<@!id>`, `<@&role>`, `<#channel>`, `@everyone`, `@here` | `2ba12e7` |
| ข้อความแจ้ง (รูป/ไฟล์/สติกเกอร์) | โพสต์ในห้องแล้วลบใน 10 วิ (ทุกคนเห็น) | **ส่งเป็น DM** (เห็นเฉพาะคนส่ง) | `2ba12e7` |
| วิธีส่ง DM | ไม่มี | `DiscordRest.sendDirectMessage()` (เปิด DM channel ก่อน) | `2ba12e7` |
| offline wipe | ลบไม่ครบ | ลบทุกข้อความตาม rate limit | `9adc7a5` |

### ข้อความแจ้งเมื่อถูกลบ
| กรณี | ข้อความ (ส่งเป็น DM) |
|---|---|
| ส่งรูป/ไฟล์/สติกเกอร์ | `⚠️ ข้อความของคุณถูกลบ — ห้องนี้รองรับเฉพาะข้อความ ไม่รองรับรูปภาพ ไฟล์ หรือสติกเกอร์` |
| ส่ง mention (`@`) | `⚠️ ข้อความของคุณถูกลบ — ห้องนี้รองรับเฉพาะข้อความ ไม่รองรับการแท็ก (@)` |

---

## 8. แจ้งเตือนเมื่อโดนเตะด้วย `allow-flight=false`

**ปัญหา:** การเตะ "Flying is not enabled" เกิดจาก **vanilla** ล้วน
(`ServerGamePacketListenerImpl.tickPlayer()` → `disconnect("multiplayer.disconnect.flying")`)
ม็อดไม่มี hook จุดนี้มาก่อน

| หัวข้อ | รายละเอียด | Commit |
|---|---|---|
| Mixin | `FlyingKickNoticeMixin` @ `ServerCommonPacketListenerImpl.disconnect(Component)` | `dc88bb6` |
| การจับ | ตรวจ translatable key = `multiplayer.disconnect.flying` | `dc88bb6` |
| รองรับ | ทั้งเคสผู้เล่นลอยเอง และพาหนะลอย | `dc88bb6` |
| การแจ้ง | `sendAnticheat()` → ช่อง `1580882988621635625` | `dc88bb6` |
| Environment | `server` (ไม่โหลดบน client) | — |

**ข้อความที่ขึ้นใน Discord:**
```
🚫 **[Vanilla Kick]** `ray_` ถูกเตะ: Flying is not enabled on this server (allow-flight=false — ลอยนานเกินไป)
```

### กลไก vanilla (ยืนยันจาก bytecode)
| เงื่อนไขทำให้ `clientIsFloating = true` | ค่า |
|---|---|
| แกน Y | `dy ≥ -0.03125` (ไม่ร่วง) |
| ชนข้างล่าง | ต้องไม่มี (`verticalCollisionBelow == false`) |
| spectator / `mayfly` / levitation | ต้องไม่มี |
| elytra (`isFallFlying`) / riptide (`isAutoSpinAttack`) | **ยกเว้น** (บินปกติไม่โดนเตะ) |
| บล็อกรอบตัว | ต้องไม่มี (`noBlocksAround`) |
| `allowFlight()` | ต้องเป็น false (`allow-flight=false`) |
| เกณฑ์เตะ | `aboveGroundTickCount > 80` tick (~4 วิ) |

**สรุป:** บินด้วย elytra/จรวด/creative **ไม่โดนเตะทั้งสองโหมด**; จะโดนเฉพาะลอยนิ่งที่ระบบเข้าใจผิดหรือแฮกแบบไม่มี elytra

---

## 9. ลด Log ขยะ (PacketSendListener)

| หัวข้อ | รายละเอียด |
|---|---|
| ปัญหา | `Failed to deliver packet ... clientbound/minecraft:system_chat` + `StacklessClosedChannelException` ท่วม log (สูงสุด ~115 บรรทัด/วินาที) |
| ต้นตอ | vanilla `net.minecraft.network.PacketSendListener` (ไม่ใช่โค้ดม็อด) |
| วิธีแก้ | เพิ่ม `mcserver/log4j2.xml` ตั้ง logger `net.minecraft.network.PacketSendListener` = `off` |
| การโหลด | `run.sh` เพิ่ม `-Dlog4j2.configurationFile="$DIR/log4j2.xml"` |
| ทดสอบ | รัน JVM แยกกับ log4j ของเซิร์ฟเวอร์: noisy ถูกปิดจริง, log อื่นออกปกติ, ไม่มี error |
| สถานะ | **ใช้งานแล้ว** — `logs/latest.log` ปัจจุบันไม่มีข้อความ `Failed to deliver packet` เหลือ |

---

## 10. ไฟล์ / การตั้งค่าที่เกี่ยวข้อง

| ไฟล์ | บทบาท | สถานะ |
|---|---|---|
| `mcserver/mods/timesmp.jar` | ม็อดที่รันจริง | ⚠️ `68d9bbe2…` (commit `dc88bb6`) — ยังไม่ใช่ตัวล่าสุด |
| release `latest` (`timesmp.jar`) | ตัว build ล่าสุด | ✅ `c80e65e1…` (commit `402a4d5`, มี `withinBuildHeight`) |
| `timesmp.jar.bak-20261213-222235` | สำรองก่อนอัปเดต | ✅ |
| `mcserver/log4j2.xml` | ปิด log noisy | ✅ XML valid |
| `mcserver/run.sh` | เพิ่ม `-Dlog4j2.configurationFile` | ✅ บรรทัด 68 |
| `mcserver/server.properties` | `allow-flight` | `false` (คงไว้ตามสั่ง) |
| `mcserver/config/timesmp/prices.json` | ราคาที่เกมอ่าน | โหลดตอนสตาร์ท |
| `mcserver/config/timesmp/timesmp.properties` | Discord/anticheat config | อ่านค่าด้านล่าง |
| `mcserver/logs/` | `latest.log` + `YYYY-MM-DD-N.log.gz` | ที่เก็บ log |
| `mcserver/config/timesmp/anticheat/violations-*.jsonl` | flag รายวัน | — |

### ค่าคอนฟิกสำคัญ
| Key | ค่า |
|---|---|
| `discordChatChannelId` | `1579785791171854376` |
| `discordAnticheatChannelId` | `1580882988621635625` |
| `discordAuctionChannelId` | `1581310784162496564` |
| `discordImageChannelId` | `1579785791171854376` |
| `discordOrderChannelId` | `1580872705077415987` |
| `antiCheatKickVl` | `20` |
| `sellPercent` / `buyPercent` | `70` / `130` |
| `warehouseShopMultiplier` | `5` (ร้านคลังขาย = 5×ราคารับซื้อ) |
| `warehouseShopSurgePerUnitPercent` / `warehouseShopSurgeMaxPercent` | `2` / `300` |
| `cellSize` / `maxCellsPerPlayer` | `500` / `0` (ไม่จำกัด) |
| `claimRideGuard` / `claimRideSweepSeconds` | `true` / `5` |

---

## 11. สถานะ Deploy

| ขั้นตอน | สถานะ |
|---|---|
| Push commit ล่าสุด | ✅ `402a4d5` |
| CI (build + release) | ✅ `49197720722` success |
| release `latest` jar | ✅ `c80e65e1…` (มี fix anti-xray + เทสต์ deterministic) |
| ติดตั้ง jar บนเซิร์ฟเวอร์ (`mods/`) | ⚠️ ยังเป็น `68d9bbe2…` (`dc88bb6`) — **ยังไม่ deploy** |
| `log4j2.xml` + `run.sh` | ✅ ใช้งานอยู่ (log ไม่มี `Failed to deliver packet`) |
| Backup jar เก่า | ✅ `timesmp.jar.bak-20261213-222235` |
| สตาร์ทเซิร์ฟเวอร์ | ✅ กำลังรัน (healthz 200) — รัน jar เก่า |
| flag `.timesmp-no-restart` | ❌ ไม่มีแล้ว |

**วิธี deploy fix นี้ (ต้อง restart):**
```bash
cd /var/lib/tmos/tmsystem/mcserver
cp mods/timesmp.jar mods/timesmp.jar.bak-$(date +%Y%m%d-%H%M%S)
curl -L -o mods/timesmp.jar \
  https://github.com/TimeAndTimeStudio/Mod/releases/download/latest/timesmp.jar
sha256sum mods/timesmp.jar   # ต้องได้ c80e65e1…
# หยุดเซิร์ฟเวอร์ (/stop) แล้วเริ่มใหม่
tmux new-session -d -s mc "cd $PWD && TIMESMP_SUPERVISOR=1 ./run.sh"
```

---

## 12. ขั้นตอนตรวจสอบหลังเปิดเซิร์ฟเวอร์

| # | สิ่งที่ตรวจ | วิธี |
|---|---|---|
| 1 | ราคาตาม rarity | เทียบกับ `docs/PRICES.md` |
| 1.1 | ร้านคลังคิด 5× (ข้อ 2) | base 100 → ร้านคลังขาย 350 |
| 1.2 | ป้องกันเขต (ข้อ 3) | ลองขุด/เปิดหีบในเขตคนอื่น ต้องถูกบล็อก |
| 2 | ไม่มี log `Failed to deliver packet` ถี่อีก | `grep "Failed to deliver packet" logs/latest.log` |
| 2.1 | ขุดบล็อกติดขอบล่างโลกไม่ crash (ข้อ 5) | ขุดที่ y ≈ -63 (ใกล้ขอบล่าง) แล้ว `grep "Index -1 out of bounds" logs/latest.log` ต้องว่าง |
| 3 | combat-log → Discord | ออกเกมตอนติด tag แล้วดูช่อง `1580882988621635625` |
| 4 | เตะด้วย `allow-flight=false` → Discord | ดูข้อความ `[Vanilla Kick]` ในช่องเดียวกัน |
| 5 | mention (`@`) → ลบ + DM | พิมพ์ `@` ในห้องแชท ควรถูกลบและได้ DM |
| 6 | เสียงแจ้งเตือนส่วนตัว | ทำรายการเศรษฐกิจ แล้วฟังเสียงเฉพาะผู้รับ |
| 7 | การ์ดแอดมิน (สถานะราคา) | เปิดแดชบอร์ดแอดมิน |
| 8 | `/mail`, `/wo` | ทดสอบคำสั่งในเกม |
| 9 | Health | `curl http://127.0.0.1:8010/healthz` = ok |

---

## 13. หมายเหตุ

- การเตะ "Floating is not enabled" ยัง **เป็นไปได้** เพราะคง `allow-flight=false`; ต่างแค่ตอนนี้จะ **แจ้งเตือนทาง Discord** ทุกครั้งที่เกิดขึ้น
- การบินด้วย elytra/จรวด/creative ไม่ถูกเตะอยู่แล้วทั้งสองโหมด (vanilla ยกเว้น `isFallFlying`/`mayfly`)
- ยังคง TML identifier + เครดิต upstream ครบถ้วน

---

## 14. ท้าประลอง (/duel) + แก้ anti-cheat เตะผิด (2026-12-14)

commit `edc35e5` (branch `main`)

### ระบบท้าประลอง
- `/duel` เปิด GUI: ลงท้าทุกคน หรือกดรับคำท้า (ใครกดรับก่อนได้เป็นคู่ต่อสู้) — ไม่มีเดิมพัน
- วาร์ปทั้งคู่ไป**บล็อกเดียวกัน**ในโลก `find` (ห่าง 0 บล็อก หันหน้า yaw ต่าง 180°) จุดสุ่มจาก
  `random_spawn_radius` ของโลก find (**10000**), สุ่มซ้ำไม่ตกไปจุดเกิด
- ใช้คุ้มครองเกิด 30 วิ เป็นช่วงเตรียมตัวแล้วประกาศ "เริ่มต่อสู้ได้เลย!" — **ไม่จำกัดเวลาดวล**
- ผู้แพ้ตาย ของร่วง (survival) แล้ว respawn lobby ตามระบบเดิม
- ผู้ชนะนับ **60 วิ** เก็บของ: ระหว่างดวล+นับถอยหลัง **ล็อกการเปลี่ยนโลกทุกช่องทาง**
  (`/main` `/lobby` `/wo` home/tpa พอร์ทัล และ GUI เลือกโลก) พร้อมขึ้นข้อความเตือน; `/pl`
  ใช้ได้เฉพาะผู้ชนะเพื่อกลับก่อนกำหนด; ครบเวลา auto-warp กลับโลก/ตำแหน่งก่อนท้า
- ออกเกมกลางดวล = **แพ้ + ตายทันที** (`CombatTagManager.killNow` ข้ามเงื่อนไข combat tag)
- ของที่ร่วงจากการดวลติด tag `timesmp_duel_drop`: หายเองใน 60 วิ (ผู้ชนะกลับ) และ
  `GroundItemCleaner` ข้ามไม่ให้รอบล้างไอเท็ม (~30 นาที) กวาด (ข้ามเฉพาะอายุ < 60 วิ กัน leak หลังรีสตาร์ท)
- snapshot/restore ตำแหน่ง `find` เดิม (คงไว้ ห้ามอัปเดต) เพื่อกลับไปหาของได้
- XP ตกเป็น orb ปกติทั้ง path ตายจริงและ fallback (`ExperienceOrb.award`)
- เพิ่มคีย์ config: `duelEnabled=true`, `duelReturnCountdownSeconds=60`, `duelChallengeTimeoutSeconds=120`
- เพิ่มการ์ด help `/duel` `/pl` `/lobby` + ปุ่ม `button_sword` / `button_duel`
  (ไอคอนเป็น placeholder — แทนที่ได้ที่ `icons/button_sword.png`, `icons/button_duel.png`)

### แก้ anti-cheat เตะผิด (เคส `Alone` dist=35.93 ping=993ms)
→ เป็น **false positive** จาก ping สูงเกือบ 1 วิ แล้ว `Timer`/`ReachBreak` สะสม VL ทะลุ 20
- ping ≥ 500 ms → `grantGrace(2s)` แล้วข้ามการเช็คเชิงเรขาคณิต (รวม AutoClicker)
- ระยะที่วัดได้ **> 16 บล็อก** ถือเป็น packet เก่า/desync → log INFO + ไม่แฟล็ก (ไม่สะสม VL)
- dedup `Reach`/`ReachBreak` สูงสุด 1 ครั้ง/2 วิ
- แก้คอมเมนต์ `Timer` ที่ขัดกับโค้ด (โค้ดใช้ threshold `> 75`)

### สถานะ
- Push แล้ว `edc35e5` — CI กำลัง build
- **ยังไม่ deploy / ยังไม่ restart** เซิร์ฟเวอร์ (รอคำสั่ง)
- ต้องแก้ที่ตัวเซิร์ฟเวอร์ตอน deploy: `mcserver/worlds/find/world.json` ตั้ง
  `random_spawn_radius` จาก 5000 → **10000** (แก้ไฟล์ไว้แล้ว รอ restart ให้มีผล)

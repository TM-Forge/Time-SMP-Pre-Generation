# Time SMP — ตารางราคากลาง (Rarity-Based Price Table)

> ไฟล์นี้เป็นเอกสารอ้างอิงราคาฐานของเซิร์ฟเวอร์ Time SMP
> แหล่งข้อมูลจริงที่เกมอ่าน: `config/timesmp/prices.json`
> เทมเพลตสำหรับติดตั้งใหม่: `Mod/src/main/resources/default-prices.json`

- จำนวนไอเท็มที่มีราคา: **1,551** รายการ
- ปรับราคาครั้งนี้: **325** รายการ (ตัวหนาในตาราง = ราคาใหม่)

## 1. หลักการคิดราคา

ราคาฐาน (base price) ถูกกำหนดจาก **ความหายากของการได้มา + ต้นทุนวัตถุดิบ** ไม่ได้อิงราคาตลาดของผู้เล่น

| รายการ | สูตร | ตัวอย่าง (base 100) |
|---|---|---|
| ราคาที่ผู้เล่นขายได้ | `base × sellPercent(70%) × demandMultiplier` | 70 |
| ราคาที่ซื้อจากร้าน | `base × buyPercent(130%) × demandMultiplier` | 130 |
| ตัวคูณอุปสงค์ | `max(0.20, 1 / (1 + sold × 0.0015))` | ยิ่งขายมาก ราคาตก |

- ของที่ `base = 1` ขายได้ขั้นต่ำ 1 เหรียญเสมอ (ไม่ติดเศษทศนิยม)
- ไอเท็มที่สร้างได้ (คราฟต์) ตั้งราคาให้ **ใกล้เคียงต้นทุนวัตถุดิบ** เพื่อไม่ให้เกิดการปั่นกำไรด้วยการซื้อของจากร้านมาคราฟต์
- ตัวแปรสภาพ (oxidized / weathered / exposed / waxed) และไม้ถากเปลือก **ราคาเท่ากับของฐาน** เพราะความหายากเท่ากัน
- สีต่าง ๆ ของของชิ้นเดียวกัน (ขนสัตว์, เทียน, บันเดิล, กล่องโชร์กเกอร์) ราคาเท่ากัน

## 2. ชั้นความหายาก

| Tier | ช่วงราคาฐาน | ความหมาย | ตัวอย่าง |
|---|---|---|---|
| **SS** | 1000+ | ในตำนาน / บอส / ของเฉพาะกิจกรรม | Dragon Egg, Block of Netherite, Elytra |
| **S** | 250–999 | หายากมาก / โครงสร้างหรือบอส | Shulker Box, Trident, Totem of Undying |
| **A** | 80–249 | หายาก / ลูทเฉพาะจุด | Saddle, Name Tag, Bundle |
| **B** | 25–79 | ค่อนข้างหายาก / คราฟต์หลายขั้น | Bucket, Iron Ingot, Gunpowder |
| **C** | 10–24 | ปานกลาง / ต้องหาในไบโอมเฉพาะ | Gold Ingot, Glowstone, Blue Orchid |
| **D** | 5–9 | หาง่าย / วัตถุดิบพื้นฐาน | Coal, Copper Ingot, Glass |
| **E** | 2–4 | หาง่ายมาก / ของใช้ทั่วไป | Oak Log, Cobblestone, Poppy |
| **F** | 1 | ของพื้นๆ / ขยะ | Dirt, Short Grass, Oak Leaves, Wheat Seeds |

## 3. สรุปการปรับครั้งนี้

| กลุ่ม | ตัวอย่างการปรับ |
|---|---|
| พืชคลุมดิน / วัชพืช | หญ้า-เฟิร์น 15 → 1, leaf_litter 1 → 2, wildflowers 6 → 3, pink_petals 15 → 4 |
| ดอกไม้ | ดอกไม้ทั่วไป 6 → 3–4, ลิลลี่ออฟเดอะแวลลี่/กล้วยไม้ 15 → 5 |
| ต้นกล้า | ต้นไม้พื้นฐาน 5 → 3–4, พาเลโอ๊ก/ป็อปลาร์ 10 → 8 |
| ลูทเฉพาะจุด | อานม้า 20 → 120, ป้ายชื่อ 3 → 80, ไข่สนิฟเฟอร์ 15 → 650, หนังสือร่ายมนตร์ 15 → 100 |
| เกราะสัตว์ | เกราะม้าเหล็ก 90 → 60, ทอง 180 → 70, เพชร 450 → 1,000 |
| วัสดุ | raw_gold 15 → 9 (ต้องไม่แพงกว่าทองแท่ง), มรกต 5 → 8, ควอตซ์บล็อก 12 → 16 |
| เครื่องมือ | ถัง 15 → 24, กรรไกร 15 → 16, รถราง 15 → 40, ประตูเหล็ก 16 → 48 |
| กล่องโชร์กเกอร์ | สีย้อมทุกสี 600 → 260 (เท่ากล่องเปล่า) |
| เศษเครื่องปั้น | 180 → 50 (ของตกแต่งจากโครงสร้าง) |
| ทองแดง | รวมตัวแปรออกซิเดชัน/ขี้ผึ้งให้ราคาเท่าฐาน (เช่น exposed_copper_bars 25 → 6) |
| ไม้ถากเปลือก | 12 → เท่าราคาไม้ฐาน (เช่น stripped_oak_log 12 → 4) |

## 4. ตารางราคาทั้งหมด

ตัวหนา = ราคาที่ปรับใหม่ในรอบนี้ · เรียงจากแพงไปถูกภายในแต่ละชั้น · รหัสไอเท็มทุกตัวขึ้นต้นด้วย `minecraft:` ในไฟล์จริง

### SS — ในตำนาน / บอส / ของเฉพาะกิจกรรม (30 รายการ)

| ไอเท็ม | ชื่อ | เดิม | ใหม่ |
|---|---|---:|---:|
| `netherite_block` | Block of Netherite | 12,924 | 12,924 |
| `dragon_egg` | Dragon Egg | 8,888 | 8,888 |
| `netherite_chestplate` | Netherite Chestplate | 3,200 | 3,200 |
| `netherite_leggings` | Netherite Leggings | 2,800 | 2,800 |
| `mace` | Mace | 2,580 | 2,580 |
| `elytra` | Elytra | 2,500 | 2,500 |
| `heavy_core` | Heavy Core | 2,500 | 2,500 |
| `netherite_boots` | Netherite Boots | 2,400 | 2,400 |
| `netherite_helmet` | Netherite Helmet | 2,400 | 2,400 |
| `beacon` | Beacon | 2,240 | 2,240 |
| `nether_star` | Nether Star | 2,200 | 2,200 |
| `netherite_axe` | Netherite Axe | 2,200 | 2,200 |
| `netherite_pickaxe` | Netherite Pickaxe | 2,200 | 2,200 |
| `netherite_sword` | Netherite Sword | 2,200 | 2,200 |
| `netherite_hoe` | Netherite Hoe | 1,800 | 1,800 |
| `netherite_shovel` | Netherite Shovel | 1,800 | 1,800 |
| `enchanted_golden_apple` | Enchanted Golden Apple | 1,500 | 1,500 |
| `lodestone` | Lodestone | 3 | **1,500** |
| `netherite_horse_armor` | Netherite Horse Armor | 1,500 | 1,500 |
| `netherite_nautilus_armor` | Netherite Nautilus Armor | 1,500 | 1,500 |
| `netherite_spear` | Netherite Spear | 1,500 | 1,500 |
| `netherite_ingot` | Netherite Ingot | 1,436 | 1,436 |
| `diamond_block` | Block of Diamond | 1,296 | 1,296 |
| `dragon_head` | Dragon Head | 1,200 | 1,200 |
| `diamond_chestplate` | Diamond Chestplate | 1,152 | 1,152 |
| `netherite_upgrade_smithing_template` | Smithing Template | 1,009 | 1,009 |
| `diamond_leggings` | Diamond Leggings | 1,008 | 1,008 |
| `conduit` | Conduit | 600 | **1,000** |
| `diamond_horse_armor` | Diamond Horse Armor | 450 | **1,000** |
| `diamond_nautilus_armor` | Diamond Nautilus Armor | 350 | **1,000** |

### S — หายากมาก / โครงสร้างหรือบอส (75 รายการ)

| ไอเท็ม | ชื่อ | เดิม | ใหม่ |
|---|---|---:|---:|
| `creeper_head` | Creeper Head | 800 | 800 |
| `music_disc_creator` | Music Disc | 800 | 800 |
| `music_disc_creator_music_box` | Music Disc | 800 | 800 |
| `music_disc_otherside` | Music Disc | 800 | 800 |
| `music_disc_pigstep` | Music Disc | 800 | 800 |
| `music_disc_relic` | Music Disc | 800 | 800 |
| `piglin_head` | Piglin Head | 800 | 800 |
| `player_head` | Player Head | 800 | 800 |
| `skeleton_skull` | Skeleton Skull | 800 | 800 |
| `trident` | Trident | 800 | 800 |
| `zombie_head` | Zombie Head | 800 | 800 |
| `diamond_helmet` | Diamond Helmet | 720 | 720 |
| `sniffer_egg` | Sniffer Egg | 15 | **650** |
| `totem_of_undying` | Totem of Undying | 650 | 650 |
| `diamond_boots` | Diamond Boots | 576 | 576 |
| `bolt_armor_trim_smithing_template` | Smithing Template | 500 | 500 |
| `coast_armor_trim_smithing_template` | Smithing Template | 500 | 500 |
| `dune_armor_trim_smithing_template` | Smithing Template | 500 | 500 |
| `eye_armor_trim_smithing_template` | Smithing Template | 500 | 500 |
| `flow_armor_trim_smithing_template` | Smithing Template | 500 | 500 |
| `host_armor_trim_smithing_template` | Smithing Template | 500 | 500 |
| `raiser_armor_trim_smithing_template` | Smithing Template | 500 | 500 |
| `rib_armor_trim_smithing_template` | Smithing Template | 500 | 500 |
| `sentry_armor_trim_smithing_template` | Smithing Template | 500 | 500 |
| `shaper_armor_trim_smithing_template` | Smithing Template | 500 | 500 |
| `silence_armor_trim_smithing_template` | Smithing Template | 500 | 500 |
| `snout_armor_trim_smithing_template` | Smithing Template | 500 | 500 |
| `spire_armor_trim_smithing_template` | Smithing Template | 500 | 500 |
| `tide_armor_trim_smithing_template` | Smithing Template | 500 | 500 |
| `vex_armor_trim_smithing_template` | Smithing Template | 500 | 500 |
| `ward_armor_trim_smithing_template` | Smithing Template | 500 | 500 |
| `wayfinder_armor_trim_smithing_template` | Smithing Template | 500 | 500 |
| `wild_armor_trim_smithing_template` | Smithing Template | 500 | 500 |
| `heart_of_the_sea` | Heart of the Sea | 450 | 450 |
| `wither_skeleton_skull` | Wither Skeleton Skull | 450 | 450 |
| `diamond_axe` | Diamond Axe | 434 | 434 |
| `diamond_pickaxe` | Diamond Pickaxe | 434 | 434 |
| `ancient_debris` | Ancient Debris | 350 | 350 |
| `music_disc_11` | Music Disc | 350 | 350 |
| `music_disc_13` | Music Disc | 350 | 350 |
| `music_disc_blocks` | Music Disc | 350 | 350 |
| `music_disc_bounce` | Music Disc | 350 | 350 |
| `music_disc_cat` | Music Disc | 350 | 350 |
| `music_disc_chirp` | Music Disc | 350 | 350 |
| `music_disc_far` | Music Disc | 350 | 350 |
| `music_disc_lava_chicken` | Music Disc | 350 | 350 |
| `music_disc_mall` | Music Disc | 350 | 350 |
| `music_disc_mellohi` | Music Disc | 350 | 350 |
| `music_disc_precipice` | Music Disc | 350 | 350 |
| `music_disc_stal` | Music Disc | 350 | 350 |
| `music_disc_strad` | Music Disc | 350 | 350 |
| `music_disc_tears` | Music Disc | 350 | 350 |
| `music_disc_wait` | Music Disc | 350 | 350 |
| `music_disc_ward` | Music Disc | 350 | 350 |
| `netherite_scrap` | Netherite Scrap | 350 | 350 |
| `enchanting_table` | Enchanting Table | 338 | 338 |
| `diamond_hoe` | Diamond Hoe | 290 | 290 |
| `diamond_sword` | Diamond Sword | 289 | 289 |
| `black_shulker_box` | Black Shulker Box | 600 | **260** |
| `blue_shulker_box` | Blue Shulker Box | 600 | **260** |
| `brown_shulker_box` | Brown Shulker Box | 600 | **260** |
| `cyan_shulker_box` | Cyan Shulker Box | 600 | **260** |
| `gray_shulker_box` | Gray Shulker Box | 600 | **260** |
| `green_shulker_box` | Green Shulker Box | 600 | **260** |
| `light_blue_shulker_box` | Light Blue Shulker Box | 600 | **260** |
| `light_gray_shulker_box` | Light Gray Shulker Box | 600 | **260** |
| `lime_shulker_box` | Lime Shulker Box | 600 | **260** |
| `magenta_shulker_box` | Magenta Shulker Box | 600 | **260** |
| `orange_shulker_box` | Orange Shulker Box | 600 | **260** |
| `pink_shulker_box` | Pink Shulker Box | 600 | **260** |
| `purple_shulker_box` | Purple Shulker Box | 600 | **260** |
| `red_shulker_box` | Red Shulker Box | 600 | **260** |
| `shulker_box` | Shulker Box | 248 | **260** |
| `white_shulker_box` | White Shulker Box | 600 | **260** |
| `yellow_shulker_box` | Yellow Shulker Box | 600 | **260** |

### A — หายาก / ลูทเฉพาะจุด (32 รายการ)

| ไอเท็ม | ชื่อ | เดิม | ใหม่ |
|---|---|---:|---:|
| `anvil` | Anvil | 248 | 248 |
| `chainmail_boots` | Chainmail Boots | 200 | 200 |
| `chainmail_chestplate` | Chainmail Chestplate | 200 | 200 |
| `chainmail_helmet` | Chainmail Helmet | 200 | 200 |
| `chainmail_leggings` | Chainmail Leggings | 200 | 200 |
| `respawn_anchor` | Respawn Anchor | 15 | **180** |
| `wolf_armor` | Wolf Armor | 15 | **180** |
| `jukebox` | Jukebox | 15 | **150** |
| `diamond_shovel` | Diamond Shovel | 146 | 146 |
| `diamond_spear` | Diamond Spear | 146 | 146 |
| `deepslate_diamond_ore` | Deepslate Diamond Ore | 144 | 144 |
| `diamond` | Diamond | 144 | 144 |
| `diamond_ore` | Diamond Ore | 144 | 144 |
| `ender_chest` | Ender Chest | 135 | 135 |
| `music_disc_5` | Music Disc | 135 | 135 |
| `slime_block` | Slime Block | 126 | 126 |
| `turtle_helmet` | Turtle Shell | 15 | **125** |
| `dragon_breath` | Dragon's Breath | 30 | **120** |
| `saddle` | Saddle | 20 | **120** |
| `shulker_shell` | Shulker Shell | 120 | 120 |
| `enchanted_book` | Enchanted Book | 15 | **100** |
| `ghast_tear` | Ghast Tear | 100 | 100 |
| `recovery_compass` | Recovery Compass | 15 | **100** |
| `hopper_minecart` | Minecart with Hopper | 15 | **88** |
| `gold_block` | Block of Gold | 81 | 81 |
| `raw_gold_block` | Block of Raw Gold | 135 | **81** |
| `breeze_rod` | Breeze Rod | 80 | 80 |
| `axolotl_bucket` | Bucket of Axolotl | 15 | **80** |
| `creaking_heart` | Creaking Heart | 15 | **80** |
| `dried_ghast` | Dried Ghast | 15 | **80** |
| `goat_horn` | Goat Horn | 15 | **80** |
| `name_tag` | Name Tag | 3 | **80** |

### B — ค่อนข้างหายาก / คราฟต์หลายขั้น (180 รายการ)

| ไอเท็ม | ชื่อ | เดิม | ใหม่ |
|---|---|---:|---:|
| `golden_apple` | Golden Apple | 76 | 76 |
| `nautilus_shell` | Nautilus Shell | 75 | 75 |
| `tnt_minecart` | Minecart with TNT | 15 | **73** |
| `emerald_block` | Block of Emerald | 45 | **72** |
| `iron_block` | Block of Iron | 72 | 72 |
| `raw_iron_block` | Block of Raw Iron | 72 | 72 |
| `golden_chestplate` | Golden Chestplate | 72 | 72 |
| `golden_horse_armor` | Golden Horse Armor | 180 | **70** |
| `golden_nautilus_armor` | Golden Nautilus Armor | 150 | **70** |
| `iron_chestplate` | Iron Chestplate | 64 | 64 |
| `golden_leggings` | Golden Leggings | 63 | 63 |
| `echo_shard` | Echo Shard | 15 | **60** |
| `iron_horse_armor` | Iron Horse Armor | 90 | **60** |
| `iron_nautilus_armor` | Iron Nautilus Armor | 60 | 60 |
| `turtle_egg` | Turtle Egg | 15 | **60** |
| `cauldron` | Cauldron | 56 | 56 |
| `iron_leggings` | Iron Leggings | 56 | 56 |
| `ender_eye` | Eye of Ender | 55 | 55 |
| `blast_furnace` | Blast Furnace | 51 | 51 |
| `angler_pottery_sherd` | Angler Pottery Sherd | 180 | **50** |
| `archer_pottery_sherd` | Archer Pottery Sherd | 180 | **50** |
| `arms_up_pottery_sherd` | Arms Up Pottery Sherd | 180 | **50** |
| `blade_pottery_sherd` | Blade Pottery Sherd | 180 | **50** |
| `brewer_pottery_sherd` | Brewer Pottery Sherd | 180 | **50** |
| `sulfur_cube_bucket` | Bucket of Sulfur Cube | 15 | **50** |
| `burn_pottery_sherd` | Burn Pottery Sherd | 180 | **50** |
| `danger_pottery_sherd` | Danger Pottery Sherd | 180 | **50** |
| `explorer_pottery_sherd` | Explorer Pottery Sherd | 180 | **50** |
| `flow_pottery_sherd` | Flow Pottery Sherd | 180 | **50** |
| `friend_pottery_sherd` | Friend Pottery Sherd | 180 | **50** |
| `guster_pottery_sherd` | Guster Pottery Sherd | 180 | **50** |
| `heart_pottery_sherd` | Heart Pottery Sherd | 180 | **50** |
| `heartbreak_pottery_sherd` | Heartbreak Pottery Sherd | 180 | **50** |
| `howl_pottery_sherd` | Howl Pottery Sherd | 180 | **50** |
| `miner_pottery_sherd` | Miner Pottery Sherd | 180 | **50** |
| `mourner_pottery_sherd` | Mourner Pottery Sherd | 180 | **50** |
| `ominous_bottle` | Ominous Bottle | 30 | **50** |
| `plenty_pottery_sherd` | Plenty Pottery Sherd | 180 | **50** |
| `prize_pottery_sherd` | Prize Pottery Sherd | 180 | **50** |
| `scrape_pottery_sherd` | Scrape Pottery Sherd | 180 | **50** |
| `sheaf_pottery_sherd` | Sheaf Pottery Sherd | 180 | **50** |
| `shelter_pottery_sherd` | Shelter Pottery Sherd | 180 | **50** |
| `skull_pottery_sherd` | Skull Pottery Sherd | 180 | **50** |
| `snort_pottery_sherd` | Snort Pottery Sherd | 180 | **50** |
| `brewing_stand` | Brewing Stand | 48 | 48 |
| `hopper` | Hopper | 48 | 48 |
| `iron_door` | Iron Door | 16 | **48** |
| `chest_minecart` | Minecart with Chest | 15 | **48** |
| `furnace_minecart` | Minecart with Furnace | 15 | **48** |
| `blaze_rod` | Blaze Rod | 45 | 45 |
| `coal_block` | Block of Coal | 45 | 45 |
| `lapis_block` | Block of Lapis Lazuli | 45 | 45 |
| `golden_helmet` | Golden Helmet | 45 | 45 |
| `sea_lantern` | Sea Lantern | 45 | 45 |
| `bell` | Bell | 15 | **40** |
| `amethyst_block` | Block of Amethyst | 38 | **40** |
| `experience_bottle` | Bottle o' Enchanting | 30 | **40** |
| `clock` | Clock | 15 | **40** |
| `disc_fragment_5` | Disc Fragment | 15 | **40** |
| `iron_helmet` | Iron Helmet | 40 | 40 |
| `minecart` | Minecart | 15 | **40** |
| `nether_wart_block` | Nether Wart Block | 40 | 40 |
| `ominous_trial_key` | Ominous Trial Key | 15 | **40** |
| `sponge` | Sponge | 40 | 40 |
| `tinted_glass` | Tinted Glass | 12 | **40** |
| `wet_sponge` | Wet Sponge | 40 | 40 |
| `golden_boots` | Golden Boots | 36 | 36 |
| `magma_cream` | Magma Cream | 20 | **36** |
| `cod_bucket` | Bucket of Cod | 10 | **35** |
| `pufferfish_bucket` | Bucket of Pufferfish | 15 | **35** |
| `salmon_bucket` | Bucket of Salmon | 10 | **35** |
| `tadpole_bucket` | Bucket of Tadpole | 15 | **35** |
| `tropical_fish_bucket` | Bucket of Tropical Fish | 15 | **35** |
| `compass` | Compass | 15 | **35** |
| `ender_pearl` | Ender Pearl | 35 | 35 |
| `lodestone_compass` | Lodestone Compass | 15 | **35** |
| `cake` | Cake | 25 | **33** |
| `tnt` | TNT | 33 | 33 |
| `copper_bulb` | Copper Bulb | 32 | 32 |
| `exposed_copper_bulb` | Exposed Copper Bulb | 30 | **32** |
| `fire_charge` | Fire Charge | 10 | **32** |
| `iron_boots` | Iron Boots | 32 | 32 |
| `iron_trapdoor` | Iron Trapdoor | 32 | 32 |
| `leather_chestplate` | Leather Tunic | 20 | **32** |
| `oxidized_copper_bulb` | Oxidized Copper Bulb | 30 | **32** |
| `sticky_piston` | Sticky Piston | 32 | 32 |
| `waxed_copper_bulb` | Waxed Copper Bulb | 36 | **32** |
| `waxed_exposed_copper_bulb` | Waxed Exposed Copper Bulb | 30 | **32** |
| `waxed_oxidized_copper_bulb` | Waxed Oxidized Copper Bulb | 30 | **32** |
| `waxed_weathered_copper_bulb` | Waxed Weathered Copper Bulb | 30 | **32** |
| `weathered_copper_bulb` | Weathered Copper Bulb | 30 | **32** |
| `armadillo_scute` | Armadillo Scute | 15 | **30** |
| `creeper_banner_pattern` | Banner Pattern | 20 | **30** |
| `flow_banner_pattern` | Banner Pattern | 20 | **30** |
| `flower_banner_pattern` | Banner Pattern | 6 | **30** |
| `globe_banner_pattern` | Banner Pattern | 20 | **30** |
| `guster_banner_pattern` | Banner Pattern | 20 | **30** |
| `mojang_banner_pattern` | Banner Pattern | 20 | **30** |
| `piglin_banner_pattern` | Banner Pattern | 20 | **30** |
| `skull_banner_pattern` | Banner Pattern | 20 | **30** |
| `bordure_indented_banner_pattern` | Bordure Indented Banner Pattern | 17 | **30** |
| `field_masoned_banner_pattern` | Field Masoned Banner Pattern | 10 | **30** |
| `honey_block` | Honey Block | 30 | 30 |
| `lingering_potion` | Lingering Potion | 30 | 30 |
| `potion` | Potion | 30 | 30 |
| `redstone_lamp` | Redstone Lamp | 30 | 30 |
| `splash_potion` | Splash Potion | 30 | 30 |
| `golden_axe` | Golden Axe | 29 | 29 |
| `golden_pickaxe` | Golden Pickaxe | 29 | 29 |
| `leather_horse_armor` | Leather Horse Armor | 18 | **28** |
| `leather_leggings` | Leather Pants | 18 | **28** |
| `copper_block` | Block of Copper | 27 | 27 |
| `raw_copper_block` | Block of Raw Copper | 27 | 27 |
| `redstone_block` | Block of Redstone | 27 | 27 |
| `exposed_copper` | Exposed Copper | 25 | **27** |
| `oxidized_copper` | Oxidized Copper | 25 | **27** |
| `waxed_copper_block` | Waxed Block of Copper | 33 | **27** |
| `waxed_exposed_copper` | Waxed Exposed Copper | 25 | **27** |
| `waxed_oxidized_copper` | Waxed Oxidized Copper | 25 | **27** |
| `waxed_weathered_copper` | Waxed Weathered Copper | 25 | **27** |
| `weathered_copper` | Weathered Copper | 25 | **27** |
| `black_harness` | Black Harness | 26 | 26 |
| `blue_harness` | Blue Harness | 26 | 26 |
| `brown_harness` | Brown Harness | 26 | 26 |
| `cyan_harness` | Cyan Harness | 26 | 26 |
| `gray_harness` | Gray Harness | 26 | 26 |
| `green_harness` | Green Harness | 26 | 26 |
| `iron_axe` | Iron Axe | 26 | 26 |
| `iron_pickaxe` | Iron Pickaxe | 26 | 26 |
| `light_blue_harness` | Light Blue Harness | 26 | 26 |
| `light_gray_harness` | Light Gray Harness | 25 | **26** |
| `lime_harness` | Lime Harness | 25 | **26** |
| `magenta_harness` | Magenta Harness | 26 | 26 |
| `orange_harness` | Orange Harness | 26 | 26 |
| `pink_harness` | Pink Harness | 25 | **26** |
| `purple_harness` | Purple Harness | 26 | 26 |
| `red_harness` | Red Harness | 26 | 26 |
| `white_harness` | White Harness | 24 | **26** |
| `yellow_harness` | Yellow Harness | 26 | 26 |
| `amethyst_cluster` | Amethyst Cluster | 15 | **25** |
| `black_bed` | Black Bed | 25 | 25 |
| `blue_bed` | Blue Bed | 25 | 25 |
| `brown_bed` | Brown Bed | 25 | 25 |
| `copper_chest` | Copper Chest | 25 | 25 |
| `copper_golem_statue` | Copper Golem Statue | 25 | 25 |
| `copper_horse_armor` | Copper Horse Armor | 25 | 25 |
| `copper_nautilus_armor` | Copper Nautilus Armor | 25 | 25 |
| `cyan_bed` | Cyan Bed | 25 | 25 |
| `exposed_copper_chest` | Exposed Copper Chest | 25 | 25 |
| `exposed_copper_golem_statue` | Exposed Copper Golem Statue | 25 | 25 |
| `gray_bed` | Gray Bed | 25 | 25 |
| `green_bed` | Green Bed | 25 | 25 |
| `light_blue_bed` | Light Blue Bed | 25 | 25 |
| `light_gray_bed` | Light Gray Bed | 25 | 25 |
| `lime_bed` | Lime Bed | 25 | 25 |
| `magenta_bed` | Magenta Bed | 25 | 25 |
| `mushroom_stew` | Mushroom Stew | 25 | 25 |
| `orange_bed` | Orange Bed | 25 | 25 |
| `oxidized_copper_chest` | Oxidized Copper Chest | 25 | 25 |
| `oxidized_copper_golem_statue` | Oxidized Copper Golem Statue | 25 | 25 |
| `phantom_membrane` | Phantom Membrane | 25 | 25 |
| `pink_bed` | Pink Bed | 25 | 25 |
| `purple_bed` | Purple Bed | 25 | 25 |
| `red_bed` | Red Bed | 25 | 25 |
| `suspicious_stew` | Suspicious Stew | 25 | 25 |
| `trial_key` | Trial Key | 15 | **25** |
| `turtle_scute` | Turtle Scute | 15 | **25** |
| `waxed_copper_chest` | Waxed Copper Chest | 25 | 25 |
| `waxed_copper_golem_statue` | Waxed Copper Golem Statue | 25 | 25 |
| `waxed_exposed_copper_chest` | Waxed Exposed Copper Chest | 25 | 25 |
| `waxed_exposed_copper_golem_statue` | Waxed Exposed Copper Golem Statue | 25 | 25 |
| `waxed_oxidized_copper_chest` | Waxed Oxidized Copper Chest | 25 | 25 |
| `waxed_oxidized_copper_golem_statue` | Waxed Oxidized Copper Golem Statue | 25 | 25 |
| `waxed_weathered_copper_chest` | Waxed Weathered Copper Chest | 25 | 25 |
| `waxed_weathered_copper_golem_statue` | Waxed Weathered Copper Golem Statue | 25 | 25 |
| `weathered_copper_chest` | Weathered Copper Chest | 25 | 25 |
| `weathered_copper_golem_statue` | Weathered Copper Golem Statue | 25 | 25 |
| `white_bed` | White Bed | 25 | 25 |
| `wither_rose` | Wither Rose | 6 | **25** |
| `yellow_bed` | Yellow Bed | 25 | 25 |

### C — ปานกลาง / ต้องหาในไบโอมเฉพาะ (306 รายการ)

| ไอเท็ม | ชื่อ | เดิม | ใหม่ |
|---|---|---:|---:|
| `bucket` | Bucket | 15 | **24** |
| `copper_chestplate` | Copper Chestplate | 24 | 24 |
| `glowstone` | Glowstone | 24 | 24 |
| `honeycomb_block` | Honeycomb Block | 15 | **24** |
| `lava_bucket` | Lava Bucket | 15 | **24** |
| `milk_bucket` | Milk Bucket | 15 | **24** |
| `powder_snow_bucket` | Powder Snow Bucket | 15 | **24** |
| `smoker` | Smoker | 24 | 24 |
| `water_bucket` | Water Bucket | 15 | **24** |
| `blaze_powder` | Blaze Powder | 22 | 22 |
| `copper_leggings` | Copper Leggings | 21 | 21 |
| `daylight_detector` | Daylight Detector | 21 | 21 |
| `black_banner` | Black Banner | 20 | 20 |
| `blue_banner` | Blue Banner | 20 | 20 |
| `brown_banner` | Brown Banner | 20 | 20 |
| `crossbow` | Crossbow | 20 | 20 |
| `cyan_banner` | Cyan Banner | 20 | 20 |
| `fermented_spider_eye` | Fermented Spider Eye | 8 | **20** |
| `golden_dandelion` | Golden Dandelion | 14 | **20** |
| `golden_hoe` | Golden Hoe | 20 | 20 |
| `gray_banner` | Gray Banner | 20 | 20 |
| `green_banner` | Green Banner | 20 | 20 |
| `leather_helmet` | Leather Cap | 12 | **20** |
| `light_blue_banner` | Light Blue Banner | 20 | 20 |
| `light_gray_banner` | Light Gray Banner | 20 | 20 |
| `lime_banner` | Lime Banner | 20 | 20 |
| `magenta_banner` | Magenta Banner | 20 | 20 |
| `ominous_banner` | Ominous Banner | 20 | 20 |
| `orange_banner` | Orange Banner | 20 | 20 |
| `pink_banner` | Pink Banner | 20 | 20 |
| `purple_banner` | Purple Banner | 20 | 20 |
| `red_banner` | Red Banner | 20 | 20 |
| `smithing_table` | Smithing Table | 20 | 20 |
| `white_banner` | White Banner | 20 | 20 |
| `wind_charge` | Wind Charge | 20 | 20 |
| `yellow_banner` | Yellow Banner | 20 | 20 |
| `dispenser` | Dispenser | 19 | 19 |
| `golden_sword` | Golden Sword | 19 | 19 |
| `copper_door` | Copper Door | 6 | **18** |
| `crying_obsidian` | Crying Obsidian | 18 | 18 |
| `exposed_copper_door` | Exposed Copper Door | 20 | **18** |
| `iron_hoe` | Iron Hoe | 18 | 18 |
| `oxidized_copper_door` | Oxidized Copper Door | 20 | **18** |
| `piston` | Piston | 18 | 18 |
| `waxed_copper_door` | Waxed Copper Door | 12 | **18** |
| `waxed_exposed_copper_door` | Waxed Exposed Copper Door | 20 | **18** |
| `waxed_oxidized_copper_door` | Waxed Oxidized Copper Door | 20 | **18** |
| `waxed_weathered_copper_door` | Waxed Weathered Copper Door | 20 | **18** |
| `weathered_copper_door` | Weathered Copper Door | 20 | **18** |
| `iron_sword` | Iron Sword | 17 | 17 |
| `quartz_block` | Block of Quartz | 12 | **16** |
| `brush` | Brush | 6 | **16** |
| `chiseled_quartz_block` | Chiseled Quartz Block | 8 | **16** |
| `leather_boots` | Leather Boots | 10 | **16** |
| `observer` | Observer | 16 | 16 |
| `quartz_bricks` | Quartz Bricks | 12 | **16** |
| `quartz_pillar` | Quartz Pillar | 12 | **16** |
| `quartz_stairs` | Quartz Stairs | 4 | **16** |
| `comparator` | Redstone Comparator | 16 | 16 |
| `shears` | Shears | 15 | **16** |
| `smooth_quartz` | Smooth Quartz Block | 12 | **16** |
| `smooth_quartz_stairs` | Smooth Quartz Stairs | 4 | **16** |
| `spyglass` | Spyglass | 5 | **16** |
| `abandoned_camp_map` | Abandoned Camp Map | 15 | 15 |
| `abandoned_campsite_map` | Abandoned Campsite Map | 15 | 15 |
| `ancient_city_map` | Ancient City Map | 15 | 15 |
| `bee_nest` | Bee Nest | 15 | 15 |
| `beehive` | Beehive | 15 | 15 |
| `blue_egg` | Blue Egg | 15 | 15 |
| `blue_ice` | Blue Ice | 15 | 15 |
| `writable_book` | Book and Quill | 15 | 15 |
| `bookshelf` | Bookshelf | 15 | 15 |
| `brain_coral` | Brain Coral | 15 | 15 |
| `brain_coral_block` | Brain Coral Block | 15 | 15 |
| `brain_coral_fan` | Brain Coral Fan | 15 | 15 |
| `brown_egg` | Brown Egg | 15 | 15 |
| `brown_mushroom` | Brown Mushroom | 15 | 15 |
| `brown_mushroom_block` | Brown Mushroom Block | 15 | 15 |
| `bubble_coral` | Bubble Coral | 15 | 15 |
| `bubble_coral_block` | Bubble Coral Block | 15 | 15 |
| `bubble_coral_fan` | Bubble Coral Fan | 15 | 15 |
| `buried_ancient_city_map` | Buried Ancient City Map | 15 | 15 |
| `buried_mineshaft_map` | Buried Mineshaft Map | 15 | 15 |
| `buried_treasure_map` | Buried Treasure Map | 15 | 15 |
| `buried_trial_chambers_map` | Buried Trial Chambers Map | 15 | 15 |
| `calibrated_sculk_sensor` | Calibrated Sculk Sensor | 15 | 15 |
| `chipped_anvil` | Chipped Anvil | 15 | 15 |
| `cinnabar` | Cinnabar | 15 | 15 |
| `cinnabar_bricks` | Cinnabar Bricks | 15 | 15 |
| `cobweb` | Cobweb | 15 | 15 |
| `copper_helmet` | Copper Helmet | 15 | 15 |
| `crafter` | Crafter | 15 | 15 |
| `crimson_nylium` | Crimson Nylium | 15 | 15 |
| `damaged_anvil` | Damaged Anvil | 15 | 15 |
| `dark_prismarine` | Dark Prismarine | 15 | 15 |
| `dead_brain_coral` | Dead Brain Coral | 15 | 15 |
| `dead_brain_coral_block` | Dead Brain Coral Block | 15 | 15 |
| `dead_brain_coral_fan` | Dead Brain Coral Fan | 15 | 15 |
| `dead_bubble_coral` | Dead Bubble Coral | 15 | 15 |
| `dead_bubble_coral_block` | Dead Bubble Coral Block | 15 | 15 |
| `dead_bubble_coral_fan` | Dead Bubble Coral Fan | 15 | 15 |
| `dead_fire_coral` | Dead Fire Coral | 15 | 15 |
| `dead_fire_coral_block` | Dead Fire Coral Block | 15 | 15 |
| `dead_fire_coral_fan` | Dead Fire Coral Fan | 15 | 15 |
| `dead_horn_coral` | Dead Horn Coral | 15 | 15 |
| `dead_horn_coral_block` | Dead Horn Coral Block | 15 | 15 |
| `dead_horn_coral_fan` | Dead Horn Coral Fan | 15 | 15 |
| `dead_tube_coral` | Dead Tube Coral | 15 | 15 |
| `dead_tube_coral_block` | Dead Tube Coral Block | 15 | 15 |
| `dead_tube_coral_fan` | Dead Tube Coral Fan | 15 | 15 |
| `desert_pyramid_map` | Desert Pyramid Map | 15 | 15 |
| `desert_village_map` | Desert Village Map | 15 | 15 |
| `map` | Empty Map | 15 | 15 |
| `end_crystal` | End Crystal | 15 | 15 |
| `farmland` | Farmland | 15 | 15 |
| `fire_coral` | Fire Coral | 15 | 15 |
| `fire_coral_block` | Fire Coral Block | 15 | 15 |
| `fire_coral_fan` | Fire Coral Fan | 15 | 15 |
| `firework_star` | Firework Star | 15 | 15 |
| `glow_item_frame` | Glow Item Frame | 15 | 15 |
| `heavy_weighted_pressure_plate` | Heavy Weighted Pressure Plate | 15 | 15 |
| `horn_coral` | Horn Coral | 15 | 15 |
| `horn_coral_block` | Horn Coral Block | 15 | 15 |
| `horn_coral_fan` | Horn Coral Fan | 15 | 15 |
| `ice` | Ice | 15 | 15 |
| `jungle_explorer_map` | Jungle Explorer Map | 15 | 15 |
| `jungle_pyramid_map` | Jungle Pyramid Map | 15 | 15 |
| `large_amethyst_bud` | Large Amethyst Bud | 15 | 15 |
| `lectern` | Lectern | 15 | 15 |
| `light_weighted_pressure_plate` | Light Weighted Pressure Plate | 15 | 15 |
| `magma_block` | Magma Block | 15 | 15 |
| `filled_map` | Map | 15 | 15 |
| `medium_amethyst_bud` | Medium Amethyst Bud | 15 | 15 |
| `mineshaft_map` | Mineshaft Map | 15 | 15 |
| `mycelium` | Mycelium | 15 | 15 |
| `ocean_explorer_map` | Ocean Explorer Map | 15 | 15 |
| `ocean_monument_map` | Ocean Monument Map | 15 | 15 |
| `ochre_froglight` | Ochre Froglight | 15 | 15 |
| `packed_ice` | Packed Ice | 15 | 15 |
| `painting` | Painting | 15 | 15 |
| `pale_moss_block` | Pale Moss Block | 15 | 15 |
| `pale_oak_boat` | Pale Oak Boat | 15 | 15 |
| `pearlescent_froglight` | Pearlescent Froglight | 15 | 15 |
| `plains_village_map` | Plains Village Map | 15 | 15 |
| `podzol` | Podzol | 15 | 15 |
| `polished_cinnabar` | Polished Cinnabar | 15 | 15 |
| `polished_sulfur` | Polished Sulfur | 15 | 15 |
| `poplar_boat` | Poplar Boat | 15 | 15 |
| `potent_sulfur` | Potent Sulfur | 15 | 15 |
| `prismarine` | Prismarine | 15 | 15 |
| `prismarine_bricks` | Prismarine Bricks | 15 | 15 |
| `rabbit_foot` | Rabbit's Foot | 10 | **15** |
| `red_mushroom` | Red Mushroom | 15 | 15 |
| `red_mushroom_block` | Red Mushroom Block | 15 | 15 |
| `red_shrub` | Red Shrub | 15 | 15 |
| `savanna_village_map` | Savanna Village Map | 15 | 15 |
| `sculk` | Sculk | 15 | 15 |
| `sculk_catalyst` | Sculk Catalyst | 15 | 15 |
| `sculk_sensor` | Sculk Sensor | 15 | 15 |
| `sculk_shrieker` | Sculk Shrieker | 15 | 15 |
| `sculk_vein` | Sculk Vein | 15 | 15 |
| `shelf_mushroom` | Shelf Mushroom | 15 | 15 |
| `small_amethyst_bud` | Small Amethyst Bud | 15 | 15 |
| `snowy_village_map` | Snowy Village Map | 15 | 15 |
| `sulfur` | Sulfur | 15 | 15 |
| `sulfur_bricks` | Sulfur Bricks | 15 | 15 |
| `sulfur_spike` | Sulfur Spike | 15 | 15 |
| `swamp_explorer_map` | Swamp Explorer Map | 15 | 15 |
| `swamp_hut_map` | Swamp Hut Map | 15 | 15 |
| `taiga_village_map` | Taiga Village Map | 15 | 15 |
| `target` | Target | 15 | 15 |
| `tipped_arrow` | Tipped Arrow | 15 | 15 |
| `trial_explorer_map` | Trial Explorer Map | 15 | 15 |
| `tropical_fish` | Tropical Fish | 15 | 15 |
| `tube_coral` | Tube Coral | 15 | 15 |
| `tube_coral_block` | Tube Coral Block | 15 | 15 |
| `tube_coral_fan` | Tube Coral Fan | 15 | 15 |
| `verdant_froglight` | Verdant Froglight | 15 | 15 |
| `warm_ocean_ruins_map` | Warm Ocean Ruins Map | 15 | 15 |
| `warped_nylium` | Warped Nylium | 15 | 15 |
| `warped_wart_block` | Warped Wart Block | 15 | 15 |
| `woodland_explorer_map` | Woodland Explorer Map | 15 | 15 |
| `woodland_mansion_map` | Woodland Mansion Map | 15 | 15 |
| `written_book` | Written Book | 15 | 15 |
| `shield` | Shield | 14 | 14 |
| `slime_ball` | Slimeball | 14 | 14 |
| `acacia_chest_boat` | Acacia Boat with Chest | 13 | 13 |
| `bamboo_chest_raft` | Bamboo Raft with Chest | 13 | 13 |
| `birch_chest_boat` | Birch Boat with Chest | 13 | 13 |
| `cherry_chest_boat` | Cherry Boat with Chest | 13 | 13 |
| `dark_oak_chest_boat` | Dark Oak Boat with Chest | 13 | 13 |
| `jungle_chest_boat` | Jungle Boat with Chest | 13 | 13 |
| `mangrove_chest_boat` | Mangrove Boat with Chest | 13 | 13 |
| `oak_chest_boat` | Oak Boat with Chest | 13 | 13 |
| `pale_oak_chest_boat` | Pale Oak Boat with Chest | 23 | **13** |
| `poplar_chest_boat` | Poplar Boat with Chest | 23 | **13** |
| `spruce_chest_boat` | Spruce Boat with Chest | 13 | 13 |
| `trapped_chest` | Trapped Chest | 13 | 13 |
| `black_cushion` | Black Cushion | 12 | 12 |
| `blue_cushion` | Blue Cushion | 12 | 12 |
| `brown_cushion` | Brown Cushion | 12 | 12 |
| `copper_boots` | Copper Boots | 12 | 12 |
| `copper_trapdoor` | Copper Trapdoor | 12 | 12 |
| `cyan_cushion` | Cyan Cushion | 12 | 12 |
| `end_rod` | End Rod | 12 | 12 |
| `exposed_copper_trapdoor` | Exposed Copper Trapdoor | 20 | **12** |
| `gray_cushion` | Gray Cushion | 12 | 12 |
| `green_cushion` | Green Cushion | 12 | 12 |
| `item_frame` | Item Frame | 12 | 12 |
| `light_blue_cushion` | Light Blue Cushion | 12 | 12 |
| `light_gray_cushion` | Light Gray Cushion | 12 | 12 |
| `lime_cushion` | Lime Cushion | 12 | 12 |
| `magenta_cushion` | Magenta Cushion | 12 | 12 |
| `mushroom_stem` | Mushroom Stem | 12 | 12 |
| `orange_cushion` | Orange Cushion | 12 | 12 |
| `oxidized_copper_trapdoor` | Oxidized Copper Trapdoor | 20 | **12** |
| `pale_oak_log` | Pale Oak Log | 12 | 12 |
| `pale_oak_wood` | Pale Oak Wood | 12 | 12 |
| `pink_cushion` | Pink Cushion | 12 | 12 |
| `poplar_log` | Poplar Log | 12 | 12 |
| `poplar_wood` | Poplar Wood | 12 | 12 |
| `purple_cushion` | Purple Cushion | 12 | 12 |
| `red_cushion` | Red Cushion | 12 | 12 |
| `repeater` | Redstone Repeater | 12 | 12 |
| `soul_campfire` | Soul Campfire | 12 | 12 |
| `spectral_arrow` | Spectral Arrow | 12 | 12 |
| `stripped_pale_oak_log` | Stripped Pale Oak Log | 12 | 12 |
| `stripped_pale_oak_wood` | Stripped Pale Oak Wood | 12 | 12 |
| `stripped_poplar_log` | Stripped Poplar Log | 12 | 12 |
| `stripped_poplar_wood` | Stripped Poplar Wood | 12 | 12 |
| `waxed_copper_trapdoor` | Waxed Copper Trapdoor | 18 | **12** |
| `waxed_exposed_copper_trapdoor` | Waxed Exposed Copper Trapdoor | 20 | **12** |
| `waxed_oxidized_copper_trapdoor` | Waxed Oxidized Copper Trapdoor | 20 | **12** |
| `waxed_weathered_copper_trapdoor` | Waxed Weathered Copper Trapdoor | 20 | **12** |
| `weathered_copper_trapdoor` | Weathered Copper Trapdoor | 20 | **12** |
| `white_cushion` | White Cushion | 12 | 12 |
| `yellow_cushion` | Yellow Cushion | 12 | 12 |
| `copper_axe` | Copper Axe | 11 | 11 |
| `copper_pickaxe` | Copper Pickaxe | 11 | 11 |
| `flint_and_steel` | Flint and Steel | 11 | 11 |
| `golden_carrot` | Golden Carrot | 11 | 11 |
| `golden_shovel` | Golden Shovel | 11 | 11 |
| `golden_spear` | Golden Spear | 11 | 11 |
| `note_block` | Note Block | 11 | 11 |
| `stonecutter` | Stonecutter | 11 | 11 |
| `acacia_hanging_sign` | Acacia Hanging Sign | 10 | 10 |
| `amethyst_shard` | Amethyst Shard | 10 | 10 |
| `bamboo_hanging_sign` | Bamboo Hanging Sign | 10 | 10 |
| `birch_hanging_sign` | Birch Hanging Sign | 10 | 10 |
| `black_candle` | Black Candle | 11 | **10** |
| `black_wool` | Black Wool | 10 | 10 |
| `blue_candle` | Blue Candle | 12 | **10** |
| `blue_wool` | Blue Wool | 10 | 10 |
| `book` | Book | 10 | 10 |
| `brown_candle` | Brown Candle | 12 | **10** |
| `brown_wool` | Brown Wool | 10 | 10 |
| `campfire` | Campfire | 10 | 10 |
| `candle` | Candle | 8 | **10** |
| `cherry_hanging_sign` | Cherry Hanging Sign | 10 | 10 |
| `crimson_fungus` | Crimson Fungus | 10 | 10 |
| `crimson_hanging_sign` | Crimson Hanging Sign | 10 | 10 |
| `cyan_candle` | Cyan Candle | 11 | **10** |
| `cyan_wool` | Cyan Wool | 10 | 10 |
| `dark_oak_hanging_sign` | Dark Oak Hanging Sign | 10 | 10 |
| `dropper` | Dropper | 10 | 10 |
| `fletching_table` | Fletching Table | 10 | 10 |
| `gray_candle` | Gray Candle | 10 | 10 |
| `gray_wool` | Gray Wool | 10 | 10 |
| `green_candle` | Green Candle | 10 | 10 |
| `green_wool` | Green Wool | 10 | 10 |
| `iron_shovel` | Iron Shovel | 10 | 10 |
| `iron_spear` | Iron Spear | 10 | 10 |
| `jungle_hanging_sign` | Jungle Hanging Sign | 10 | 10 |
| `light_blue_candle` | Light Blue Candle | 11 | **10** |
| `light_blue_wool` | Light Blue Wool | 10 | 10 |
| `light_gray_candle` | Light Gray Candle | 9 | **10** |
| `light_gray_wool` | Light Gray Wool | 9 | **10** |
| `lime_candle` | Lime Candle | 9 | **10** |
| `lime_wool` | Lime Wool | 9 | **10** |
| `magenta_candle` | Magenta Candle | 10 | 10 |
| `magenta_wool` | Magenta Wool | 10 | 10 |
| `mangrove_hanging_sign` | Mangrove Hanging Sign | 10 | 10 |
| `oak_hanging_sign` | Oak Hanging Sign | 10 | 10 |
| `obsidian` | Obsidian | 10 | 10 |
| `orange_candle` | Orange Candle | 10 | 10 |
| `orange_wool` | Orange Wool | 10 | 10 |
| `pale_oak_hanging_sign` | Pale Oak Hanging Sign | 10 | 10 |
| `pink_candle` | Pink Candle | 9 | **10** |
| `pink_wool` | Pink Wool | 9 | **10** |
| `pitcher_plant` | Pitcher Plant | 15 | **10** |
| `pitcher_pod` | Pitcher Pod | 15 | **10** |
| `poplar_hanging_sign` | Poplar Hanging Sign | 10 | 10 |
| `purple_candle` | Purple Candle | 11 | **10** |
| `purple_wool` | Purple Wool | 10 | 10 |
| `rabbit_stew` | Rabbit Stew | 10 | 10 |
| `red_candle` | Red Candle | 10 | 10 |
| `red_wool` | Red Wool | 10 | 10 |
| `shroomlight` | Shroomlight | 10 | 10 |
| `spruce_hanging_sign` | Spruce Hanging Sign | 10 | 10 |
| `warped_fungus` | Warped Fungus | 10 | 10 |
| `warped_fungus_on_a_stick` | Warped Fungus on a Stick | 10 | 10 |
| `warped_hanging_sign` | Warped Hanging Sign | 10 | 10 |
| `white_candle` | White Candle | 9 | **10** |
| `white_wool` | White Wool | 8 | **10** |
| `yellow_candle` | Yellow Candle | 11 | **10** |
| `yellow_wool` | Yellow Wool | 10 | 10 |

### D — หาง่าย / วัตถุดิบพื้นฐาน (290 รายการ)

| ไอเท็ม | ชื่อ | เดิม | ใหม่ |
|---|---|---:|---:|
| `resin_block` | Block of Resin | 9 | 9 |
| `bone_block` | Bone Block | 9 | 9 |
| `bow` | Bow | 9 | 9 |
| `chiseled_bookshelf` | Chiseled Bookshelf | 9 | 9 |
| `copper_lantern` | Copper Lantern | 9 | 9 |
| `deepslate_gold_ore` | Deepslate Gold Ore | 9 | 9 |
| `dried_kelp_block` | Dried Kelp Block | 9 | 9 |
| `exposed_copper_lantern` | Exposed Copper Lantern | 25 | **9** |
| `exposed_lightning_rod` | Exposed Lightning Rod | 15 | **9** |
| `gold_ingot` | Gold Ingot | 9 | 9 |
| `gold_ore` | Gold Ore | 9 | 9 |
| `hay_block` | Hay Bale | 9 | 9 |
| `jack_o_lantern` | Jack o'Lantern | 9 | 9 |
| `lantern` | Lantern | 9 | 9 |
| `lightning_rod` | Lightning Rod | 9 | 9 |
| `nether_gold_ore` | Nether Gold Ore | 9 | 9 |
| `oxidized_copper_lantern` | Oxidized Copper Lantern | 25 | **9** |
| `oxidized_lightning_rod` | Oxidized Lightning Rod | 15 | **9** |
| `powered_rail` | Powered Rail | 9 | 9 |
| `raw_gold` | Raw Gold | 15 | **9** |
| `soul_lantern` | Soul Lantern | 9 | 9 |
| `waxed_copper_lantern` | Waxed Copper Lantern | 15 | **9** |
| `waxed_exposed_copper_lantern` | Waxed Exposed Copper Lantern | 25 | **9** |
| `waxed_exposed_lightning_rod` | Waxed Exposed Lightning Rod | 15 | **9** |
| `waxed_lightning_rod` | Waxed Lightning Rod | 15 | **9** |
| `waxed_oxidized_copper_lantern` | Waxed Oxidized Copper Lantern | 25 | **9** |
| `waxed_oxidized_lightning_rod` | Waxed Oxidized Lightning Rod | 15 | **9** |
| `waxed_weathered_copper_lantern` | Waxed Weathered Copper Lantern | 25 | **9** |
| `waxed_weathered_lightning_rod` | Waxed Weathered Lightning Rod | 15 | **9** |
| `weathered_copper_lantern` | Weathered Copper Lantern | 25 | **9** |
| `weathered_lightning_rod` | Weathered Lightning Rod | 15 | **9** |
| `activator_rail` | Activator Rail | 8 | 8 |
| `barrel` | Barrel | 8 | 8 |
| `beetroot_soup` | Beetroot Soup | 8 | 8 |
| `black_bundle` | Black Bundle | 15 | **8** |
| `black_concrete` | Black Concrete | 8 | 8 |
| `black_glazed_terracotta` | Black Glazed Terracotta | 8 | 8 |
| `black_terracotta` | Black Terracotta | 8 | 8 |
| `blue_bundle` | Blue Bundle | 15 | **8** |
| `blue_concrete` | Blue Concrete | 8 | 8 |
| `blue_glazed_terracotta` | Blue Glazed Terracotta | 8 | 8 |
| `blue_terracotta` | Blue Terracotta | 8 | 8 |
| `bricks` | Bricks | 8 | 8 |
| `brown_bundle` | Brown Bundle | 15 | **8** |
| `brown_concrete` | Brown Concrete | 8 | 8 |
| `brown_glazed_terracotta` | Brown Glazed Terracotta | 8 | 8 |
| `brown_terracotta` | Brown Terracotta | 8 | 8 |
| `bundle` | Bundle | 8 | 8 |
| `carrot_on_a_stick` | Carrot on a Stick | 8 | 8 |
| `cartography_table` | Cartography Table | 8 | 8 |
| `carved_pumpkin` | Carved Pumpkin | 8 | 8 |
| `chest` | Chest | 8 | 8 |
| `chiseled_cinnabar` | Chiseled Cinnabar | 8 | 8 |
| `chiseled_sulfur` | Chiseled Sulfur | 8 | 8 |
| `clay` | Clay | 8 | 8 |
| `copper_hoe` | Copper Hoe | 8 | 8 |
| `cyan_bundle` | Cyan Bundle | 15 | **8** |
| `cyan_concrete` | Cyan Concrete | 8 | 8 |
| `cyan_glazed_terracotta` | Cyan Glazed Terracotta | 8 | 8 |
| `cyan_terracotta` | Cyan Terracotta | 8 | 8 |
| `decorated_pot` | Decorated Pot | 8 | 8 |
| `deepslate_emerald_ore` | Deepslate Emerald Ore | 5 | **8** |
| `deepslate_iron_ore` | Deepslate Iron Ore | 8 | 8 |
| `detector_rail` | Detector Rail | 8 | 8 |
| `emerald` | Emerald | 5 | **8** |
| `emerald_ore` | Emerald Ore | 5 | **8** |
| `furnace` | Furnace | 8 | 8 |
| `glistering_melon_slice` | Glistering Melon Slice | 8 | 8 |
| `gray_bundle` | Gray Bundle | 15 | **8** |
| `gray_concrete` | Gray Concrete | 8 | 8 |
| `gray_glazed_terracotta` | Gray Glazed Terracotta | 8 | 8 |
| `gray_terracotta` | Gray Terracotta | 8 | 8 |
| `green_bundle` | Green Bundle | 15 | **8** |
| `green_concrete` | Green Concrete | 8 | 8 |
| `green_glazed_terracotta` | Green Glazed Terracotta | 8 | 8 |
| `green_terracotta` | Green Terracotta | 8 | 8 |
| `honey_bottle` | Honey Bottle | 8 | 8 |
| `iron_ingot` | Iron Ingot | 8 | 8 |
| `iron_ore` | Iron Ore | 8 | 8 |
| `light_blue_bundle` | Light Blue Bundle | 15 | **8** |
| `light_blue_concrete` | Light Blue Concrete | 8 | 8 |
| `light_blue_glazed_terracotta` | Light Blue Glazed Terracotta | 8 | 8 |
| `light_blue_terracotta` | Light Blue Terracotta | 8 | 8 |
| `light_gray_bundle` | Light Gray Bundle | 15 | **8** |
| `light_gray_concrete` | Light Gray Concrete | 8 | 8 |
| `light_gray_glazed_terracotta` | Light Gray Glazed Terracotta | 8 | 8 |
| `light_gray_terracotta` | Light Gray Terracotta | 8 | 8 |
| `lime_bundle` | Lime Bundle | 15 | **8** |
| `lime_concrete` | Lime Concrete | 8 | 8 |
| `lime_glazed_terracotta` | Lime Glazed Terracotta | 8 | 8 |
| `lime_terracotta` | Lime Terracotta | 8 | 8 |
| `magenta_bundle` | Magenta Bundle | 15 | **8** |
| `magenta_concrete` | Magenta Concrete | 8 | 8 |
| `magenta_glazed_terracotta` | Magenta Glazed Terracotta | 8 | 8 |
| `magenta_terracotta` | Magenta Terracotta | 8 | 8 |
| `orange_bundle` | Orange Bundle | 15 | **8** |
| `orange_concrete` | Orange Concrete | 8 | 8 |
| `orange_glazed_terracotta` | Orange Glazed Terracotta | 8 | 8 |
| `orange_terracotta` | Orange Terracotta | 8 | 8 |
| `pale_oak_sapling` | Pale Oak Sapling | 10 | **8** |
| `pale_oak_trapdoor` | Pale Oak Trapdoor | 8 | 8 |
| `pink_bundle` | Pink Bundle | 15 | **8** |
| `pink_concrete` | Pink Concrete | 8 | 8 |
| `pink_glazed_terracotta` | Pink Glazed Terracotta | 8 | 8 |
| `pink_terracotta` | Pink Terracotta | 8 | 8 |
| `poplar_sapling` | Poplar Sapling | 10 | **8** |
| `poplar_trapdoor` | Poplar Trapdoor | 8 | 8 |
| `prismarine_crystals` | Prismarine Crystals | 8 | 8 |
| `purple_bundle` | Purple Bundle | 15 | **8** |
| `purple_concrete` | Purple Concrete | 8 | 8 |
| `purple_glazed_terracotta` | Purple Glazed Terracotta | 8 | 8 |
| `purple_terracotta` | Purple Terracotta | 8 | 8 |
| `quartz_slab` | Quartz Slab | 4 | **8** |
| `raw_iron` | Raw Iron | 8 | 8 |
| `red_bundle` | Red Bundle | 15 | **8** |
| `red_concrete` | Red Concrete | 8 | 8 |
| `red_glazed_terracotta` | Red Glazed Terracotta | 8 | 8 |
| `red_terracotta` | Red Terracotta | 8 | 8 |
| `smooth_quartz_slab` | Smooth Quartz Slab | 4 | **8** |
| `terracotta` | Terracotta | 8 | 8 |
| `white_bundle` | White Bundle | 15 | **8** |
| `white_concrete` | White Concrete | 8 | 8 |
| `white_glazed_terracotta` | White Glazed Terracotta | 8 | 8 |
| `white_terracotta` | White Terracotta | 8 | 8 |
| `yellow_bundle` | Yellow Bundle | 15 | **8** |
| `yellow_concrete` | Yellow Concrete | 8 | 8 |
| `yellow_glazed_terracotta` | Yellow Glazed Terracotta | 8 | 8 |
| `yellow_terracotta` | Yellow Terracotta | 8 | 8 |
| `armor_stand` | Armor Stand | 7 | 7 |
| `composter` | Composter | 7 | 7 |
| `copper_sword` | Copper Sword | 7 | 7 |
| `fishing_rod` | Fishing Rod | 7 | 7 |
| `pumpkin_pie` | Pumpkin Pie | 7 | 7 |
| `chain` | Chain | 5 | **6** |
| `cherry_sapling` | Cherry Sapling | 6 | 6 |
| `cherry_wood` | Cherry Wood | 6 | 6 |
| `chiseled_copper` | Chiseled Copper | 6 | 6 |
| `chorus_flower` | Chorus Flower | 6 | 6 |
| `copper_bars` | Copper Bars | 1 | **6** |
| `copper_chain` | Copper Chain | 5 | **6** |
| `copper_grate` | Copper Grate | 6 | 6 |
| `cut_copper` | Cut Copper | 6 | 6 |
| `cut_copper_stairs` | Cut Copper Stairs | 6 | 6 |
| `exposed_chiseled_copper` | Exposed Chiseled Copper | 6 | 6 |
| `exposed_copper_bars` | Exposed Copper Bars | 25 | **6** |
| `exposed_copper_chain` | Exposed Copper Chain | 25 | **6** |
| `exposed_copper_grate` | Exposed Copper Grate | 6 | 6 |
| `exposed_cut_copper` | Exposed Cut Copper | 6 | 6 |
| `exposed_cut_copper_stairs` | Exposed Cut Copper Stairs | 6 | 6 |
| `flower_pot` | Flower Pot | 6 | 6 |
| `glow_ink_sac` | Glow Ink Sac | 6 | 6 |
| `glowstone_dust` | Glowstone Dust | 6 | 6 |
| `honeycomb` | Honeycomb | 6 | 6 |
| `iron_chain` | Iron Chain | 10 | **6** |
| `loom` | Loom | 6 | 6 |
| `melon` | Melon | 6 | 6 |
| `oxidized_chiseled_copper` | Oxidized Chiseled Copper | 6 | 6 |
| `oxidized_copper_bars` | Oxidized Copper Bars | 25 | **6** |
| `oxidized_copper_chain` | Oxidized Copper Chain | 25 | **6** |
| `oxidized_copper_grate` | Oxidized Copper Grate | 6 | 6 |
| `oxidized_cut_copper` | Oxidized Cut Copper | 6 | 6 |
| `oxidized_cut_copper_stairs` | Oxidized Cut Copper Stairs | 6 | 6 |
| `pale_oak_door` | Pale Oak Door | 6 | 6 |
| `pale_oak_pressure_plate` | Pale Oak Pressure Plate | 6 | 6 |
| `pale_oak_sign` | Pale Oak Sign | 6 | 6 |
| `poplar_door` | Poplar Door | 6 | 6 |
| `poplar_pressure_plate` | Poplar Pressure Plate | 6 | 6 |
| `poplar_sign` | Poplar Sign | 6 | 6 |
| `pufferfish` | Pufferfish | 15 | **6** |
| `red_nether_bricks` | Red Nether Bricks | 6 | 6 |
| `sea_pickle` | Sea Pickle | 15 | **6** |
| `spore_blossom` | Spore Blossom | 15 | **6** |
| `straw_bed` | Straw Bed | 6 | 6 |
| `stripped_cherry_wood` | Stripped Cherry Wood | 12 | **6** |
| `torchflower` | Torchflower | 6 | 6 |
| `torchflower_seeds` | Torchflower Seeds | 6 | 6 |
| `waxed_chiseled_copper` | Waxed Chiseled Copper | 8 | **6** |
| `waxed_copper_bars` | Waxed Copper Bars | 7 | **6** |
| `waxed_copper_chain` | Waxed Copper Chain | 11 | **6** |
| `waxed_copper_grate` | Waxed Copper Grate | 8 | **6** |
| `waxed_cut_copper` | Waxed Cut Copper | 8 | **6** |
| `waxed_cut_copper_stairs` | Waxed Cut Copper Stairs | 8 | **6** |
| `waxed_exposed_chiseled_copper` | Waxed Exposed Chiseled Copper | 6 | 6 |
| `waxed_exposed_copper_bars` | Waxed Exposed Copper Bars | 25 | **6** |
| `waxed_exposed_copper_chain` | Waxed Exposed Copper Chain | 25 | **6** |
| `waxed_exposed_copper_grate` | Waxed Exposed Copper Grate | 6 | 6 |
| `waxed_exposed_cut_copper` | Waxed Exposed Cut Copper | 6 | 6 |
| `waxed_exposed_cut_copper_stairs` | Waxed Exposed Cut Copper Stairs | 6 | 6 |
| `waxed_oxidized_chiseled_copper` | Waxed Oxidized Chiseled Copper | 6 | 6 |
| `waxed_oxidized_copper_bars` | Waxed Oxidized Copper Bars | 25 | **6** |
| `waxed_oxidized_copper_chain` | Waxed Oxidized Copper Chain | 25 | **6** |
| `waxed_oxidized_copper_grate` | Waxed Oxidized Copper Grate | 6 | 6 |
| `waxed_oxidized_cut_copper` | Waxed Oxidized Cut Copper | 6 | 6 |
| `waxed_oxidized_cut_copper_stairs` | Waxed Oxidized Cut Copper Stairs | 6 | 6 |
| `waxed_weathered_chiseled_copper` | Waxed Weathered Chiseled Copper | 6 | 6 |
| `waxed_weathered_copper_bars` | Waxed Weathered Copper Bars | 25 | **6** |
| `waxed_weathered_copper_chain` | Waxed Weathered Copper Chain | 25 | **6** |
| `waxed_weathered_copper_grate` | Waxed Weathered Copper Grate | 6 | 6 |
| `waxed_weathered_cut_copper` | Waxed Weathered Cut Copper | 6 | 6 |
| `waxed_weathered_cut_copper_stairs` | Waxed Weathered Cut Copper Stairs | 6 | 6 |
| `weathered_chiseled_copper` | Weathered Chiseled Copper | 6 | 6 |
| `weathered_copper_bars` | Weathered Copper Bars | 25 | **6** |
| `weathered_copper_chain` | Weathered Copper Chain | 25 | **6** |
| `weathered_copper_grate` | Weathered Copper Grate | 6 | 6 |
| `weathered_cut_copper` | Weathered Cut Copper | 6 | 6 |
| `weathered_cut_copper_stairs` | Weathered Cut Copper Stairs | 6 | 6 |
| `acacia_boat` | Acacia Boat | 5 | 5 |
| `acacia_wood` | Acacia Wood | 5 | 5 |
| `bamboo_raft` | Bamboo Raft | 5 | 5 |
| `birch_boat` | Birch Boat | 5 | 5 |
| `birch_wood` | Birch Wood | 5 | 5 |
| `black_carpet` | Black Carpet | 5 | 5 |
| `blue_carpet` | Blue Carpet | 5 | 5 |
| `blue_dye` | Blue Dye | 5 | 5 |
| `blue_orchid` | Blue Orchid | 6 | **5** |
| `brown_carpet` | Brown Carpet | 5 | 5 |
| `brown_dye` | Brown Dye | 15 | **5** |
| `cactus_flower` | Cactus Flower | 6 | **5** |
| `calcite` | Calcite | 5 | 5 |
| `cherry_boat` | Cherry Boat | 5 | 5 |
| `cherry_log` | Cherry Log | 5 | 5 |
| `coal` | Coal | 5 | 5 |
| `coal_ore` | Coal Ore | 5 | 5 |
| `cocoa_beans` | Cocoa Beans | 15 | **5** |
| `cooked_porkchop` | Cooked Porkchop | 5 | 5 |
| `cooked_rabbit` | Cooked Rabbit | 5 | 5 |
| `copper_shovel` | Copper Shovel | 5 | 5 |
| `copper_spear` | Copper Spear | 5 | 5 |
| `crimson_hyphae` | Crimson Hyphae | 5 | 5 |
| `cyan_carpet` | Cyan Carpet | 5 | 5 |
| `dark_oak_boat` | Dark Oak Boat | 5 | 5 |
| `dark_oak_wood` | Dark Oak Wood | 5 | 5 |
| `deepslate_coal_ore` | Deepslate Coal Ore | 5 | 5 |
| `deepslate_lapis_ore` | Deepslate Lapis Lazuli Ore | 5 | 5 |
| `dripstone_block` | Dripstone Block | 5 | 5 |
| `firefly_bush` | Firefly Bush | 15 | **5** |
| `flowering_azalea` | Flowering Azalea | 6 | **5** |
| `gilded_blackstone` | Gilded Blackstone | 5 | 5 |
| `gray_carpet` | Gray Carpet | 5 | 5 |
| `green_carpet` | Green Carpet | 5 | 5 |
| `grindstone` | Grindstone | 5 | 5 |
| `gunpowder` | Gunpowder | 5 | 5 |
| `jungle_boat` | Jungle Boat | 5 | 5 |
| `jungle_sapling` | Jungle Sapling | 5 | 5 |
| `jungle_wood` | Jungle Wood | 5 | 5 |
| `lapis_lazuli` | Lapis Lazuli | 5 | 5 |
| `lapis_ore` | Lapis Lazuli Ore | 5 | 5 |
| `lead` | Lead | 5 | 5 |
| `light_blue_carpet` | Light Blue Carpet | 5 | 5 |
| `light_gray_carpet` | Light Gray Carpet | 5 | 5 |
| `lily_of_the_valley` | Lily of the Valley | 15 | **5** |
| `lime_carpet` | Lime Carpet | 5 | 5 |
| `magenta_carpet` | Magenta Carpet | 5 | 5 |
| `mangrove_boat` | Mangrove Boat | 5 | 5 |
| `mangrove_propagule` | Mangrove Propagule | 5 | 5 |
| `mangrove_wood` | Mangrove Wood | 5 | 5 |
| `nether_quartz_ore` | Nether Quartz Ore | 5 | 5 |
| `nether_wart` | Nether Wart | 5 | 5 |
| `oak_boat` | Oak Boat | 5 | 5 |
| `oak_wood` | Oak Wood | 5 | 5 |
| `orange_carpet` | Orange Carpet | 5 | 5 |
| `pink_carpet` | Pink Carpet | 5 | 5 |
| `pointed_dripstone` | Pointed Dripstone | 5 | 5 |
| `prismarine_shard` | Prismarine Shard | 5 | 5 |
| `purple_carpet` | Purple Carpet | 5 | 5 |
| `beef` | Raw Beef | 5 | 5 |
| `porkchop` | Raw Porkchop | 5 | 5 |
| `rabbit` | Raw Rabbit | 5 | 5 |
| `red_carpet` | Red Carpet | 5 | 5 |
| `spruce_boat` | Spruce Boat | 5 | 5 |
| `spruce_wood` | Spruce Wood | 5 | 5 |
| `cooked_beef` | Steak | 5 | 5 |
| `stone_axe` | Stone Axe | 5 | 5 |
| `stone_pickaxe` | Stone Pickaxe | 5 | 5 |
| `stripped_acacia_wood` | Stripped Acacia Wood | 12 | **5** |
| `stripped_birch_wood` | Stripped Birch Wood | 12 | **5** |
| `stripped_cherry_log` | Stripped Cherry Log | 12 | **5** |
| `stripped_crimson_hyphae` | Stripped Crimson Hyphae | 14 | **5** |
| `stripped_dark_oak_wood` | Stripped Dark Oak Wood | 12 | **5** |
| `stripped_jungle_wood` | Stripped Jungle Wood | 12 | **5** |
| `stripped_mangrove_wood` | Stripped Mangrove Wood | 12 | **5** |
| `stripped_oak_wood` | Stripped Oak Wood | 12 | **5** |
| `stripped_spruce_wood` | Stripped Spruce Wood | 12 | **5** |
| `stripped_warped_hyphae` | Stripped Warped Hyphae | 14 | **5** |
| `tripwire_hook` | Tripwire Hook | 5 | 5 |
| `warped_hyphae` | Warped Hyphae | 5 | 5 |
| `white_carpet` | White Carpet | 5 | 5 |
| `wooden_axe` | Wooden Axe | 5 | 5 |
| `wooden_pickaxe` | Wooden Pickaxe | 5 | 5 |
| `yellow_carpet` | Yellow Carpet | 5 | 5 |

### E — หาง่ายมาก / ของใช้ทั่วไป (454 รายการ)

| ไอเท็ม | ชื่อ | เดิม | ใหม่ |
|---|---|---:|---:|
| `acacia_fence_gate` | Acacia Fence Gate | 4 | 4 |
| `acacia_log` | Acacia Log | 4 | 4 |
| `acacia_sapling` | Acacia Sapling | 5 | **4** |
| `acacia_shelf` | Acacia Shelf | 4 | 4 |
| `allium` | Allium | 6 | **4** |
| `apple` | Apple | 4 | 4 |
| `azalea` | Azalea | 15 | **4** |
| `azure_bluet` | Azure Bluet | 6 | **4** |
| `bamboo_fence_gate` | Bamboo Fence Gate | 4 | 4 |
| `bamboo_shelf` | Bamboo Shelf | 4 | 4 |
| `big_dripleaf` | Big Dripleaf | 15 | **4** |
| `birch_fence_gate` | Birch Fence Gate | 4 | 4 |
| `birch_log` | Birch Log | 4 | 4 |
| `birch_sapling` | Birch Sapling | 5 | **4** |
| `birch_shelf` | Birch Shelf | 4 | 4 |
| `black_concrete_slab` | Black Concrete Slab | 4 | 4 |
| `black_concrete_stairs` | Black Concrete Stairs | 4 | 4 |
| `black_wool_slab` | Black Wool Slab | 4 | 4 |
| `black_wool_stairs` | Black Wool Stairs | 4 | 4 |
| `bamboo_block` | Block of Bamboo | 4 | 4 |
| `stripped_bamboo_block` | Block of Stripped Bamboo | 14 | **4** |
| `blue_concrete_slab` | Blue Concrete Slab | 4 | 4 |
| `blue_concrete_stairs` | Blue Concrete Stairs | 4 | 4 |
| `blue_wool_slab` | Blue Wool Slab | 4 | 4 |
| `blue_wool_stairs` | Blue Wool Stairs | 4 | 4 |
| `brick_slab` | Brick Slab | 4 | 4 |
| `brick_stairs` | Brick Stairs | 4 | 4 |
| `brick_wall` | Brick Wall | 4 | 4 |
| `brown_concrete_slab` | Brown Concrete Slab | 4 | 4 |
| `brown_concrete_stairs` | Brown Concrete Stairs | 4 | 4 |
| `brown_wool_slab` | Brown Wool Slab | 4 | 4 |
| `brown_wool_stairs` | Brown Wool Stairs | 4 | 4 |
| `charcoal` | Charcoal | 4 | 4 |
| `cherry_fence_gate` | Cherry Fence Gate | 4 | 4 |
| `cherry_shelf` | Cherry Shelf | 4 | 4 |
| `chiseled_resin_bricks` | Chiseled Resin Bricks | 4 | 4 |
| `chorus_fruit` | Chorus Fruit | 4 | 4 |
| `cinnabar_brick_slab` | Cinnabar Brick Slab | 4 | 4 |
| `cinnabar_brick_stairs` | Cinnabar Brick Stairs | 4 | 4 |
| `cinnabar_brick_wall` | Cinnabar Brick Wall | 4 | 4 |
| `cinnabar_slab` | Cinnabar Slab | 4 | 4 |
| `cinnabar_stairs` | Cinnabar Stairs | 4 | 4 |
| `cinnabar_wall` | Cinnabar Wall | 4 | 4 |
| `closed_eyeblossom` | Closed Eyeblossom | 15 | **4** |
| `cooked_chicken` | Cooked Chicken | 4 | 4 |
| `cooked_mutton` | Cooked Mutton | 4 | 4 |
| `cooked_salmon` | Cooked Salmon | 4 | 4 |
| `cornflower` | Cornflower | 6 | **4** |
| `crafting_table` | Crafting Table | 4 | 4 |
| `crimson_fence_gate` | Crimson Fence Gate | 4 | 4 |
| `crimson_shelf` | Crimson Shelf | 4 | 4 |
| `crimson_stem` | Crimson Stem | 4 | 4 |
| `cyan_concrete_slab` | Cyan Concrete Slab | 4 | 4 |
| `cyan_concrete_stairs` | Cyan Concrete Stairs | 4 | 4 |
| `cyan_wool_slab` | Cyan Wool Slab | 4 | 4 |
| `cyan_wool_stairs` | Cyan Wool Stairs | 4 | 4 |
| `dark_oak_fence_gate` | Dark Oak Fence Gate | 4 | 4 |
| `dark_oak_log` | Dark Oak Log | 4 | 4 |
| `dark_oak_sapling` | Dark Oak Sapling | 5 | **4** |
| `dark_oak_shelf` | Dark Oak Shelf | 4 | 4 |
| `dark_prismarine_slab` | Dark Prismarine Slab | 4 | 4 |
| `dark_prismarine_stairs` | Dark Prismarine Stairs | 4 | 4 |
| `gray_concrete_slab` | Gray Concrete Slab | 4 | 4 |
| `gray_concrete_stairs` | Gray Concrete Stairs | 4 | 4 |
| `gray_wool_slab` | Gray Wool Slab | 4 | 4 |
| `gray_wool_stairs` | Gray Wool Stairs | 4 | 4 |
| `green_concrete_slab` | Green Concrete Slab | 4 | 4 |
| `green_concrete_stairs` | Green Concrete Stairs | 4 | 4 |
| `green_wool_slab` | Green Wool Slab | 4 | 4 |
| `green_wool_stairs` | Green Wool Stairs | 4 | 4 |
| `hanging_roots` | Hanging Roots | 15 | **4** |
| `jungle_fence_gate` | Jungle Fence Gate | 4 | 4 |
| `jungle_log` | Jungle Log | 4 | 4 |
| `jungle_shelf` | Jungle Shelf | 4 | 4 |
| `leather` | Leather | 4 | 4 |
| `light_blue_concrete_slab` | Light Blue Concrete Slab | 4 | 4 |
| `light_blue_concrete_stairs` | Light Blue Concrete Stairs | 4 | 4 |
| `light_blue_wool_slab` | Light Blue Wool Slab | 4 | 4 |
| `light_blue_wool_stairs` | Light Blue Wool Stairs | 4 | 4 |
| `light_gray_concrete_slab` | Light Gray Concrete Slab | 4 | 4 |
| `light_gray_concrete_stairs` | Light Gray Concrete Stairs | 4 | 4 |
| `light_gray_wool_slab` | Light Gray Wool Slab | 4 | 4 |
| `light_gray_wool_stairs` | Light Gray Wool Stairs | 4 | 4 |
| `lilac` | Lilac | 6 | **4** |
| `lime_concrete_slab` | Lime Concrete Slab | 4 | 4 |
| `lime_concrete_stairs` | Lime Concrete Stairs | 4 | 4 |
| `lime_wool_slab` | Lime Wool Slab | 4 | 4 |
| `lime_wool_stairs` | Lime Wool Stairs | 4 | 4 |
| `magenta_concrete_slab` | Magenta Concrete Slab | 4 | 4 |
| `magenta_concrete_stairs` | Magenta Concrete Stairs | 4 | 4 |
| `magenta_wool_slab` | Magenta Wool Slab | 4 | 4 |
| `magenta_wool_stairs` | Magenta Wool Stairs | 4 | 4 |
| `mangrove_fence_gate` | Mangrove Fence Gate | 4 | 4 |
| `mangrove_log` | Mangrove Log | 4 | 4 |
| `mangrove_shelf` | Mangrove Shelf | 4 | 4 |
| `quartz` | Nether Quartz | 4 | 4 |
| `oak_fence_gate` | Oak Fence Gate | 4 | 4 |
| `oak_log` | Oak Log | 4 | 4 |
| `oak_shelf` | Oak Shelf | 4 | 4 |
| `open_eyeblossom` | Open Eyeblossom | 15 | **4** |
| `orange_concrete_slab` | Orange Concrete Slab | 4 | 4 |
| `orange_concrete_stairs` | Orange Concrete Stairs | 4 | 4 |
| `orange_tulip` | Orange Tulip | 6 | **4** |
| `orange_wool_slab` | Orange Wool Slab | 4 | 4 |
| `orange_wool_stairs` | Orange Wool Stairs | 4 | 4 |
| `pale_hanging_moss` | Pale Hanging Moss | 15 | **4** |
| `pale_oak_fence` | Pale Oak Fence | 4 | 4 |
| `pale_oak_fence_gate` | Pale Oak Fence Gate | 4 | 4 |
| `pale_oak_shelf` | Pale Oak Shelf | 4 | 4 |
| `pale_oak_stairs` | Pale Oak Stairs | 4 | 4 |
| `peony` | Peony | 6 | **4** |
| `pink_concrete_slab` | Pink Concrete Slab | 4 | 4 |
| `pink_concrete_stairs` | Pink Concrete Stairs | 4 | 4 |
| `pink_petals` | Pink Petals | 15 | **4** |
| `pink_tulip` | Pink Tulip | 6 | **4** |
| `pink_wool_slab` | Pink Wool Slab | 4 | 4 |
| `pink_wool_stairs` | Pink Wool Stairs | 4 | 4 |
| `polished_blackstone_pressure_plate` | Polished Blackstone Pressure Plate | 4 | 4 |
| `polished_cinnabar_slab` | Polished Cinnabar Slab | 4 | 4 |
| `polished_cinnabar_stairs` | Polished Cinnabar Stairs | 4 | 4 |
| `polished_cinnabar_wall` | Polished Cinnabar Wall | 4 | 4 |
| `polished_sulfur_slab` | Polished Sulfur Slab | 4 | 4 |
| `polished_sulfur_stairs` | Polished Sulfur Stairs | 4 | 4 |
| `polished_sulfur_wall` | Polished Sulfur Wall | 4 | 4 |
| `poplar_fence` | Poplar Fence | 4 | 4 |
| `poplar_fence_gate` | Poplar Fence Gate | 4 | 4 |
| `poplar_shelf` | Poplar Shelf | 4 | 4 |
| `poplar_stairs` | Poplar Stairs | 4 | 4 |
| `popped_chorus_fruit` | Popped Chorus Fruit | 4 | 4 |
| `prismarine_brick_slab` | Prismarine Brick Slab | 4 | 4 |
| `prismarine_brick_stairs` | Prismarine Brick Stairs | 4 | 4 |
| `prismarine_slab` | Prismarine Slab | 4 | 4 |
| `prismarine_stairs` | Prismarine Stairs | 4 | 4 |
| `prismarine_wall` | Prismarine Wall | 4 | 4 |
| `pumpkin` | Pumpkin | 4 | 4 |
| `purple_concrete_slab` | Purple Concrete Slab | 4 | 4 |
| `purple_concrete_stairs` | Purple Concrete Stairs | 4 | 4 |
| `purple_wool_slab` | Purple Wool Slab | 4 | 4 |
| `purple_wool_stairs` | Purple Wool Stairs | 4 | 4 |
| `chicken` | Raw Chicken | 4 | 4 |
| `mutton` | Raw Mutton | 4 | 4 |
| `salmon` | Raw Salmon | 4 | 4 |
| `red_concrete_slab` | Red Concrete Slab | 4 | 4 |
| `red_concrete_stairs` | Red Concrete Stairs | 4 | 4 |
| `red_nether_brick_stairs` | Red Nether Brick Stairs | 4 | 4 |
| `red_nether_brick_wall` | Red Nether Brick Wall | 4 | 4 |
| `red_tulip` | Red Tulip | 6 | **4** |
| `red_wool_slab` | Red Wool Slab | 4 | 4 |
| `red_wool_stairs` | Red Wool Stairs | 4 | 4 |
| `redstone_torch` | Redstone Torch | 3 | **4** |
| `resin_brick_stairs` | Resin Brick Stairs | 4 | 4 |
| `resin_brick_wall` | Resin Brick Wall | 4 | 4 |
| `resin_bricks` | Resin Bricks | 4 | 4 |
| `rose_bush` | Rose Bush | 6 | **4** |
| `small_dripleaf` | Small Dripleaf | 15 | **4** |
| `snow_block` | Snow Block | 4 | 4 |
| `spider_eye` | Spider Eye | 4 | 4 |
| `spruce_fence_gate` | Spruce Fence Gate | 4 | 4 |
| `spruce_log` | Spruce Log | 4 | 4 |
| `spruce_sapling` | Spruce Sapling | 5 | **4** |
| `spruce_shelf` | Spruce Shelf | 4 | 4 |
| `stone_hoe` | Stone Hoe | 4 | 4 |
| `stripped_acacia_log` | Stripped Acacia Log | 12 | **4** |
| `stripped_birch_log` | Stripped Birch Log | 12 | **4** |
| `stripped_crimson_stem` | Stripped Crimson Stem | 12 | **4** |
| `stripped_dark_oak_log` | Stripped Dark Oak Log | 12 | **4** |
| `stripped_jungle_log` | Stripped Jungle Log | 12 | **4** |
| `stripped_mangrove_log` | Stripped Mangrove Log | 12 | **4** |
| `stripped_oak_log` | Stripped Oak Log | 12 | **4** |
| `stripped_spruce_log` | Stripped Spruce Log | 12 | **4** |
| `stripped_warped_stem` | Stripped Warped Stem | 12 | **4** |
| `sulfur_brick_slab` | Sulfur Brick Slab | 4 | 4 |
| `sulfur_brick_stairs` | Sulfur Brick Stairs | 4 | 4 |
| `sulfur_brick_wall` | Sulfur Brick Wall | 4 | 4 |
| `sulfur_slab` | Sulfur Slab | 4 | 4 |
| `sulfur_stairs` | Sulfur Stairs | 4 | 4 |
| `sulfur_wall` | Sulfur Wall | 4 | 4 |
| `sunflower` | Sunflower | 6 | **4** |
| `warped_fence_gate` | Warped Fence Gate | 4 | 4 |
| `warped_shelf` | Warped Shelf | 4 | 4 |
| `warped_stem` | Warped Stem | 4 | 4 |
| `white_concrete_slab` | White Concrete Slab | 4 | 4 |
| `white_concrete_stairs` | White Concrete Stairs | 4 | 4 |
| `white_tulip` | White Tulip | 6 | **4** |
| `white_wool_slab` | White Wool Slab | 4 | 4 |
| `white_wool_stairs` | White Wool Stairs | 4 | 4 |
| `wooden_hoe` | Wooden Hoe | 4 | 4 |
| `yellow_concrete_slab` | Yellow Concrete Slab | 4 | 4 |
| `yellow_concrete_stairs` | Yellow Concrete Stairs | 4 | 4 |
| `yellow_wool_slab` | Yellow Wool Slab | 4 | 4 |
| `yellow_wool_stairs` | Yellow Wool Stairs | 4 | 4 |
| `acacia_trapdoor` | Acacia Trapdoor | 3 | 3 |
| `baked_potato` | Baked Potato | 3 | 3 |
| `bamboo_mosaic_stairs` | Bamboo Mosaic Stairs | 3 | 3 |
| `bamboo_trapdoor` | Bamboo Trapdoor | 3 | 3 |
| `birch_trapdoor` | Birch Trapdoor | 3 | 3 |
| `black_dye` | Black Dye | 3 | 3 |
| `bread` | Bread | 3 | 3 |
| `bush` | Bush | 15 | **3** |
| `carrot` | Carrot | 3 | 3 |
| `cherry_trapdoor` | Cherry Trapdoor | 3 | 3 |
| `cooked_cod` | Cooked Cod | 3 | 3 |
| `copper_ingot` | Copper Ingot | 3 | 3 |
| `copper_ore` | Copper Ore | 3 | 3 |
| `cracked_nether_bricks` | Cracked Nether Bricks | 3 | 3 |
| `crimson_trapdoor` | Crimson Trapdoor | 3 | 3 |
| `cut_copper_slab` | Cut Copper Slab | 3 | 3 |
| `cut_red_sandstone` | Cut Red Sandstone | 3 | 3 |
| `cut_sandstone` | Cut Sandstone | 3 | 3 |
| `cyan_dye` | Cyan Dye | 3 | 3 |
| `dandelion` | Dandelion | 6 | **3** |
| `dark_oak_trapdoor` | Dark Oak Trapdoor | 3 | 3 |
| `deepslate_copper_ore` | Deepslate Copper Ore | 3 | 3 |
| `deepslate_redstone_ore` | Deepslate Redstone Ore | 3 | 3 |
| `exposed_cut_copper_slab` | Exposed Cut Copper Slab | 3 | 3 |
| `flint` | Flint | 3 | 3 |
| `glow_berries` | Glow Berries | 3 | 3 |
| `glow_lichen` | Glow Lichen | 15 | **3** |
| `ink_sac` | Ink Sac | 3 | 3 |
| `iron_bars` | Iron Bars | 3 | 3 |
| `jungle_trapdoor` | Jungle Trapdoor | 3 | 3 |
| `light_blue_dye` | Light Blue Dye | 3 | 3 |
| `mangrove_trapdoor` | Mangrove Trapdoor | 3 | 3 |
| `mud_brick_stairs` | Mud Brick Stairs | 3 | 3 |
| `mud_brick_wall` | Mud Brick Wall | 3 | 3 |
| `mud_bricks` | Mud Bricks | 3 | 3 |
| `muddy_mangrove_roots` | Muddy Mangrove Roots | 4 | **3** |
| `nether_brick_stairs` | Nether Brick Stairs | 3 | 3 |
| `nether_brick_wall` | Nether Brick Wall | 3 | 3 |
| `nether_bricks` | Nether Bricks | 3 | 3 |
| `oak_sapling` | Oak Sapling | 5 | **3** |
| `oak_trapdoor` | Oak Trapdoor | 3 | 3 |
| `oxeye_daisy` | Oxeye Daisy | 6 | **3** |
| `oxidized_cut_copper_slab` | Oxidized Cut Copper Slab | 3 | 3 |
| `packed_mud` | Packed Mud | 3 | 3 |
| `pale_moss_carpet` | Pale Moss Carpet | 5 | **3** |
| `pale_oak_button` | Pale Oak Button | 3 | 3 |
| `pale_oak_planks` | Pale Oak Planks | 3 | 3 |
| `poplar_button` | Poplar Button | 3 | 3 |
| `poplar_planks` | Poplar Planks | 3 | 3 |
| `poppy` | Poppy | 6 | **3** |
| `potato` | Potato | 3 | 3 |
| `purple_dye` | Purple Dye | 3 | 3 |
| `purpur_block` | Purpur Block | 3 | 3 |
| `purpur_stairs` | Purpur Stairs | 3 | 3 |
| `rail` | Rail | 3 | 3 |
| `cod` | Raw Cod | 3 | 3 |
| `raw_copper` | Raw Copper | 3 | 3 |
| `red_nether_brick_slab` | Red Nether Brick Slab | 3 | 3 |
| `red_sandstone` | Red Sandstone | 3 | 3 |
| `red_sandstone_stairs` | Red Sandstone Stairs | 3 | 3 |
| `red_sandstone_wall` | Red Sandstone Wall | 3 | 3 |
| `redstone` | Redstone Dust | 3 | 3 |
| `redstone_ore` | Redstone Ore | 3 | 3 |
| `sandstone` | Sandstone | 3 | 3 |
| `sandstone_stairs` | Sandstone Stairs | 3 | 3 |
| `sandstone_wall` | Sandstone Wall | 3 | 3 |
| `smooth_red_sandstone` | Smooth Red Sandstone | 3 | 3 |
| `smooth_red_sandstone_stairs` | Smooth Red Sandstone Stairs | 3 | 3 |
| `smooth_sandstone` | Smooth Sandstone | 3 | 3 |
| `smooth_sandstone_stairs` | Smooth Sandstone Stairs | 3 | 3 |
| `spruce_trapdoor` | Spruce Trapdoor | 3 | 3 |
| `stone_shovel` | Stone Shovel | 3 | 3 |
| `stone_spear` | Stone Spear | 3 | 3 |
| `stone_sword` | Stone Sword | 3 | 3 |
| `warped_trapdoor` | Warped Trapdoor | 3 | 3 |
| `waxed_cut_copper_slab` | Waxed Cut Copper Slab | 4 | **3** |
| `waxed_exposed_cut_copper_slab` | Waxed Exposed Cut Copper Slab | 3 | 3 |
| `waxed_oxidized_cut_copper_slab` | Waxed Oxidized Cut Copper Slab | 3 | 3 |
| `waxed_weathered_cut_copper_slab` | Waxed Weathered Cut Copper Slab | 3 | 3 |
| `weathered_cut_copper_slab` | Weathered Cut Copper Slab | 3 | 3 |
| `wildflowers` | Wildflowers | 6 | **3** |
| `wooden_shovel` | Wooden Shovel | 3 | 3 |
| `wooden_spear` | Wooden Spear | 3 | 3 |
| `wooden_sword` | Wooden Sword | 3 | 3 |
| `yellow_dye` | Yellow Dye | 3 | 3 |
| `acacia_door` | Acacia Door | 2 | 2 |
| `acacia_fence` | Acacia Fence | 2 | 2 |
| `acacia_pressure_plate` | Acacia Pressure Plate | 2 | 2 |
| `acacia_sign` | Acacia Sign | 2 | 2 |
| `bamboo_door` | Bamboo Door | 2 | 2 |
| `bamboo_fence` | Bamboo Fence | 2 | 2 |
| `bamboo_mosaic` | Bamboo Mosaic | 2 | 2 |
| `bamboo_pressure_plate` | Bamboo Pressure Plate | 2 | 2 |
| `bamboo_sign` | Bamboo Sign | 2 | 2 |
| `basalt` | Basalt | 2 | 2 |
| `beetroot` | Beetroot | 2 | 2 |
| `birch_door` | Birch Door | 2 | 2 |
| `birch_fence` | Birch Fence | 2 | 2 |
| `birch_pressure_plate` | Birch Pressure Plate | 2 | 2 |
| `birch_sign` | Birch Sign | 2 | 2 |
| `black_concrete_powder` | Black Concrete Powder | 2 | 2 |
| `black_stained_glass` | Black Stained Glass | 2 | 2 |
| `blackstone` | Blackstone | 2 | 2 |
| `blackstone_stairs` | Blackstone Stairs | 2 | 2 |
| `blackstone_wall` | Blackstone Wall | 2 | 2 |
| `blue_concrete_powder` | Blue Concrete Powder | 2 | 2 |
| `blue_stained_glass` | Blue Stained Glass | 2 | 2 |
| `bone` | Bone | 2 | 2 |
| `brick` | Brick | 2 | 2 |
| `brown_concrete_powder` | Brown Concrete Powder | 3 | **2** |
| `brown_stained_glass` | Brown Stained Glass | 3 | **2** |
| `cactus` | Cactus | 2 | 2 |
| `cherry_door` | Cherry Door | 2 | 2 |
| `cherry_fence` | Cherry Fence | 2 | 2 |
| `cherry_pressure_plate` | Cherry Pressure Plate | 2 | 2 |
| `cherry_sign` | Cherry Sign | 2 | 2 |
| `chiseled_nether_bricks` | Chiseled Nether Bricks | 2 | 2 |
| `chiseled_polished_blackstone` | Chiseled Polished Blackstone | 2 | 2 |
| `chiseled_red_sandstone` | Chiseled Red Sandstone | 2 | 2 |
| `chiseled_sandstone` | Chiseled Sandstone | 2 | 2 |
| `chiseled_tuff` | Chiseled Tuff | 2 | 2 |
| `chiseled_tuff_bricks` | Chiseled Tuff Bricks | 2 | 2 |
| `clay_ball` | Clay Ball | 2 | 2 |
| `cookie` | Cookie | 2 | 2 |
| `cracked_polished_blackstone_bricks` | Cracked Polished Blackstone Bricks | 2 | 2 |
| `crimson_door` | Crimson Door | 2 | 2 |
| `crimson_fence` | Crimson Fence | 2 | 2 |
| `crimson_pressure_plate` | Crimson Pressure Plate | 2 | 2 |
| `crimson_roots` | Crimson Roots | 15 | **2** |
| `crimson_sign` | Crimson Sign | 2 | 2 |
| `cyan_concrete_powder` | Cyan Concrete Powder | 2 | 2 |
| `cyan_stained_glass` | Cyan Stained Glass | 2 | 2 |
| `dark_oak_door` | Dark Oak Door | 2 | 2 |
| `dark_oak_fence` | Dark Oak Fence | 2 | 2 |
| `dark_oak_pressure_plate` | Dark Oak Pressure Plate | 2 | 2 |
| `dark_oak_sign` | Dark Oak Sign | 2 | 2 |
| `diorite` | Diorite | 2 | 2 |
| `diorite_stairs` | Diorite Stairs | 2 | 2 |
| `diorite_wall` | Diorite Wall | 2 | 2 |
| `dirt_path` | Dirt Path | 2 | 2 |
| `end_stone` | End Stone | 2 | 2 |
| `end_stone_brick_stairs` | End Stone Brick Stairs | 2 | 2 |
| `end_stone_brick_wall` | End Stone Brick Wall | 2 | 2 |
| `end_stone_bricks` | End Stone Bricks | 2 | 2 |
| `feather` | Feather | 2 | 2 |
| `firework_rocket` | Firework Rocket | 2 | 2 |
| `glass` | Glass | 2 | 2 |
| `glass_bottle` | Glass Bottle | 2 | 2 |
| `granite` | Granite | 2 | 2 |
| `granite_stairs` | Granite Stairs | 2 | 2 |
| `granite_wall` | Granite Wall | 2 | 2 |
| `grass_block` | Grass Block | 2 | 2 |
| `gravel` | Gravel | 2 | 2 |
| `gray_concrete_powder` | Gray Concrete Powder | 2 | 2 |
| `gray_dye` | Gray Dye | 2 | 2 |
| `gray_stained_glass` | Gray Stained Glass | 2 | 2 |
| `green_concrete_powder` | Green Concrete Powder | 2 | 2 |
| `green_dye` | Green Dye | 2 | 2 |
| `green_stained_glass` | Green Stained Glass | 2 | 2 |
| `jungle_door` | Jungle Door | 2 | 2 |
| `jungle_fence` | Jungle Fence | 2 | 2 |
| `jungle_pressure_plate` | Jungle Pressure Plate | 2 | 2 |
| `jungle_sign` | Jungle Sign | 2 | 2 |
| `ladder` | Ladder | 2 | 2 |
| `leaf_litter` | Leaf Litter | 1 | **2** |
| `lever` | Lever | 2 | 2 |
| `light_blue_concrete_powder` | Light Blue Concrete Powder | 2 | 2 |
| `light_blue_stained_glass` | Light Blue Stained Glass | 2 | 2 |
| `light_gray_concrete_powder` | Light Gray Concrete Powder | 2 | 2 |
| `light_gray_stained_glass` | Light Gray Stained Glass | 2 | 2 |
| `lily_pad` | Lily Pad | 15 | **2** |
| `lime_concrete_powder` | Lime Concrete Powder | 2 | 2 |
| `lime_stained_glass` | Lime Stained Glass | 2 | 2 |
| `magenta_concrete_powder` | Magenta Concrete Powder | 2 | 2 |
| `magenta_dye` | Magenta Dye | 2 | 2 |
| `magenta_stained_glass` | Magenta Stained Glass | 2 | 2 |
| `mangrove_door` | Mangrove Door | 2 | 2 |
| `mangrove_fence` | Mangrove Fence | 2 | 2 |
| `mangrove_pressure_plate` | Mangrove Pressure Plate | 2 | 2 |
| `mangrove_roots` | Mangrove Roots | 15 | **2** |
| `mangrove_sign` | Mangrove Sign | 2 | 2 |
| `moss_carpet` | Moss Carpet | 1 | **2** |
| `mossy_cobblestone` | Mossy Cobblestone | 2 | 2 |
| `mossy_cobblestone_stairs` | Mossy Cobblestone Stairs | 2 | 2 |
| `mossy_cobblestone_wall` | Mossy Cobblestone Wall | 2 | 2 |
| `mossy_stone_brick_stairs` | Mossy Stone Brick Stairs | 2 | 2 |
| `mossy_stone_brick_wall` | Mossy Stone Brick Wall | 2 | 2 |
| `mossy_stone_bricks` | Mossy Stone Bricks | 2 | 2 |
| `mud` | Mud | 2 | 2 |
| `nether_brick_fence` | Nether Brick Fence | 2 | 2 |
| `nether_sprouts` | Nether Sprouts | 15 | **2** |
| `oak_door` | Oak Door | 2 | 2 |
| `oak_fence` | Oak Fence | 2 | 2 |
| `oak_pressure_plate` | Oak Pressure Plate | 2 | 2 |
| `oak_sign` | Oak Sign | 2 | 2 |
| `orange_concrete_powder` | Orange Concrete Powder | 2 | 2 |
| `orange_dye` | Orange Dye | 2 | 2 |
| `orange_stained_glass` | Orange Stained Glass | 2 | 2 |
| `paper` | Paper | 2 | 2 |
| `pink_concrete_powder` | Pink Concrete Powder | 2 | 2 |
| `pink_stained_glass` | Pink Stained Glass | 2 | 2 |
| `polished_basalt` | Polished Basalt | 2 | 2 |
| `polished_blackstone` | Polished Blackstone | 2 | 2 |
| `polished_blackstone_brick_stairs` | Polished Blackstone Brick Stairs | 2 | 2 |
| `polished_blackstone_brick_wall` | Polished Blackstone Brick Wall | 2 | 2 |
| `polished_blackstone_bricks` | Polished Blackstone Bricks | 2 | 2 |
| `polished_blackstone_button` | Polished Blackstone Button | 2 | 2 |
| `polished_blackstone_stairs` | Polished Blackstone Stairs | 2 | 2 |
| `polished_blackstone_wall` | Polished Blackstone Wall | 2 | 2 |
| `polished_diorite` | Polished Diorite | 2 | 2 |
| `polished_diorite_stairs` | Polished Diorite Stairs | 2 | 2 |
| `polished_granite` | Polished Granite | 2 | 2 |
| `polished_granite_stairs` | Polished Granite Stairs | 2 | 2 |
| `polished_tuff` | Polished Tuff | 2 | 2 |
| `polished_tuff_stairs` | Polished Tuff Stairs | 2 | 2 |
| `polished_tuff_wall` | Polished Tuff Wall | 2 | 2 |
| `purple_concrete_powder` | Purple Concrete Powder | 2 | 2 |
| `purple_stained_glass` | Purple Stained Glass | 2 | 2 |
| `purpur_pillar` | Purpur Pillar | 2 | 2 |
| `rabbit_hide` | Rabbit Hide | 10 | **2** |
| `red_concrete_powder` | Red Concrete Powder | 2 | 2 |
| `red_dye` | Red Dye | 2 | 2 |
| `red_sand` | Red Sand | 2 | 2 |
| `red_stained_glass` | Red Stained Glass | 2 | 2 |
| `resin_brick_slab` | Resin Brick Slab | 2 | 2 |
| `rooted_dirt` | Rooted Dirt | 2 | 2 |
| `sand` | Sand | 2 | 2 |
| `seagrass` | Seagrass | 2 | 2 |
| `short_dry_grass` | Short Dry Grass | 2 | 2 |
| `smooth_basalt` | Smooth Basalt | 2 | 2 |
| `snow` | Snow | 2 | 2 |
| `soul_sand` | Soul Sand | 2 | 2 |
| `soul_soil` | Soul Soil | 2 | 2 |
| `spruce_door` | Spruce Door | 2 | 2 |
| `spruce_fence` | Spruce Fence | 2 | 2 |
| `spruce_pressure_plate` | Spruce Pressure Plate | 2 | 2 |
| `spruce_sign` | Spruce Sign | 2 | 2 |
| `stone_pressure_plate` | Stone Pressure Plate | 2 | 2 |
| `string` | String | 2 | 2 |
| `sugar` | Sugar | 2 | 2 |
| `sugar_cane` | Sugar Cane | 2 | 2 |
| `suspicious_gravel` | Suspicious Gravel | 2 | 2 |
| `suspicious_sand` | Suspicious Sand | 2 | 2 |
| `sweet_berries` | Sweet Berries | 2 | 2 |
| `tall_dry_grass` | Tall Dry Grass | 2 | 2 |
| `tuff` | Tuff | 2 | 2 |
| `tuff_brick_stairs` | Tuff Brick Stairs | 2 | 2 |
| `tuff_brick_wall` | Tuff Brick Wall | 2 | 2 |
| `tuff_bricks` | Tuff Bricks | 2 | 2 |
| `tuff_stairs` | Tuff Stairs | 2 | 2 |
| `tuff_wall` | Tuff Wall | 2 | 2 |
| `twisting_vines` | Twisting Vines | 15 | **2** |
| `vine` | Vines | 15 | **2** |
| `warped_door` | Warped Door | 2 | 2 |
| `warped_fence` | Warped Fence | 2 | 2 |
| `warped_pressure_plate` | Warped Pressure Plate | 2 | 2 |
| `warped_roots` | Warped Roots | 15 | **2** |
| `warped_sign` | Warped Sign | 2 | 2 |
| `weeping_vines` | Weeping Vines | 15 | **2** |
| `white_concrete_powder` | White Concrete Powder | 2 | 2 |
| `white_stained_glass` | White Stained Glass | 2 | 2 |
| `yellow_concrete_powder` | Yellow Concrete Powder | 2 | 2 |
| `yellow_stained_glass` | Yellow Stained Glass | 2 | 2 |

### F — ของพื้นๆ / ขยะ (184 รายการ)

| ไอเท็ม | ชื่อ | เดิม | ใหม่ |
|---|---|---:|---:|
| `acacia_button` | Acacia Button | 1 | 1 |
| `acacia_leaves` | Acacia Leaves | 1 | 1 |
| `acacia_planks` | Acacia Planks | 1 | 1 |
| `acacia_slab` | Acacia Slab | 1 | 1 |
| `acacia_stairs` | Acacia Stairs | 1 | 1 |
| `andesite` | Andesite | 1 | 1 |
| `andesite_slab` | Andesite Slab | 1 | 1 |
| `andesite_stairs` | Andesite Stairs | 1 | 1 |
| `andesite_wall` | Andesite Wall | 1 | 1 |
| `arrow` | Arrow | 1 | 1 |
| `azalea_leaves` | Azalea Leaves | 1 | 1 |
| `bamboo` | Bamboo | 1 | 1 |
| `bamboo_button` | Bamboo Button | 1 | 1 |
| `bamboo_mosaic_slab` | Bamboo Mosaic Slab | 1 | 1 |
| `bamboo_planks` | Bamboo Planks | 1 | 1 |
| `bamboo_slab` | Bamboo Slab | 1 | 1 |
| `bamboo_stairs` | Bamboo Stairs | 1 | 1 |
| `beetroot_seeds` | Beetroot Seeds | 1 | 1 |
| `birch_button` | Birch Button | 1 | 1 |
| `birch_leaves` | Birch Leaves | 1 | 1 |
| `birch_planks` | Birch Planks | 1 | 1 |
| `birch_slab` | Birch Slab | 1 | 1 |
| `birch_stairs` | Birch Stairs | 1 | 1 |
| `black_stained_glass_pane` | Black Stained Glass Pane | 1 | 1 |
| `blackstone_slab` | Blackstone Slab | 1 | 1 |
| `blue_stained_glass_pane` | Blue Stained Glass Pane | 1 | 1 |
| `bone_meal` | Bone Meal | 1 | 1 |
| `bowl` | Bowl | 1 | 1 |
| `brown_stained_glass_pane` | Brown Stained Glass Pane | 1 | 1 |
| `cherry_button` | Cherry Button | 1 | 1 |
| `cherry_leaves` | Cherry Leaves | 1 | 1 |
| `cherry_planks` | Cherry Planks | 1 | 1 |
| `cherry_slab` | Cherry Slab | 1 | 1 |
| `cherry_stairs` | Cherry Stairs | 1 | 1 |
| `chiseled_deepslate` | Chiseled Deepslate | 1 | 1 |
| `chiseled_stone_bricks` | Chiseled Stone Bricks | 1 | 1 |
| `coarse_dirt` | Coarse Dirt | 1 | 1 |
| `cobbled_deepslate` | Cobbled Deepslate | 1 | 1 |
| `cobbled_deepslate_slab` | Cobbled Deepslate Slab | 1 | 1 |
| `cobbled_deepslate_stairs` | Cobbled Deepslate Stairs | 1 | 1 |
| `cobbled_deepslate_wall` | Cobbled Deepslate Wall | 1 | 1 |
| `cobblestone` | Cobblestone | 1 | 1 |
| `cobblestone_slab` | Cobblestone Slab | 1 | 1 |
| `cobblestone_stairs` | Cobblestone Stairs | 1 | 1 |
| `cobblestone_wall` | Cobblestone Wall | 1 | 1 |
| `copper_nugget` | Copper Nugget | 1 | 1 |
| `copper_torch` | Copper Torch | 1 | 1 |
| `cracked_deepslate_bricks` | Cracked Deepslate Bricks | 1 | 1 |
| `cracked_deepslate_tiles` | Cracked Deepslate Tiles | 1 | 1 |
| `cracked_stone_bricks` | Cracked Stone Bricks | 1 | 1 |
| `crimson_button` | Crimson Button | 1 | 1 |
| `crimson_planks` | Crimson Planks | 1 | 1 |
| `crimson_slab` | Crimson Slab | 1 | 1 |
| `crimson_stairs` | Crimson Stairs | 1 | 1 |
| `cut_red_sandstone_slab` | Cut Red Sandstone Slab | 1 | 1 |
| `cut_sandstone_slab` | Cut Sandstone Slab | 1 | 1 |
| `cyan_stained_glass_pane` | Cyan Stained Glass Pane | 1 | 1 |
| `dark_oak_button` | Dark Oak Button | 1 | 1 |
| `dark_oak_leaves` | Dark Oak Leaves | 1 | 1 |
| `dark_oak_planks` | Dark Oak Planks | 1 | 1 |
| `dark_oak_slab` | Dark Oak Slab | 1 | 1 |
| `dark_oak_stairs` | Dark Oak Stairs | 1 | 1 |
| `dead_bush` | Dead Bush | 15 | **1** |
| `deepslate` | Deepslate | 1 | 1 |
| `deepslate_brick_slab` | Deepslate Brick Slab | 1 | 1 |
| `deepslate_brick_stairs` | Deepslate Brick Stairs | 1 | 1 |
| `deepslate_brick_wall` | Deepslate Brick Wall | 1 | 1 |
| `deepslate_bricks` | Deepslate Bricks | 1 | 1 |
| `deepslate_tile_slab` | Deepslate Tile Slab | 1 | 1 |
| `deepslate_tile_stairs` | Deepslate Tile Stairs | 1 | 1 |
| `deepslate_tile_wall` | Deepslate Tile Wall | 1 | 1 |
| `deepslate_tiles` | Deepslate Tiles | 1 | 1 |
| `diorite_slab` | Diorite Slab | 1 | 1 |
| `dirt` | Dirt | 1 | 1 |
| `dried_kelp` | Dried Kelp | 1 | 1 |
| `egg` | Egg | 1 | 1 |
| `end_stone_brick_slab` | End Stone Brick Slab | 1 | 1 |
| `fern` | Fern | 15 | **1** |
| `flowering_azalea_leaves` | Flowering Azalea Leaves | 1 | 1 |
| `glass_pane` | Glass Pane | 1 | 1 |
| `gold_nugget` | Gold Nugget | 1 | 1 |
| `granite_slab` | Granite Slab | 1 | 1 |
| `gray_stained_glass_pane` | Gray Stained Glass Pane | 1 | 1 |
| `green_stained_glass_pane` | Green Stained Glass Pane | 1 | 1 |
| `iron_nugget` | Iron Nugget | 1 | 1 |
| `jungle_button` | Jungle Button | 1 | 1 |
| `jungle_leaves` | Jungle Leaves | 1 | 1 |
| `jungle_planks` | Jungle Planks | 1 | 1 |
| `jungle_slab` | Jungle Slab | 1 | 1 |
| `jungle_stairs` | Jungle Stairs | 1 | 1 |
| `kelp` | Kelp | 1 | 1 |
| `large_fern` | Large Fern | 15 | **1** |
| `light_blue_stained_glass_pane` | Light Blue Stained Glass Pane | 1 | 1 |
| `light_gray_dye` | Light Gray Dye | 1 | 1 |
| `light_gray_stained_glass_pane` | Light Gray Stained Glass Pane | 1 | 1 |
| `lime_dye` | Lime Dye | 1 | 1 |
| `lime_stained_glass_pane` | Lime Stained Glass Pane | 1 | 1 |
| `magenta_stained_glass_pane` | Magenta Stained Glass Pane | 1 | 1 |
| `mangrove_button` | Mangrove Button | 1 | 1 |
| `mangrove_leaves` | Mangrove Leaves | 1 | 1 |
| `mangrove_planks` | Mangrove Planks | 1 | 1 |
| `mangrove_slab` | Mangrove Slab | 1 | 1 |
| `mangrove_stairs` | Mangrove Stairs | 1 | 1 |
| `melon_seeds` | Melon Seeds | 1 | 1 |
| `melon_slice` | Melon Slice | 1 | 1 |
| `moss_block` | Moss Block | 1 | 1 |
| `mossy_cobblestone_slab` | Mossy Cobblestone Slab | 1 | 1 |
| `mossy_stone_brick_slab` | Mossy Stone Brick Slab | 1 | 1 |
| `mud_brick_slab` | Mud Brick Slab | 1 | 1 |
| `nether_brick` | Nether Brick | 1 | 1 |
| `nether_brick_slab` | Nether Brick Slab | 1 | 1 |
| `netherrack` | Netherrack | 1 | 1 |
| `oak_button` | Oak Button | 1 | 1 |
| `oak_leaves` | Oak Leaves | 1 | 1 |
| `oak_planks` | Oak Planks | 1 | 1 |
| `oak_slab` | Oak Slab | 1 | 1 |
| `oak_stairs` | Oak Stairs | 1 | 1 |
| `orange_poplar_leaves` | Orange Poplar Leaves | 1 | 1 |
| `orange_stained_glass_pane` | Orange Stained Glass Pane | 1 | 1 |
| `pale_oak_leaves` | Pale Oak Leaves | 1 | 1 |
| `pale_oak_slab` | Pale Oak Slab | 1 | 1 |
| `pink_dye` | Pink Dye | 1 | 1 |
| `pink_stained_glass_pane` | Pink Stained Glass Pane | 1 | 1 |
| `poisonous_potato` | Poisonous Potato | 1 | 1 |
| `polished_andesite` | Polished Andesite | 1 | 1 |
| `polished_andesite_slab` | Polished Andesite Slab | 1 | 1 |
| `polished_andesite_stairs` | Polished Andesite Stairs | 1 | 1 |
| `polished_blackstone_brick_slab` | Polished Blackstone Brick Slab | 1 | 1 |
| `polished_blackstone_slab` | Polished Blackstone Slab | 1 | 1 |
| `polished_deepslate` | Polished Deepslate | 1 | 1 |
| `polished_deepslate_slab` | Polished Deepslate Slab | 1 | 1 |
| `polished_deepslate_stairs` | Polished Deepslate Stairs | 1 | 1 |
| `polished_deepslate_wall` | Polished Deepslate Wall | 1 | 1 |
| `polished_diorite_slab` | Polished Diorite Slab | 1 | 1 |
| `polished_granite_slab` | Polished Granite Slab | 1 | 1 |
| `polished_tuff_slab` | Polished Tuff Slab | 1 | 1 |
| `poplar_leaves` | Poplar Leaves | 1 | 1 |
| `poplar_slab` | Poplar Slab | 1 | 1 |
| `pumpkin_seeds` | Pumpkin Seeds | 1 | 1 |
| `purple_stained_glass_pane` | Purple Stained Glass Pane | 1 | 1 |
| `purpur_slab` | Purpur Slab | 1 | 1 |
| `red_poplar_leaves` | Red Poplar Leaves | 1 | 1 |
| `red_sandstone_slab` | Red Sandstone Slab | 1 | 1 |
| `red_stained_glass_pane` | Red Stained Glass Pane | 1 | 1 |
| `resin_brick` | Resin Brick | 1 | 1 |
| `resin_clump` | Resin Clump | 1 | 1 |
| `rotten_flesh` | Rotten Flesh | 1 | 1 |
| `sandstone_slab` | Sandstone Slab | 1 | 1 |
| `scaffolding` | Scaffolding | 1 | 1 |
| `short_grass` | Short Grass | 2 | **1** |
| `smooth_red_sandstone_slab` | Smooth Red Sandstone Slab | 1 | 1 |
| `smooth_sandstone_slab` | Smooth Sandstone Slab | 1 | 1 |
| `smooth_stone` | Smooth Stone | 1 | 1 |
| `smooth_stone_slab` | Smooth Stone Slab | 1 | 1 |
| `snowball` | Snowball | 1 | 1 |
| `soul_torch` | Soul Torch | 1 | 1 |
| `spruce_button` | Spruce Button | 1 | 1 |
| `spruce_leaves` | Spruce Leaves | 1 | 1 |
| `spruce_planks` | Spruce Planks | 1 | 1 |
| `spruce_slab` | Spruce Slab | 1 | 1 |
| `spruce_stairs` | Spruce Stairs | 1 | 1 |
| `stick` | Stick | 1 | 1 |
| `stone` | Stone | 1 | 1 |
| `stone_brick_slab` | Stone Brick Slab | 1 | 1 |
| `stone_brick_stairs` | Stone Brick Stairs | 1 | 1 |
| `stone_brick_wall` | Stone Brick Wall | 1 | 1 |
| `stone_bricks` | Stone Bricks | 1 | 1 |
| `stone_button` | Stone Button | 1 | 1 |
| `stone_slab` | Stone Slab | 1 | 1 |
| `stone_stairs` | Stone Stairs | 1 | 1 |
| `tall_grass` | Tall Grass | 2 | **1** |
| `torch` | Torch | 1 | 1 |
| `tuff_brick_slab` | Tuff Brick Slab | 1 | 1 |
| `tuff_slab` | Tuff Slab | 1 | 1 |
| `warped_button` | Warped Button | 1 | 1 |
| `warped_planks` | Warped Planks | 1 | 1 |
| `warped_slab` | Warped Slab | 1 | 1 |
| `warped_stairs` | Warped Stairs | 1 | 1 |
| `wheat` | Wheat Crops | 1 | 1 |
| `wheat_seeds` | Wheat Seeds | 1 | 1 |
| `white_dye` | White Dye | 1 | 1 |
| `white_stained_glass_pane` | White Stained Glass Pane | 1 | 1 |
| `yellow_poplar_leaves` | Yellow Poplar Leaves | 1 | 1 |
| `yellow_stained_glass_pane` | Yellow Stained Glass Pane | 1 | 1 |


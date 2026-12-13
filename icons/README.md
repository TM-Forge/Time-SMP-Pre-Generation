# In-game UI icons

ไอคอนปุ่มที่ใช้ใน GUI ของม็อด (Custom UI Item Buttons) รวมไว้ที่นี่ที่เดียว

## เปลี่ยนไอคอน

1. วางไฟล์ PNG ใหม่ทับชื่อเดิมในโฟลเดอร์นี้ เช่น `button_help.png`
2. build ใหม่ — งาน `buildResourcePack` จะเอาไฟล์จากที่นี่ไปประกอบเป็น resource pack

ค่าเริ่มต้น: **16×16 px**, พื้นหลังโปร่งใส, ชื่อไฟล์ต้องตรงกับ
`assets/minecraft/items/button_*.json` (อย่าเปลี่ยนชื่อไฟล์)

## ไฟล์อะไรอยู่ไหน

| ไฟล์ | ใช้ทำอะไร |
|---|---|
| `button_*.png` | เท็กซ์เจอร์ที่เกมใช้จริง (build ใช้ไฟล์เหล่านี้) |
| `svg/*.svg` | ไฟล์ต้นฉบับสำหรับแก้ลายเส้น — build **ไม่** เรนเดอร์ SVG อัตโนมัติ ต้อง export เป็น PNG เอง |

## build ทำอะไร

`buildResourcePack` (ใน `build.gradle`) จะ:

1. แตก `src/main/resources/resourcepack.zip` (เทมเพลต: ฟอนต์, models, items, overlay)
2. แทนที่ PNG ใน `assets/minecraft/textures/item/` และ
   `overlay_1_20_5/assets/minecraft/textures/item/` ด้วยไฟล์จากโฟลเดอร์นี้
3. สร้าง `build/resourcepack/resourcepack.zip`

CI อัปโหลดไฟล์ที่สร้างเป็นรีลีส `latest` → เซิร์ฟเวอร์ส่งให้ไคลเอนต์ผ่าน
`resourcePackUrl` ใน `timesmp.properties`

> หมายเหตุ: อย่าแก้ PNG ใน `resourcepack.zip` โดยตรง เพราะจะถูกทับด้วยไฟล์ในโฟลเดอร์นี้ตอน build
# SmartAim (Fabric 1.21.11)

Sadece **elinde kılıç varken** uyanan, bağlama duyarlı aim modu. İstemci tarafı (client-only) mod.

## Ne yapar?
- Elinde kılıç yokken (ağ, TNT, blok, yemek, nakarat meyvesi...) **hiç dokunmaz**.
- Bir şey yerken / sağ tık basılıyken / menü açıkken kapalıdır.
- Kılıcı alınca en uygun oyuncuya anında kilitlenir. Hedefi **sticky** tutar, rakip hit-stun'dayken (kombo) kilidi bırakmaz.
- Ağda sıkışmış, canı az olan, yakın hedefe öncelik verir.
- Rakibin hareketini önceden tahmin eder (lead).
- **Köşe sıkıştırma:** Knockback / sprint knockback rakibi SENİN yaw yönünde savurur. Mod, hitbox içinde
  rakibin arkasındaki duvara/köşeye doğru savuracak ve yine de isabet edecek noktayı seçer.
- Sen mouse'u oynattığın an yumuşakça çekilir, seni asla kısıtlamaz.

## Tuşlar (Kontroller > SmartAim)
- `R` : SmartAim aç/kapat
- `G` : köşe sıkıştırma aimini aç/kapat

## Ayarlar
İlk açılışta `.minecraft/config/smartaim.properties` oluşur:
`speed` (30 çok hızlı, 200+ anlık snap), `range`, `reach`, `fov`, `weapons` (sword,axe,mace,spear,stick), `friends` (isimler), `comboHoldTicks`...

## Derleme (GitHub)
1. Bu klasörün İÇİNDEKİ her şeyi (`.github` klasörü dahil) GitHub reposuna "Upload files" ile yükle.
2. **Actions** sekmesi -> son çalışma -> **Artifacts** -> `SmartAim-jar` indir.
3. Zip içindeki `smartaim-1.0.0.jar` dosyasını `.minecraft/mods` klasörüne at (Fabric API gerekli).

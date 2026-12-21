# Lydia Live 11.0

Android 8 ve sonrası için hazırlanan telefon ve Google TV sürümü `lydia/11` dalında. Önceki Android sürümü v10.6 etiketinde kalır. Sunucudaki rehber ve kanal verileri main dalından güncellenmeye devam eder.

- **Canlı** ekranı devam eden maçları gösterir. İlk skor verisi gelir gelmez liste açılır. Yayıncılar yüklenirken görünüm güncellenir.
- **Takvim** OddAlerts üzerinde gelecek 24 saat içinde başlama saati bulunan etkinlikleri cihaz saatinde gösterir.
- **Kanallar** ekranında ülke ve kanal adıyla arama yapılabilir. Arama en fazla 12 satıra indiğinde video ölçümü başlar.
- **Rehber** etiketi için eşleşen bir medya adresi yoktur. **Dene** seçeneğinde kaynak vardır ancak çözünürlük ön kontrolde doğrulanmamıştır. Oynatıcı görüntüyü ve sesi ancak en az 1080p video algıladığında açar. Maç başlamadan gösterilen yayıncılar değişebilir.
- **•••** menüsünden bir kişisel M3U dosyası seçilebilir. Kanal adının yanı sıra doğru ülke bilgisi gerekir. Örnek satır biçimi `#EXTINF:-1 tvg-id="Example.tr",Example`. Sonraki satır sağlayıcının kişisel kullanımınıza açtığı HLS adresidir. Özel erişim bilgisi isteyen veya korumalı yayınlar desteklenmez.
- Yayıncı adı ve ülkesi kanal eşleştirmesi için kullanılır. Birbiriyle çakışan maçlarda aynı bağlantı otomatik atanmaz. Bir rehber veya çözünürlük ölçümü video içeriğinin o anda doğru karşılaşmayı gösterdiğini garanti etmez.

## Geliştirme

`bash tests/run.sh` veri ve ad eşleştirme testlerini, `gradle -p mobile testDebugUnitTest` yeni Android test grubunu çalıştırır. Eski arayüzün testleri yalnızca 10.6 için tutulmuştur. Derleme komutu `bash build.sh`. İmzalama anahtarını depoya koymayın.

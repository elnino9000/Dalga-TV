# Lydia Live • Canlı TV

Telefon ve Google TV için Android 8 ve üzeri gerekir.

- **Canlı TV** uygulamanın tek ekranıdır. Üstteki [Spor Ekranı](https://www.sporekrani.com/), [OddAlerts](https://www.oddalerts.com/tv-guide) ve [Live Soccer TV](https://www.livesoccertv.com/) düğmeleri ilgili siteyi açar. Tarayıcı bulunmazsa adres ekranda görünür. Kanal veya ülke adına göre arama yapabilirsiniz.
- Ana ekran ve arama sonuçları yalnızca en az bir 1080p veya üzeri yayını doğrulanmış kanalları gösterir. Diğer yayıncılar arşivde kalır ve taranmaya devam eder. Kanala dokunduğunuzda tüm doğrulanmış bağlantılar kalite sırasıyla açılır. Aynı sunucunun ek adresleri yedek olarak görünür. Ön ölçüm başarısız olduğunda 1080p veya üstü bildiren uygun akışlar için **Oynatıcıyla ölç** seçeneği sunulur. Oynatıcı görüntüyü doğrulayana kadar ekran ve ses kapalı kalır.
- **Kaynaklar** oynatma sırasında bağlantı seçimini açar. **Sığdır** görüntünün tümünü gösterir. **Doldur** ekranı kaplamak için kenarları kırpabilir.
- Her bağlantı için son 24 saatte kontrol edilen ve sorun görülen saat dilimleri cihazda tutulur. Tek bir başarısız ölçüm bile saati sorunlu işaretler. Uygulama kapalıyken ölçüm yapılmaz. Bu gösterge kesintisiz yayın garantisi vermez.
- **Kanal arşivi** bölgesi belirlenmiş yayıncıları maç bitse bile saklar. Kanal adı ve bölge cihazda tutulur. Geçici yayın adresleri arşive yazılmaz. Uygulamayı kaldırmak veya verilerini temizlemek arşivi silebilir. Telefon ve TV arşivleri bağımsızdır.
- **Tarama** diğer kanalları da kademeli denetler. Her açılışta ve elle yenilemede rehberler ve dizinler yeniden istenir. beIN Sports 1 TR doğrulandığında ilk sırada görünür. Ardından devam eden maçların kanalları ve diğer yayıncılar taranır. Bir dizin yanıt vermezse kısa süreli önbellekteki adresler de yeniden ölçülür.
- **••• → M3U listesi ekle** ile birden fazla kişisel liste seçilebilir. Örnek satır `#EXTINF:-1 tvg-id="Example.tr",Example`. Alt satıra sağlayıcının erişime açtığı HLS adresi gelir. **Tarama durumu** eşleşen ve doğrulanan kanal sayılarını gösterir.
- Rehberde bir kanalın yer alması izleme erişimi sağlamaz. Video örneği bağlantı ve çözünürlük hakkında bilgi verir. Maç içeriği, kesintisiz oynatma ve her bölgede erişim garanti edilemez.

## Otomatik yenileme

Üstteki üç bağlantıdan birini açtığınızda mevcut tarama rehber ziyaretiniz boyunca sürer. Bildirimden veya tarayıcının geri tuşuyla listeye dönebilirsiniz. Kanal kartındaki yeşil ışık doğrulanmış yayını belirtir. Geçerliliğini yitiren adresler listeden düşebilir.

Lydia Live içinden doğrudan ana ekrana dönmek, başka bir uygulamaya geçmek, ekranı kapatmak, küçük pencereye geçmek veya Lydia Live’ı son uygulamalardan kaldırmak taramayı durdurur. Tarayıcıdan başka bir uygulamaya geçildiğini Android Lydia Live’a bildirmez. Bu durumda rehber taraması siz dönene veya ekranı kapatana kadar sürebilir. Android işlemi sonlandırırsa bir sonraki açılışta yeni tarama başlar.

Uygulama ön plandayken liste taraması tamamlandıktan yaklaşık 35 saniye sonra yeni tur başlar. Her turda ana kaynaklara ek olarak en fazla beş adres dizini sırayla okunur. Tamamlanan turun ardından sıradaki dizinin konumu cihazda saklanır. Ana dizinler önbellekten yararlanır. Oynatma sırasında tur aralığı 90 saniyeye çıkar ve görüntü kontrolü izlenen kanalın yedeklerine odaklanır. Video başarısız olursa önce mevcut seçenekler denenir. Seçenekler tükenirse uygulama dizinleri yeniler ve en fazla 45 saniye yeni bir kaynak bekler.

Arşivdeki kanal ve platform adları erişim veya yayın kalitesi garantisi vermez. Kaynak ölçümü video yüksekliğini kontrol eder. Bu ölçüm tek başına tarama biçimini veya maç içeriğini doğrulamaz.

## Geliştirme

`bash tests/run.sh` veri ve ad eşleştirme testlerini, `gradle -p mobile testDebugUnitTest` yeni Android test grubunu çalıştırır. Eski arayüzün testleri yalnızca 10.6 için tutulmuştur. Derleme komutu `bash build.sh`. İmzalama anahtarını depoya koymayın.

Kanal adları ve ülke kimlikleri için [iptv-org](https://iptv-org.github.io/api/) verilerinden derlenen dizini güncellemek üzere proje kökünde `python3 tools/stations.py` çalıştırın. Dizin akış adresleri içermez.

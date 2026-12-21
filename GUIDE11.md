# Lydia Live 11.1

Telefon ve Google TV için Android 8 ve üzeri gerekir.

- **Rehber** devam eden maçları listeler. Maça dokununca yayıncılar ülke bilgileriyle görünür. Birbiriyle çakışan iki maçta aynı adres otomatik olarak iki maça atanmaz.
- **Takvim** gelecek 24 saat içindeki karşılaşmaları cihazın saat diliminde gösterir.
- **Canlı TV → Yayıncılar** güncel rehberdeki yayıncıları ve arşivde doğrulanan kanalları gösterir. Yalnızca en az 1080p ölçülen seçeneklerde oynatma simgesi görünür. Ölçüm sürerken dokunursanız doğrulama tamamlandığında kanal açılır. Dokunarak en yüksek çözünürlükteki kaynağı açın. Diğer kaynaklar için kanalın üzerine uzun basın. Eşit çözünürlükte tahmini bit hızı yüksek olan kaynak önceliklidir. Aynı medya sunucusunun alternatif adresleri tek seçenek olarak sayılır.
- **Canlı TV → Arşiv** bölgesi belirlenmiş yayıncıları maç bitse bile saklar. Kanal adı ve bölge cihazda tutulur. Geçici yayın adresleri arşive yazılmaz. Uygulamayı kaldırmak veya verilerini temizlemek arşivi silebilir. Telefon ve TV arşivleri bağımsızdır.
- **Canlı TV → Tüm TV** diğer kanalları da kademeli denetler. Her açılışta ve elle yenilemede rehberler ve dizinler yeniden istenir. İlk sırada beIN Sports 1 TR bulunur. Ardından devam eden maçların kanalları ve diğer yayıncılar taranır. Bir dizin yanıt vermezse kısa süreli önbellekteki adresler de yeniden ölçülür.
- **••• → M3U listesi ekle** ile birden fazla kişisel liste seçilebilir. Örnek satır `#EXTINF:-1 tvg-id="Example.tr",Example`. Alt satıra sağlayıcının erişime açtığı HLS adresi gelir. **Rehber durumu** eşleşen ve doğrulanan kanal sayılarını gösterir.
- Rehberde bir kanalın yer alması izleme erişimi sağlamaz. Video örneği bağlantı ve çözünürlük hakkında bilgi verir. Maç içeriği, kesintisiz oynatma ve her bölgede erişim garanti edilemez.

## Otomatik yenileme

Uygulama ön plandayken liste taraması tamamlandıktan yaklaşık 35 saniye sonra yeni tur başlar. Her turda ana kaynaklara ek olarak en fazla beş adres dizini sırayla okunur. Ana dizinler önbellekten yararlanır. Oynatma sırasında tur aralığı 90 saniyeye çıkar ve görüntü kontrolü izlenen kanalın yedeklerine odaklanır. Video başarısız olursa önce mevcut seçenekler denenir. Seçenekler tükenirse uygulama dizinleri yeniler ve en fazla 45 saniye yeni bir kaynak bekler.

Arşivdeki kanal ve platform adları erişim veya yayın kalitesi garantisi vermez. Kaynak ölçümü video yüksekliğini kontrol eder. Bu ölçüm tek başına tarama biçimini veya maç içeriğini doğrulamaz.

## Geliştirme

`bash tests/run.sh` veri ve ad eşleştirme testlerini, `gradle -p mobile testDebugUnitTest` yeni Android test grubunu çalıştırır. Eski arayüzün testleri yalnızca 10.6 için tutulmuştur. Derleme komutu `bash build.sh`. İmzalama anahtarını depoya koymayın.

## 11.1 • Canlı kanal sırası

Canlı ekranı maç seçmeden etkin rehber kanallarını tarar. En az 1080p görüntü örneği alınan kanallar üstte tek dokunuşla açılır. Aynı kanal iki maçta listeleniyorsa o maçlara kesin yayın olarak atanmaz. Kanalın kendisi üst sıradan açılabilir. Ölçüm ülkeye, bağlantıya ve zamana göre değişir. Ayrıntı ekranındaki Dene ve Rehber satırları ölçülmüş yayın sayısına girmez.

Kanal adları ve ülke kimlikleri için [iptv-org](https://iptv-org.github.io/api/) verilerinden derlenen dizini güncellemek üzere proje kökünde `python3 tools/stations.py` çalıştırın. Dizin akış adresleri içermez.

# Lydia Live • Canlı Maçlar, Spor Uluslararası ve TR ULUSAL

Telefon ve Google TV için Android 8 ve üzeri gerekir.

- **Canlı Maçlar** sekmesinde en az bir doğrulanmış 1080p veya üzeri kanal bulunan karşılaşmalar görünür. Maça dokunun veya kumandada OK tuşuna basın. Alternatifleri görmek için basılı tutun. Arama alanı takım, lig, kanal ve ülkeyi arar. Türkiye kanalları önceliklidir. Her grupta yüksek çözünürlük önce gelir. Ülke bilgisi ses dilini garanti etmez.
- Maç sekmesi açıkken canlı durum yaklaşık dakikada bir yenilenir. OddAlerts, LiveScore, Flashscore, Footlive ve Lydia yayın raporu kullanılır. Bölgesel rehberlerin mevcut verileriyle eşleştirme yapılır. Bir kanal iki maçta birden görünüyorsa çakışma çözülene kadar o kanal kullanılmaz. Aynı adres ayrı maçlara verilmez.
- **EPG** etiketi program saatinin ve iki takım adının eşleştiğini gösterir. [iptv-org/database](https://github.com/iptv-org/database) ve [iptv-org/epg](https://github.com/iptv-org/epg) verilerinden üretilen ülkeye özel kanal eşleştirmeleri kullanılır. Türkiye ve Birleşik Krallık programları [EPGShare](https://epgshare01.online/) XMLTV dosyalarından alınır. **••• → XMLTV rehberi seç** ile iptv-org/epg tarafından üretilen UTF-8 `guide.xml` veya `guide.xml.gz` dosyasını da kullanabilirsiniz. Desteklenen dosya boyutu 40 MB. Otomatik program listelerinin yenileme aralığı 30 dakikadır. Rehber eksikse mevcut maç–kanal eşleştirmeleri kullanılır. Program bilgisi video içeriğini doğrulamaz.
- **StreamVault’ta aç** seçeneği doğrulanmış HLS adresini onayınızla kurulu [StreamVault-IPTV](https://github.com/Davidona/StreamVault-IPTV) uygulamasına gönderir. Güncel uyumlu sürüm gerektirir. StreamVault adresi tek yayın penceresine doldurabilir. Otomatik kaynak geçişi Lydia oynatıcısına aittir.
- **Spor Uluslararası** açılış sekmesidir. Futbol yayınlayan yabancı kanallar gösterilir. Aynı öncelikteki kanallar ülkeye göre gruplanır. **TR ULUSAL** tüm Türkiye kanallarını içerir. TRT kanalları, A Spor, HT Spor ve beIN Sports 1 TR yalnızca bu sekmede görünür. Numaralar her menüde ve arama sonucunda 01’den başlar. Üstteki [Spor Ekranı](https://www.sporekrani.com/), [OddAlerts](https://www.oddalerts.com/tv-guide) ve [Live Soccer TV](https://www.livesoccertv.com/) düğmeleri ilgili siteyi açar. Tarayıcı bulunmazsa adres ekranda görünür. Kanal veya ülke adına göre arama yapabilirsiniz.
- **Spor Uluslararası** sırasıyla rehberde canlı maçla eşleşen kanalları, 90 dakika içinde maç başlayacak kanalları, futbola ayrılmış yayınları ve diğer futbol yayıncılarını gösterir. Karma spor kanalları futbol yayıncısı olarak tanınıyorsa veya futbol rehberinde maçla eşleşiyorsa listelenir. Başka bir spora ayrılmış kanallar gizlenir.
- Spor Uluslararası sekmesinin maç önceliği açılışta okunan rehbere dayanır ve 15 dakika öncelik sağlar. Uygulama, program saatlerini ekrandayken dakikada bir yeniden değerlendirir. Rehber, ekranda o an hangi görüntünün olduğunu doğrulamaz. Canlı Maçlar sekmesi kendi rehberini bağımsız olarak yeniler.
- TR ULUSAL sıralamasında beIN Sports 1 TR sabit ilk sıradadır. Sonrasında [TİAK Kasım 2026 aylık raporu](https://tiak.com.tr/tablolar#aylik-tablolar) tüm kişiler, tüm gün izlenme payı kullanılır. Koza TV verisi 4–30 Kasım günlerini kapsar. Eşit paylarda ve rapor dışında kalan kanallarda katalog sırası korunur. Sıralama bu sürümle gelir.
- Sekmelerin altındaki arama satırına kanal veya ülke yazdıkça liste daralır. Metni silmek tüm sonuçları geri getirir. Arama sırasında tarama aynı şekilde devam eder.
- Bir kanal ilk kez 1080p veya üzeri bir yayın doğrulandığında listeye eklenir. Son bağlantı koparsa kart oturum boyunca **Tekrar dene** etiketiyle kalır. Diğer yayıncılar arşivde kalır ve taranmaya devam eder. Kanala dokunduğunuzda tüm doğrulanmış bağlantılar kalite sırasıyla açılır. Aynı sunucunun ek adresleri yedek olarak görünür. Ön ölçüm başarısız olduğunda 1080p veya üstü bildiren uygun akışlar için **Oynatıcıyla ölç** seçeneği sunulur. Oynatıcı görüntüyü doğrulayana kadar ekran ve ses kapalı kalır.
- Kanal açıldığında kalan adresler de ölçülür. Kaynak kesilirse oynatıcı önce denenmemiş sunucuları, ardından aynı sunucudaki diğer doğrulanmış adresleri dener. Katalogdan sonradan gelen aynı kanal ve ülkeye ait yedekler de değerlendirilir. Yeni kaynak bekleme süresi 45 saniyedir.
- Media3 ExoPlayer üzerinde **■** veya kumandanın durdurma tuşu sesi ve görüntüyü kapatıp listeye döner. Duraklatma tuşu oynatıcıyı açık tutar.
- Uygulama futbol rehberinde eşleşen kanalları ülke sürümüyle hatırlar. Geçmişte doğrulanan bağlantılara eşit kalite koşulunda öncelik verir ve görüntüyü her yeni taramada tekrar ölçer. Ayarlar → Tarama durumu ekranında açık sekmedeki adresli, doğrulanan ve futbol filtresine takılan kanal sayıları görünür.
- Tarama, 84 katalog kaydını kapsar. Kanal kimliği bulunmadığında spor kategorisi veya kanal adı ve varsa ülke bilgisi kullanılır. Aynı adresteki kopyalar aynı kanal için bir kez tutulur. Katalog sayısı, açılabilen kanal sayısını belirtmez.
- Rehber yayıncıları için kanal adı, tvg-name, tvg-id ve ülke bilgisi karşılaştırılır. Birden çok ülkeye ait bir ad için bölge belirlenemiyorsa yayın Uluslararası grubunda değerlendirilir. Platform adının bulunması tek başına izleme erişimi sağlamaz.
- beIN SPORTS 1 TR için en az 1080p ve 25 fps ölçülen beş adrese kadar ayrı satırlar görünür. Farklı sunucular önce gelir. Aynı sunucudaki ek adresler yedek olarak işaretlenir. Satıra basılı tutarak tüm doğrulanan bağlantıları görebilirsiniz. Katalogdaki kare hızı yalnızca tarama sırasını etkiler. Kare hızı ölçülemeyen 1080p yayınlar kaynak seçiminde korunur. Katalog kontrolü, yayın listesi ile görüntü farklı sunuculardaysa ilgili adresin ölçülen dağıtım sunucusunu kaydeder. Bazı sunucular görüntüyü şifresiz HTTP ile iletir.
- beIN SPORTS 1 TR için ek aday listesi de taranır. Gelen yeni adresler oynatma sürerken kontrol edilir. Bağlantı kesilirse önce farklı bir sunucuda doğrulanmış 1080p ve üzeri seçenekler, ardından aynı sunucudaki diğer adresler denenir. Birden fazla adresin çalışması veya kesintisiz geçiş garanti edilemez.
- **Kaynaklar** oynatma sırasında bağlantı seçimini açar. **Sığdır** görüntünün tümünü gösterir. **Doldur** ekranı kaplamak için kenarları kırpabilir.
- Her bağlantı için son 24 saatte kontrol edilen ve sorun görülen saat dilimleri cihazda tutulur. Tek bir başarısız ölçüm bile saati sorunlu işaretler. Uygulama kapalıyken ölçüm yapılmaz. Bu gösterge kesintisiz yayın garantisi vermez.
- **Kanal arşivi** bölgesi belirlenmiş yayıncıları maç bitse bile saklar. Kanal adı ve bölge cihazda tutulur. Geçici yayın adresleri arşive yazılmaz. Uygulamayı kaldırmak veya verilerini temizlemek arşivi silebilir. Telefon ve TV arşivleri bağımsızdır.
- Genel tarama, beIN kontrolleri ve seçilen diğer kanalların ölçümleri ayrı kuyruklarda yürür. Yeni kanal ararken on tarama yerinden biri, tek sunucusu doğrulanmış bir kanala farklı sunucu bulmak için kullanılabilir. Kataloglar tamamlanma sırasıyla işlenir. Tarama önceliği açık sekmedeki henüz doğrulanmamış kanallardadır. Her turda kanal başına en yüksek kalite ipucuna sahip bir adres denenir. Diğer bağlantılar sonraki turlarda kontrol edilir. Arama kutusu tarama sırasını değiştirmez.
- Kanal sayısının yanında seçili sekmede kontrolü biten ve bilinen toplam adres sayısı görünür. Kataloglar geldikçe toplam artabilir. Yedek taraması ve diğer sekmenin taraması ayrı belirtilir. Katalog indirmeleri için 16 saniye, genel kanal ölçümlerinin ilk denemesi için 15 saniye, yeniden deneme için 30 saniye ayrılır. Bunlar tek bir isteğin işlem süreleridir. Sonraki kalite seçeneği zaman aşımına uğrarsa doğrulanan en yüksek görüntü korunur.
- **Tarama** uygulama açıldığında başlar. beIN Sports 1 TR doğrulandığında TR ULUSAL sekmesinde ilk sırada görünür. Yeni bir tam tarama için uygulamayı tamamen kapatıp tekrar açın.
- **••• → M3U listesi ekle** ile birden fazla kişisel liste seçilebilir. Örnek satır `#EXTINF:-1 tvg-id="Example.tr",Example`. Alt satıra sağlayıcının erişime açtığı HLS adresi gelir. **Tarama durumu** eşleşen ve doğrulanan kanal sayılarını gösterir.
- Rehberde bir kanalın yer alması izleme erişimi sağlamaz. Video örneği bağlantı ve çözünürlük hakkında bilgi verir. Maç içeriği, kesintisiz oynatma ve her bölgede erişim garanti edilemez.

## Oturum boyunca tarama

Üstteki üç bağlantıdan birini açtığınızda mevcut tarama rehber ziyaretiniz boyunca sürer. Bildirimden veya tarayıcının geri tuşuyla listeye dönebilirsiniz. Kanal kartındaki yeşil ışık doğrulanmış yayını belirtir. Geçerliliğini yitiren adresler listeden düşebilir.

Lydia Live içinden doğrudan ana ekrana dönmek, başka bir uygulamaya geçmek, ekranı kapatmak, küçük pencereye geçmek veya Lydia Live’ı son uygulamalardan kaldırmak taramayı durdurur. Tarayıcıdan başka bir uygulamaya geçildiğini Android Lydia Live’a bildirmez. Bu durumda rehber taraması siz dönene veya ekranı kapatana kadar sürebilir. Android işlemi sonlandırırsa bir sonraki açılışta yeni tarama başlar.

Ana dizinlerden sonra ek dizinler en çok altı eşzamanlı istekle birer kez işlenir. Menü değiştirmek veya oynatıcıyı kapatmak yeni bir tam tarama başlatmaz. Maç sekmesinden başlatılan yayın kesilirse aynı kanaldaki yedeklerden sonra güncel rehberdeki aynı maça ait diğer doğrulanmış kanallar denenir. Kişisel listeleri değiştirmek kaynakları yeniden yükler.

Arşivdeki kanal ve platform adları erişim veya yayın kalitesi garantisi vermez. Kaynak ölçümü video yüksekliğini kontrol eder. Bu ölçüm tek başına tarama biçimini veya maç içeriğini doğrulamaz.

Ülke bayrağı kanalın yayın bölgesini gösterir. Uluslararası yayınlarda veya bölge belirtilmediğinde dünya simgesi kullanılır. Ek Türk kanal kimlikleri iptv-org kanal ve yayın bölgesi verilerinden seçilmiştir. `assets/tr_national.json` kanal kimliğini ve görünen adı saklar. Yayın bağlantıları bu dosyada tutulmaz.

## Geliştirme

`bash tests/run.sh` veri ve ad eşleştirme testlerini, `gradle -p mobile testDebugUnitTest` yeni Android test grubunu çalıştırır. Eski arayüzün testleri yalnızca 10.6 için tutulmuştur. Derleme komutu `bash build.sh`. İmzalama anahtarını depoya koymayın.

Kanal adları ve ülke kimlikleri için [iptv-org](https://iptv-org.github.io/api/) verilerinden derlenen dizini güncellemek üzere proje kökünde `python3 tools/stations.py` çalıştırın. Dizin akış adresleri içermez.

Ek kanal adları için iptv-org API’den alınmış `channels.json` ve `guides.json` dosyalarının bulunduğu dizinle `python3 tools/guide_aliases.py DİZİN` çalıştırın. Aynı ülkede birden fazla kimliğe karşılık gelen adlar kullanılmaz.

## 11.19 ölçüm ve tanılama

- Rehber ve skor yanıtları hazır oldukları sırayla işlenir. Türkiye ve Birleşik Krallık XMLTV güncellemeleri ayrı ayrı listeye yansır. Türkiye rehberindeki numarasız Beinsports.tr kaydı ancak yayıncının birinci kanal logosuyla eşleştirilir.
- Liste açıkken uygun HLS adayları sırayla ve sessiz olarak Media3 ile en fazla 10 saniye ölçülür. Bu ek kontrol veri tüketir. Canlı akışta 1080p ve üzeri bir görüntü karesi alınırsa aday listeye girebilir. İzleme başlayınca veya uygulama arka plana geçince ek oynatıcı kapanır.
- Üç dakika önce doğrulanmış adresler yeniden kontrol edilebilir. İzleme sırasında yalnızca yedekler taranır. İlk geçici ağ hatasından sonra beş saniye beklenir. Adres süresi dolduğunda veya erişim reddedildiğinde bu tolerans uygulanmaz.
- Uyumlu akışlarda otomatik kalite seçimi 1080p ve üzeri katmanlarla çalışır. İki saniye ve üzeri yeniden arabelleğe alma sonrasında canlı konuma dönülür. Tekrarlı konum değişiklikleri arasında en az 12 saniye vardır.
- **Tarama durumu** bölümünde rehberlerin yanıtları, ikinci ölçüm sayıları ve oynatma istatistikleri bulunur. Liste farkları RecyclerView ile arka planda hesaplanır. Cihaz testinde kanal listesini açıp `bash tools/measure_ui.sh` çalıştırarak kumanda geçişlerinde kare sürelerini karşılaştırabilirsiniz. LeakCanary yalnızca hata ayıklama sürümünde, WireMock ise testlerde kullanılır.

## 12.0

Canlı DASH yayınları için Media3 manifest okuyucusu kullanılır. Çözünürlük bildirimi ikinci ölçümü sıralar. Kare ölçülmeden DASH adresi doğrulanmaz. İkinci kontrol uygun cihazlarda iki adrese kadar genişler. Kotalı ağda, düşük bellekte veya güç tasarrufunda tek kontrol yapılır. İzlemeye geçildiğinde kontrol oynatıcıları kapatılır.

**Tarama durumu → Adres denetimi** o anki katalogda kalan adresleri URL göstermeden kanal ve sıra numarasıyla listeler. Katalog okunurken elenen geçersiz satırlar burada görünmez. Arayüz gecikmesi sayacı, öndeyken ana iş parçacığında en az 500 ms geç çalışan saniyelik denetimleri sayar. Rapor cihazdan gönderilmez.

### Tekrarlanabilir testler

- Test ortamında `python3 -m pip install -r tools/quality-requirements.txt` ve `python3 -m tools.quality_audit` komutlarıyla RapidFuzz bölgesel isim çakışmalarını ve m3u8 ile FFmpeg kalite geçişini kontrol edin. Yakın isimler otomatik birleştirilmez.
- Docker ve FFmpeg bulunan bir Linux makinede `bash tools/test_delivery.sh` yerel MediaMTX yayınında Toxiproxy üzerinden kopma, yedek ve geri gelme durumlarını ölçer. Bağlantı noktaları yalnızca yerel makineye açılır.
- Android cihazda yüklü uygulama için `maestro test tests/maestro-lydia.yaml` sekmeler ile aramayı sınar. Canlı yayın hakları veya TV donanım performansı bu senaryoda ölçülmez.

## 12.1 · TR ULUSAL

25 ulusal kanalın kartı yayın aranırken de listede kalır. Doğrulanmış bir bağlantı varsa çözünürlük ve oynatma seçeneği görünür. Diğer durumlarda **Yayıncı ↗** veya **S Sport Plus ↗** etiketi görünür. Bu seçenekler yalnızca kullanıcı seçince yayıncının sayfasına veya uygulamasına geçer. S Sport Plus abonelik gerektirebilir. Yeşil işaret ve doğrulanan kanal sayısı yalnızca en az 1080p ölçülen bağlantılara aittir.

Son alınan ulusal katalog yeni veriler gelene kadar taramayı başlatabilir. Önceki çözünürlük bilgisi doğrulama yerine geçmez. Birbirine karşılık gelen dört yayıncı sunucu çifti HTTPS üzerinden ayrı ayrı kontrol edilir.

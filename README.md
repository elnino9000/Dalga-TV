# Lydia Live 8.0

8.0 sürümünde her maçın takım adları, kaynakların verdiği kısaltmalar ve farklı alfabelerdeki yazımlar birlikte karşılaştırılır. İki taraf da kontrol edilir. Birden çok maç aynı güvenle eşleşirse kaynak otomatik bağlanmaz. Yeni adlar öğrenildiğinde önceki rehberler yeniden değerlendirilir. Takım sözlüğü oluşturulmaz. Kaynakların belirttiği UTC farkları ve bölgesel yaz saati kuralları dikkate alınır. Saatin iki kez yaşandığı günlerde her iki olasılık da kontrol edilir.

7.9.3 sürümünde UHD kanal adları bölge ve kalite bilgisi korunarak eşleştirilir. Sunucu örnek karelerde takım kısaltmalarını ve saha görüntüsünü arar. Kaynak menüsündeki etiketler örnek alındığı anı gösterir. Yakın çekim ve reklam aralarında teyit alınamayabilir. Saha görüntüsü tek başına takım kimliğini doğrulamaz.

7.9.1 sürümünde otomatik En yüksek modunda 1080p altındaki maçlarda ortak katalog ve maç sayfası 30 saniyede bir kontrol edilir. Düşük çözünürlükte ölçülen alternatifler yeniden denenir.

7.9 sürümünde aynı yayın adresi için katalog ve cihaz ölçümlerinin en yükseği kaynak listesinde korunur. Oynatıcının kalite düğmesi o anda gösterilen videonun çözünürlüğünü belirtir. En yüksek modunda seçili video grubunda cihazın desteklediği çözünürlük, kare hızı ve bit hızı sırasıyla değerlendirilir.

7.8 sürümünde maç taraması yüksek çözünürlüklere öncelik verir. Kalitesi bilinmeyen kaynaklar 720p öncesinde kontrol edilir. Eski ölçümler yalnızca tarama sırasını belirler. Otomatik En yüksek modunda izlenen maç için video örneklerinin denetimi sürer.

7.7 sürümünde maç tarayıcısı ilk başarılı video örneğinden sonra daha yüksek çözünürlükleri de ölçer. Uygulama en fazla sekiz, sunucu en fazla on farklı kalite seçeneğini süre sınırı içinde dener. Otomatik kalite yükseltmesinde denenen adresler ayrı izlenir. Tarama günlüğünde ölçülemeyen oynatıcılar aşamaya göre sayılır.

7.6 sürümünde ortak yayın kataloğu skor satırlarına bağımsız bağlanır. Kaynakların tamamı geçici olarak yanıt vermezse son başarılı maç listesi 90 saniyeye kadar korunur. IPTV-org bölgesel dizinindeki ek adresler, yayın rehberi eşleşmesi ve video örneğinde en az 1080p ölçümü gerektirir. Bir maçta 1080p bulunamazsa mevcut daha düşük çözünürlüklü seçenekler korunur.

Telefon ve TV’de görünür yayın oynarken veya yüklenirken ekran açık kalır. Duraklatınca normal uyku ayarları geçerlidir. TV’de Ana Ekran tuşu yayını kapatır. Telefonda küçük pencere ve arka plan sesi kullanılabilir.

Android TV 11 ve üstünde Listeler → Otomatik FPS uyumu varsayılan olarak açıktır. Oynatıcı kararlı kare hızını Android’e bildirir. Android 12 ve üstünde sistem izin veriyorsa geçiş sırasında ekran kısa süre kararabilir. Uyumsuz ekranlarda cihaz kendi modunda kalabilir. TV kaynakları aynı çözünürlükteyse ölçülen kare hızı daha yüksek adres önce denenir.
6.6 sürümünde Android uygulama simgesi ve Google TV görseli ortalanmış LYDIA LIVE logosunu kullanır.

6.5 sürümünde Canlı Maçlar ve TV Kanalları aynı koyu temayı kullanır. Maç satırına dokununca en yüksek doğrulanmış kalite açılır. Kalite etiketine dokunarak veya kumandada sağ tuşa basarak kaynakları görebilirsiniz. Anton yazı tipi ve SIL Açık Yazı Tipi Lisansı assets dizinindedir.

## Maç ve kanal eşleştirme

6.2 sürümünde maç listeleri açıkken maça özel kaynaklar yaklaşık 30 saniyede bir yenilenir. Bağlantıdaki exp, expires veya expiry Unix zamanı geçmişse aday atlanır. Oturum gerektiren veya bölge kısıtlı kaynakların açılması garanti edilmez. HTTP oynatma desteğine ek olarak uygun HTTP HLS adresleri hızlı örnekleme aşamasına da girer. Alt yayınlar ve medya parçaları bu kontrolde aynı protokol, sunucu ve port üzerinde olmalıdır. Kişisel bağlantı başlıkları gerektiren kaynaklar doğrudan Media3 ile sınanır.

Kanal numarası ve ülke ayrı değerlendirilir. Örneğin beIN 1 TR ile beIN Sports 1 Türkiye aynı kanala karşılık gelir. Bir maçın takım adları tek başına bu kanala atanması için yeterli değildir. Yayın akışıyla eşleşen seçeneklerde de canlı görüntü ve kalite kontrolü gerekir. Takım sözlüğü yüklenemezse canlı verideki adlar, kısaltmalar ve yazım normalizasyonu kullanılmaya devam eder.

## Telefon ve TV

Oynatıcıya dokununca sağ üstte küçük pencere ve uygun cihazlarda Google Cast simgesi görünür. Desteklenen telefonlarda ana ekrana dönünce küçük pencere otomatik açılır. Listeler menüsünden otomatik geçiş kapatılabilir. Arka plan kontrolleri için aynı menüde bildirim ayarları bulunur. Medya oturumu bildirimleri Android 13 bildirim izninden muaftır.

Cast için iki cihazı aynı Wi-Fi ağına bağlayın. Oynatıcıdaki Cast simgesinden TV’yi seçin. Doğrudan gönderim başarısız olursa uygulama telefon üzerinden aktarımı dener. Bağlantı sonrasında kalite menüsünden “Telefon üzerinden aktar” seçilebilir. Bu özellik aynı yerel ağda özel IPv4 adresi olan bir alıcı gerektirir. Telefon açık ve bağlı kalmalıdır. Telefon alıcıya şifresiz yerel HTTP ile gönderir. Yalnızca seçilen alıcının IP adresinden oturuma özel bağlantılar kabul edilir. Korumalı içerikler, cihaz kısıtlamaları ve ağ yalıtımı aktarımı engelleyebilir.

Kişisel M3U ve kanal JSON dosyalarında HTTP ve HTTPS adresleri desteklenir. Şifresiz HTTP trafiği okunabilir ve değiştirilebilir. Güvenilir listeleri kullanın. Kişisel M3U için EXTHTTP, EXTVLCOPT, Kodi stream_headers ve dikey çizgiyle eklenen User-Agent, Referer ve Origin bilgileri okunur. Kişisel çerez ve yetkilendirme başlıkları içe aktarılmaz. Kişisel kaynaklar cihazda tutulur.

Ayarlar ve yedek dosyalar GitHub Raw ve jsDelivr üzerinden HTTPS ile alınır. Android uygulaması GitHub REST API çağrısı yapmaz. Sunucu görevlerinin ayrı kotaları vardır. Önceki katalog ve kısa süreli maç önbelleği korunur. Sabit takım sözlüğü kullanılmaz. Canlı maçtaki alternatif takım isimleri o maç için birleştirilir. Karşılaştırma takım ve yaş kategorisini dikkate alır. Geçerli yeni lig yolları canlı veriden alınarak arşive eklenir. Önceki lig kapsamı korunur.

## Kullanım

Android 8 ve üzeri için canlı spor ve TV oynatıcısı. Maç kartına dokununca Media3 oynatıcısı açılır. Telefonda kaynak sayısına dokunarak veya karta uzun basarak alternatif seçebilirsiniz. Harici tarayıcı ve P2P yönlendirmeleri kapalıdır.

## Sabit spor yayınları

TV Kanalları başında beIN Sports 1 TR seçenekleri 1’den başlayarak numaralandırılır. Diğer kanallar genel izleyici ilgisine göre sıralanır. (7/24) sürekli kanal olarak listelenen akışları, (Maç yayını) etkinlik sırasında kullanılabilecek adresleri belirtir. Kesintisiz erişim garantisi yoktur. GitHub events.json dosyasında aynı tvSource, çözünürlük ve yayın türünü taşıyan adresler birleştirilir. Full HD 1080p ve 4K UHD 2160p farklı satırlarda gösterilir. Önce aynı satırdaki yedekler denenir. Ayrı yayın sunucuları aynı sağlayıcıyı paylaşabilir. Kişisel HTTPS listelerinde “beIN Sports 1 TR” adıyla eklenen adresler alan adına göre gruplanır.

### Otomatik beIN Sports 1 TR kontrolü

5.8 sürümünde tools/bein_sources.json ile 66 ek katalog ve 10 ek aday düzenli taramaya katılır. İki yeni 1080p/50 fps adayını cihaz events.json üzerinden de kontrol eder. Her turda sabit ve yakın zamanda başarılı kaynakların yanında en fazla 64 değişken adres sunucular arasında sırayla denenir. Aynı çözünürlükte ortak medya parçası bulunan adresler son başarılı taramada gruplanır. Farklı örnekler bağımsız sağlayıcı garantisi vermez.

Katalog keşfi her 6 saatte bir GitHub üzerindeki herkese açık M3U ve M3U8 dosyalarını arar. Kod araması kullanılamadığında depo araması devam eder. Her turda en fazla 100 yeni dosya ve mevcut dinamik kataloglar incelenir. Yeni bir beIN Sports 1 TR aday adresi veren dosyalar tools/bein_dynamic.json içinde saklanır. Değerler Unix başlangıcından itibaren geçen gün sayısıdır. Yedi gün katkı sağlamayan dinamik kataloglar elenir. En çok 120 ek katalog tutulur. Sabit 99 katalog korunur. Yeni adresler normal yayın denetimine girer. Katalog eklenmesi izlenebilir kanal sayısının artacağını garanti etmez. Bu güncelleme Lydia Live 5.8 ile yeni APK gerektirmeden çalışır.

GitHub Actions her 15 dakikada çalışacak şekilde zamanlanır. GitHub yoğunluğuna göre gecikebilir. tools/bein.py, events.json adaylarını ve açık kataloglardaki Türkiye etiketli tam kanal eşleşmelerini inceler. Kaynaklar iki farklı medya parçası, ses izi ve en az 1920×1080 görüntü ile kontrol edilir. bein.json yalnızca genel adayları ve ölçümleri taşır. Kişisel listeler cihazda kalır. Kanal adı ve ülke eşleşmesi yayındaki görüntünün kimliğini garanti etmez.

TV Kanalları açık ve oynatıcı durmuşken cihaz adayları sessizce sırayla oynatır. Yeni satırlar görüntü ilerledikten ve ses biçimi algılandıktan sonra görünür. Yayın açılınca kontrol durur. Başarılı adresler yaklaşık 15 dakika sonra, geçici hatalar en az bir dakika sonra tekrar denenir. Üç başarısız kontrolün ardından adres menüden çıkar. Düşük çözünürlük hemen çıkarılır. Aday havuzu korunur ve düzelen yayın geri gelir. Cihazda altı saatten eski sonuçlar gösterilmez. En fazla 15 satır görünür. Kontroller mobil veri harcar.

## Oynatma ve arka plan

Telefonda ana ekrana dönünce ses devam eder. Bildirimden duraklatın, devam ettirin veya durdurun. Son uygulamalar ekranından kaldırınca oynatma sona erer. Arka planda yayın veri tüketmeye devam eder.

Oynatma başlayınca yoğun yayın taraması durur, maç ekranında skor takibi devam eder. Dengeli mod maçlarda ve sabit spor kanallarında yayın penceresinin sonundan 12 saniye geriyi hedefler. Oynatma yeniden hazır olduğunda 15 saniyeyi aşan gecikme için ileri sarılır. Yayıncının kendi gecikmesi bu hesaba dahil değildir. Aynı kaynağın tekrar takılması durumunda kullanılabilir diğer kaynaklar denenir. Kesilen ağ geri geldiğinde yayın yeniden açılır. Desteklenen tek kaliteli fMP4 yayınlarında sıradaki iki parça belleğe alınır. Otomatik seçimde 45 saniye içinde iki takılmada yedek varsa denenir. Sorunlu adres iki dakika boyunca yedekler arasında son sıraya alınır. Sabit spor kanallarının kalite sınırı korunur.

Listeler menüsünde M3U ekle seçeneği farklı listeleri birleştirir. Aynı adresin son kaydı korunur. Birleşik dosya en fazla 5 MB olabilir.

## Yayın kontrolü

Canlı Maçlar açıkken liste 45 saniyede bir güncellenir. LiveScore, Flashscore, Footlive ve SoccerStats247 eşzamanlı taranır. İki takım adı ve varsa başlama saati karşılaştırılarak eşleşen kayıtlar tek kartta birleştirilir. Telefon ve Google TV ortak live.json kataloğunda son 25 dakika içinde kontrol edilen medya kaynaklarını ve cihazın ayrıca doğruladığı yayınları birlikte kullanır. Kaynak listesinde ortak sonuçlar “Katalog” olarak işaretlenir. Cihazlar kişisel bağlantılarını paylaşmaz. Telefon varsayılan olarak yalnızca yayını olan maçları gösterir. Google TV’de Listeler → Canlı Maçlar → Otomatik seçiliyken hiç yayın doğrulanmadıysa maçlar yayın durumuyla görünür. İlk yayın doğrulandığında yalnızca doğrulanmış maçlar gösterilir. Tüm canlı maçlar seçeneği listeyi sürekli açık tutar. Katalog eşleştirme ve yayın sıralama işleri arka planda yürütülür. Yayın durumu kartta güncellenir. Daha önce elle yapılmış filtre seçimleri korunur. Doğrulanmış yayınlar çözünürlüğe göre sıralanır. 720p dahil düşük çözünürlükler de kullanılabilir. Video kontrolü sahada doğru takımların olduğunu ya da bağlantının kesintisiz süreceğini garanti etmez.

## Maç ve yayın eşleştirme

Yedi canlı etkinlik listesi cihazda ayrı olarak taranır. İki takım adı ve varsa başlangıç saati, canlı olduğu teyit edilen karşılaşmayla karşılaştırılır. WIB saatleri Jakarta saat diliminden dönüştürülür. Geçici adresler yalnızca bellekte tutulur. Birden fazla maça işaret eden bağlantılar elenir. Sağlayıcının erişimi reddettiği kaynaklar o taramada yeniden denenmez. Yeni listeler sonraki yenilemede çekilir. Ek kontroller mobil veri kullanımını artırabilir.

Canlı maçlar için XMLTV program başlıkları, alt başlıklar ve iki takımın adları karşılaştırılır. Program maçtan en fazla 45 dakika önce başlayabilir. Tek bir canlı eşleşme varsa yayın bitimine kadar kanal kimliği M3U içindeki tvg-id ile de eşleştirilir. Önceden içe aktarılan M3U dosyaları kimlik içermediğinden bu özellik için dosyayı yeniden seçmek gerekir. Kataloglar otomatik güncellenir.

Gerçek çözünürlük ölçümleri sonraki bağlantıların kontrol sırasını belirler. Aynı sunucudaki uyarlanabilir HLS katmanları için önce yüksek çözünürlüklü video örneklenir. Ses parçalarını korumak için oynatıcı ana listeyi kullanır.

Aynı bölgedeki farklı yazımlar karşılaştırılır. Bilinen başlama saatleri arasında 10 dakikadan fazla fark varsa veya iki farklı etkinlik kimliği varsa kayıtlar ayrı tutulur. Aynı maça ait kanal bilgileri ve bağlantılar birleştirilir. Yeni kaynaklar oynatma sırasında da taranır. Otomatik oynatmada yayın kesilirse sonradan doğrulanmış alternatifler de denenir.

## Hızlı tarama

Kişisel listelerdeki kanal adlarında TR, FHD, 1080p ve kare hızı gibi ekler eşleştirme sırasında ayıklanır. Doğrudan HTTPS HLS bağlantılarında aynı anda üç örnek kontrol edilir. Çözünürlüğü bu yolla saptanamayan kaynaklar ve uyarlanabilir yayınlar Media3 tarafından ayrıca kontrol edilir. Liste boşken maç tespiti ile görüntü doğrulama aşamaları ayrı gösterilir. Eşzamanlı kontroller mobil veri kullanımını artırabilir.

Kataloglar ayrı bir iş kuyruğunda indirilir. Spor arşivinin ve maç dizinlerinin ilk sonuçları diğer yanıtlar beklenmeden işlenir. Sunucu dizini yalnızca canlı tespit edilen maçlara yayın adayı ekler. LIVE rozetinin noktası sistem animasyonları açıksa yavaşça yanıp söner.

Canlı etkinlikler bölgesel rehberlerle eşzamanlı taranır. Sunucunun 25 dakikadan eski bağlantıları, cihazın aynı etkinlik numarasını canlı bulması halinde de yeniden denenebilir. Bu durumda eski kanal listeleri aktarılmaz. Üç saatten eski veriler kullanılmaz. HLS paket kontrolü yalnızca canlı video verisinin ulaştığını gösterir. Cihazın bütün yayını kesintisiz oynatacağını garanti etmez.

## Canlı Maçlar

Yayın rehberi kapsamı maç listesinden bağımsızdır. Türkiye’de Süper Lig ve 1., 2., 3. Lig, İngiltere, İspanya, Almanya, İtalya, Fransa, Hollanda, Portekiz, Belçika, Arjantin, Brezilya ve Rusya’da en üst iki lig, bu 12 ülkenin ulusal kupaları, lig kupaları ve süper kupaları ile UEFA Şampiyonlar Ligi, Avrupa Ligi ve Konferans Ligi taranır. Türkiye maçlarından sonra Şampiyonlar Ligi önceliklidir. Hem cihaz hem sunucu ortak dizinlerden gelen sonuçları maç sayfasını ve yayınları sorgulamadan önce süzer. Yurt dışındaki yayıncılar da bu maçlarla eşleştirilebilir.

Altı bağlantı paralel denenebilir. Önceki taramada 1080p veya üzeri ölçülen seçenekler yeniden kontrol edilir. Her yenilemede video kontrolü tekrarlanır. Çözünürlük ve dil eşitse bilinen yüksek kare hızı, ardından yüksek bit hızı tercih edilir. Tek katmanlı HLS yayınlarında yaklaşık bit hızı, medya parçasının boyutu ve süresi biliniyorsa bu değerlerden hesaplanır. Media3 ilk karedeki görüntü boyutunu bildirir. Oynatma bağlantıya göre değişebilir.

## TCL Google TV

İmzalı APK dosyasını USB bellek veya dosya aktarımıyla TV’ye kopyalayın. TV’de dosya yöneticisinden açın. Gerekirse sadece bu dosya yöneticisine kurulum izni verin ve kurulumdan sonra kapatın. Uygulamalar menüsünde Lydia Live simgesini seçin. Kumandada OK maçı tam ekran başlatır. Sağ ok kaynak seçer, oynatırken Menü kaynakları açar. Yön tuşları oynatıcı kontrollerini gösterir. Geri listeye döner. Uygulama Dalga TV ile aynı paket adını ve imzayı kullanır.

## Maç kalitesi

32 kanal kataloğu, 7 maç listesi ve bölgesel rehberler taranır. events.json ek yayınları maç kimliği veya kanal ve ülke üzerinden eşleştirir. Kartta video örneğinden veya Media3 ile alınan kareden ölçülen çözünürlük gösterilir. 7.5 sürümünde En yüksek modu varsayılandır. Media3 desteklenen en yüksek bit hızını seçer ve 1080p üzerindeki seçeneklere öncelik verir. Otomatik açılan maçlarda ilk görüntüden 10 saniye sonra ve ardından 75 saniyede bir uygulama ön plandayken ortak katalog yeniden kontrol edilir. Daha yüksek çözünürlüklü bir seçenek bulunursa en az 1080p olması koşuluyla denenir. Elle seçilen kaynak otomatik olarak değiştirilmez. Oynatıcıdaki çözünürlük düğmesinden Dengeli seçilirse kalite bağlantıya uyarlanır. Sadece düşük kaliteli yayın bulunan maçlar da izlenebilir. TV kanallarındaki kalite ayarı maçları etkilemez. Yüksek kalite ve arka plandaki video kontrolleri veri kullanımını artırabilir. Bazı spor yayınları yalnızca HTTP üzerinden sunulur. Bu trafik şifrelenmez ve değiştirilebilir. Android yayınlar için HTTP kullanımına izin verir. Kaynak çalışmazsa sıradaki seçenek denenir.

## Kanal listesi

Uygulama her açılışta ana daldaki [channels.json](channels.json) dosyasını alır ve geçerli son kopyayı cihazda tutar. İlk bağlantı başarısız olursa iptv-org Türkiye listesini dener. Listeler menüsünden JSON veya kendi HTTPS M3U listenizi yükleyebilirsiniz. GitHub güncellemesi bir sonraki başarılı açılışta yerel kanal listesini yeniler. Kişisel M3U ayrı tutulur.

Her satırda name, category, page ve öncelik sırasıyla en çok dört HTTPS adresi içeren urls bulunur. order alanı menü sırasını belirler. heights her adres için ölçülen video çözünürlüğünü tutar. 0 değeri doğrulanamayan kaynakları gösterir. TV ekranında yalnızca 720p ve üzerindeki ölçülmüş kaynaklar yüksekten düşüğe denenir. International kategorisi sadece maç eşleştirmesinde kullanılır. reachable son taramada geçerli medya parçası alınabilen ilk adreslerin sayısıdır. Aynı CDN'in farklı kalite adresleri bağımsız yedek sağlamaz. ExoPlayer otomatik modda bağlantıya göre kalite seçer. Sabit kaliteli akışlarda yalnızca kaynağın çözünürlüğü bulunur.

## Ortak Full HD maç kataloğu

Dünya spor yayınları iş akışı yaklaşık 10 dakikada bir çalışacak şekilde zamanlanır. GitHub çalışmaları geciktirebilir. Sunucu [incelenmiş adresleri](tools/football_hd.m3u) [IPTV-org dizininde](https://iptv-org.github.io/api/streams.json) aynı kanal ve sunucuya ait alternatiflerle tamamlar. Kaynak araştırmasında [TDTChannels](https://www.tdtchannels.com/lists/tv.m3u), [Kodinerds](https://github.com/jnk22/kodinerds-iptv) ve TRT canlı yayın sayfası da kullanıldı. [Sportschau](https://www.sportschau.de/streams) için güncel, bölge engeli işaretlenmemiş futbol video kayıtlarında iki takım eşleştirilir. Radyo, özet ve gelecek tarihli kayıtlar alınmaz.

Yeni havuzdaki bir bağlantı ancak canlı maçla eşleşir ve ffprobe HLS video örneğinde en az 1080 satır ölçerse ortak listeye girer. Aynı URL iki maça atanırsa ikisinden de elenir. Bir kanalın ölçüm anındaki kalitesi, yayın hakkı veya maçı Türkiye’den kesintisiz izleyebilme garantisi vermez. Kişisel erişim kodu veya cihaz kimliği toplanmaz. Önceki kaynakların ve TV kanallarının kalite ayarları korunur.

## Yayın keşfi

LiveScore, Footlive, LiveTV futbol dizinleri, Live Soccer TV lig ve maç sayfaları, Spor Ekranı ile açık M3U dizinleri kullanılır. Etkinlik numaraları yalnızca kendi sağlayıcısı içinde karşılaştırılır. Türk maçları ve diğer ülkeler ayrı başlıklarda gösterilir. Oynatıcı bulunamayan canlı maçlar Yayın Aranıyor altında kalır. Bir kanalın erişilebilir olması o an doğru karşılaşmayı verdiğini garanti etmez. Özel erişim, çerez, DRM veya abonelik gerektiren akışlar otomatik olarak açılamayabilir.

## Kontrol ve dağıtım

- Python 3 ile `python3 tools/check.py` üç saatte bir UTC saatinin 17. dakikasında çalışacak şekilde tanımlıdır. GitHub zamanlaması gecikebilir. Kontrol, HLS listeleri ve medya parçalarını okur. Eksik kaynakta tanımlanmış yayın sayfasındaki açık bağlantıları, katalogları ve kalıcı HLS varyantlarını dener. Oturum bağlantılarını depolamaz. Adres bulamazsa son kayıtları korur. Otomasyon kanal kataloğundaki HLS içindir.
- `bash tests/run.sh` çevrimdışı örneklerle ayrıştırma ve onarımı test eder. İlk derlemede bağımlılıklar için internet gerekir.
- JDK 17, Gradle 8.11.1, Python 3, Android SDK 35 ve Build Tools 35.0.0 ile ANDROID_HOME ayarlandıktan sonra `bash build.sh` komutunu çalıştırın. R8 küçültmesi ve APK bileşen kontrolü otomatik çalışır. Android arayüz testi için `gradle -p mobile testDebugUnitTest` kullanın.
- Android APK iş akışı ana dalda derleme yapar. v8.0 etiketi veya manuel çalıştırma ile imzalama ve yayımlama adımları devreye girer. DALGA_STORE_BASE64 ve DALGA_STORE_PASSWORD GitHub Actions sırları yoksa yalnızca imzasız derleme çıktısı oluşur. Yayımlama adımı mevcut Dalga TV sertifikasının SHA-256 değerini denetler. Anahtarı veya parolayı Git'e koymayın.
- GitHub dağıtımı için contents write izni gerekir. Uygulamanın ağ, bildirim ve arka plan medya izinleri AndroidManifest.xml içindedir.

Android bağımlılıkları mobile/build.gradle içindedir. Sunucu ölçüm araçları tools/deps.py ve deps.sha256 kullanır. jsoup lisansı assets/jsoup-license.txt içindedir.

Türk maçları önce gösterilir. Erişilebilir maç kaynaklarında önce yüksek çözünürlük, eşitlikte Türkçe veya Türkiye kaynağı ve ardından yüksek bit hızı tercih edilir. H.264 içeren MPEG-TS örneklerinde çözünürlük SPS verisinden okunur. Desteklenen maç kaynaklarının HLS adresi oynatma anında cihazda okunur. Geçici medya adresleri depoya yazılmaz. events.json belirli maç ve bağlantı kimlikleri için düzeltmeleri tutar. Lig tahminleri maçın otomatik oynatma sırasına girmez. Sunucuda yapılan medya testi yayın içeriğini veya bölgesel erişimi doğrulamaz. Aynı akış birden fazla karşılaşmaya atanmışsa doğrulananlar arasına alınmaz.

## Canlı maç teyidi

LiveScore yanıt vermezse veya boş dönerse sırayla Flashscore, Footlive ve SoccerStats247 denenir. Başarısız kaynakların isimleri gösterilir. Geçerli boş sonuç, tüm kaynakların hata vermesi ve bağlantı olmaması ayrı durumlar olarak gösterilir. Yayın rehberleri listeye maç ekleyemez. Cihazda HLS medya örneği veya Media3 ilk karesi kontrol edilir.

Başlama zamanları UTC olarak karşılaştırılır. Saat bilgisi olan iki karşılaşma arasında en fazla 10 dakika fark kabul edilir. Tek harf hatasında diğer takım eşleşmeli, ayrıca zaman veya ülke desteği olmalıdır. Ters takım sırası yalnızca iki takım da eşleştiğinde kullanılabilir.

## Her yenilemede arama

Yenile düğmesi skor ve yayın taramasını tekrar başlatır. Yayın dizinleri 10 saniyede bir, tam yayın taraması 90 saniyede bir çalışır. Mevcut maç kartlarında skor ve yayın durumu yerinde güncellenir. Kart açıldığında en yüksek ölçülen çözünürlük tercih edilir. Otomatik taramalar mobil veri kullanır.

7.1 sürümünde ilk 10 dakikadaki maçlara tarama önceliği verilir. Cihaz aynı anda beş doğrudan HLS bağlantısını kontrol edebilir. Son doğrulama 60 saniyeden sonra tekrarlanır. Yenileme sırasında devam eden maçın doğrulanmış kaydı bellekte en fazla 120 saniye tutulur. Biten maçlar ve süresi dolan adresler elenir. Android günlüklerinde LydiaScan etiketiyle tarama sırasında her 20 saniyede bir toplu sayılar yazılır. Bu kayıtlara kanal adresleri veya takım adları eklenmez.

## Lig sayfaları ve TV programları

Uygulama genel takvimde görünmeyen canlı karşılaşmalar için ülke ve lig bağlantılarını da izler. Sunucu her taramada EPGShare01 üzerindeki 56 XMLTV listesinin o anda devam eden programlarını karşılaştırır. Programdan yayın eklenmesi için canlı karşılaşmanın iki takımı ve başlama saati eşleşmelidir. TV programları tek başına maç başlatmaz. Abonelik sayfası veya yayıncı logosu video olarak kabul edilmez.

## Canlı maç listesi

Telefonun taramasına ek olarak GitHub Actions her 10 dakikada bir seçilen liglerin canlı maç listesini oluşturmak üzere zamanlanır. Çalıştırma gecikebilir. 25 dakikadan eski ve üç saatten yeni kayıtlar yalnızca ayrı bir canlı kaynaktan iki takım ve başlama saati doğrulandığında kullanılır. Aynı maçın farklı ülkelerde görünen kanal bilgileri ortak etkinlik kimliği veya başlama saati ile iki takım eşleştiğinde birleştirilir.


[Kaynak ayarları](assets/sources.json) bağlantıları değiştiğinde APK güncellemeden düzenlenebilir. Ek rehberler İspanya, Meksika, Kolombiya, Şili, Peru, Danimarka, İsveç, Norveç, Arjantin, Uruguay, Paraguay, Ekvador, Venezuela, Bolivya, Kosta Rika, Almanya, Portekiz, İrlanda, ABD ve Birleşik Krallık için kanal eşleştirmesini destekler. Bunlar ülke filtresi oluşturmaz. Yalnızca maç eşleşmesi olan kanallar gösterilir. Bir yayıncı adı tek başına oynatma seçeneği oluşturmaz.

[Arşiv](sports.m3u) kaynak dizinlerinden toplanan sabit biçimli HTTPS adreslerini son görülmelerinden sonra yedi gün saklar. Araç sorgu parametreli bağlantıları kaydetmez. Son kayıt tarihi UTC gün başlangıcıdır. Arşivdeki her kanalın erişilebilirliği garanti edilmez. Katalog ve arşiv üç saatte bir çalışacak şekilde zamanlanır. GitHub Actions yoğunluğu nedeniyle zamanlama değişebilir.

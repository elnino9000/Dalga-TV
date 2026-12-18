# Dalga TV 2.4

Android 8 ve üzeri için canlı futbol ve TV oynatıcısı. Maç kartına dokununca Media3 oynatıcısı açılır. Üç noktadan alternatif kaynak seçilebilir. Harici tarayıcı ve P2P yönlendirmeleri kapalıdır.

## Maç kalitesi

events.json içindeki sports bölümü ölçülen Full HD seçeneklerini içerir. Uygulama bu kaynakları maç kimliği veya Türkiye yayın programına göre eşleştirir. Kartta görünen değer kaynağın ölçülen çözünürlüğüdür. Oynatıcı açılınca çözülen görüntünün gerçek boyutunu gösterir. Önceden kaydedilen kalite tercihi korunur. Maçlarda varsayılan ayar en yüksek kalitedir ve mobil veri tüketimini artırabilir. İki HEVC akışı yalnızca HTTP üzerinden sunulur. Bu trafik şifrelenmez ve değiştirilebilir. Android ağ ayarları yalnızca edge01.cdn.omxx.net için HTTP izni verir. Kaynak çalışmazsa sıradaki seçenek denenir.

## Kanal listesi

Uygulama her açılışta ana daldaki [channels.json](channels.json) dosyasını alır ve geçerli son kopyayı cihazda tutar. İlk bağlantı başarısız olursa iptv-org Türkiye listesini dener. Listeler menüsünden JSON veya kendi HTTPS M3U listenizi yükleyebilirsiniz. GitHub güncellemesi bir sonraki başarılı açılışta yerel kanal listesini yeniler. Kişisel M3U ayrı tutulur.

Her satırda name, category, page ve öncelik sırasıyla en çok dört HTTPS adresi içeren urls bulunur. International kategorisi sadece maç eşleştirmesinde kullanılır. reachable son taramada geçerli medya parçası alınabilen ilk adreslerin sayısıdır. Aynı CDN'in farklı kalite adresleri bağımsız yedek sağlamaz. ExoPlayer otomatik modda bağlantıya göre kalite seçer. Sabit kaliteli akışlarda yalnızca kaynağın çözünürlüğü bulunur.

## Yayın keşfi

LiveScore, LiveTV futbol dizinleri, Live Soccer TV lig ve maç sayfaları, Spor Ekranı ve Yallakora ile açık M3U dizinleri kullanılır. Etkinlik numaraları yalnızca kendi sağlayıcısı içinde karşılaştırılır. Uygulama kanal adı dışında bir bağlantısı olmayan maçları gizler. Bir kanalın erişilebilir olması o an doğru karşılaşmayı verdiğini garanti etmez. Özel erişim, çerez, DRM veya abonelik gerektiren akışlar otomatik olarak açılamayabilir.

## Kontrol ve dağıtım

- Python 3 ile `python3 tools/check.py` üç saatte bir UTC saatinin 17. dakikasında çalışacak şekilde tanımlıdır. GitHub zamanlaması gecikebilir. Kontrol, HLS listeleri ve medya parçalarını okur. Eksik kaynakta tanımlanmış yayın sayfasındaki açık bağlantıları, katalogları ve kalıcı HLS varyantlarını dener. Oturum bağlantılarını depolamaz. Adres bulamazsa son kayıtları korur. Otomasyon kanal kataloğundaki HLS içindir.
- `bash tests/run.sh` çevrimdışı örneklerle ayrıştırma ve onarımı test eder. İlk derlemede bağımlılıklar için internet gerekir.
- Derleme için JDK 17, Python 3, curl, zip, Android SDK 35 ve Build Tools 35.0.0 gerekir. ANDROID_HOME ayarlandıktan sonra `bash build.sh` komutu out/unsigned.apk üretir. Yerel imzalama için KEYSTORE dosya yolunu ve PASS ortam değişkenini güvenli ortamdan sağlayın.
- Android APK iş akışı ana dalda derleme yapar. v2.4 etiketi veya manuel çalıştırma ile imzalama ve yayımlama adımları devreye girer. DALGA_STORE_BASE64 ve DALGA_STORE_PASSWORD GitHub Actions sırları yoksa yalnızca imzasız derleme çıktısı oluşur. Yayımlama adımı mevcut Dalga TV sertifikasının SHA-256 değerini denetler. Anahtarı veya parolayı Git'e koymayın.
- İzinler, ana dala katalog güncellemesi ve Releases için contents write gerektirir. Android uygulaması yalnızca INTERNET izni ister.

Bağımlılıklar tools/deps.py ve deps.sha256 içindedir. jsoup 1.18.3 lisansı assets/jsoup-license.txt içindedir. AndroidX Media3, AndroidX ve Guava Apache License 2.0 kapsamında dağıtılır.

Türk maçları önce gösterilir. Maç rehberiyle eşleşen ve medya parçası alınan HLS bağlantıları ile kişisel liste önceliklidir. Desteklenen maç kaynaklarının HLS adresi oynatma anında cihazda okunur. Geçici medya adresleri depoya yazılmaz. events.json belirli maç ve bağlantı kimlikleri için düzeltmeleri tutar. Lig tahminleri maçın otomatik oynatma sırasına girmez. Sunucuda yapılan medya testi yayın içeriğini veya bölgesel erişimi doğrulamaz. Aynı akış birden fazla karşılaşmaya atanmışsa doğrulananlar arasına alınmaz.

## Dünya maç listesi

Telefonun taramasına ek olarak GitHub Actions her 10 dakikada bir canlı futbol listesini oluşturmak üzere zamanlanır. Çalıştırma gecikebilir. 25 dakikayı aşan listeler kullanılmaz. Aynı maçın farklı ülkelerde görünen kanal bilgileri ortak etkinlik kimliği veya başlama saati ile iki takım eşleştiğinde birleştirilir.

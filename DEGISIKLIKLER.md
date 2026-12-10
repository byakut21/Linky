# Değişiklikler (inceleme sonrası düzeltmeler)

## Derlemeyi bozan hatalar
- `WorkflowRepository.kt`: `WorkflowMode` import'u eksikti → derleme hatası. Eklendi.
- `themes.xml`: `Theme.Material3.DayNight.NoActionBar` Material Components kütüphanesi gerektiriyordu (bağımlılık yoktu) → kaynak bağlama hatası. Platform temasına çevrildi.
- `gradlew` gerçek wrapper değildi ve `gradle-wrapper.jar` yoktu. Gerçek Gradle 8.7 wrapper eklendi; CI adımı sadeleştirildi.
- Kullanılmayan Retrofit/Moshi bağımlılıkları kaldırıldı.

## Çalışma anında çökme / çalışmama
- Android 9+ `http://` (yerel ağ) trafiğini engelliyordu → LM Studio/Ollama/ComfyUI bağlantıları hiç çalışmazdı. `network_security_config.xml` eklendi.
- ComfyUI istekleri ana iş parçacığında çalışıyordu → `NetworkOnMainThreadException`. Tüm üretim `Dispatchers.IO` üzerinde.
- A1111 isteği için okuma süresi 10 sn idi → görsel bitmeden zaman aşımı. 10 dk yapıldı.
- HTTP yanıtları kapatılmıyordu (bağlantı sızıntısı); iptal HTTP isteğini durdurmuyordu. `Call.await()` ile düzeltildi.
- `allowBackup=true` + EncryptedSharedPreferences → yedekten geri yüklemede açılışta çökme riski. Yedekleme kapatıldı, bozulan şifreli ayar dosyası otomatik sıfırlanıyor.
- Base URL `/v1` ile bitiyorsa `/v1/v1/...` oluşuyordu. Normalize edildi.
- ViewModel'ler `remember {}` ile oluşturuluyordu (ekran dönünce sıfırlanma, sızıntı). `viewModel {}` kullanılıyor.

## İşlev eksikleri
- Kart içe aktarma yalnızca düz V1 JSON destekliyordu. Artık V2/V3 (`data` alanı) ve PNG kartlar (tEXt `chara`/`ccv3`) destekleniyor; `{{char}}`/`{{user}}` makroları dolduruluyor.
- Karta her tıklamada yeni sohbet açılıyor, eski sohbetlere dönülemiyordu. "Devam et" / "Yeni sohbet" eklendi; karakter silme eklendi.
- Yanıtı durdurma, son yanıtı yeniden üretme, otomatik kaydırma, sohbet başlığı, silme onayı eklendi. Sistem istemi artık sohbette görünmüyor.
- Uzun sohbetlerde bağlam taşmasın diye geçmiş ~24k karakterle sınırlandı.
- Akış hatasında boş "Karakter" mesajı kalıyordu; artık temizleniyor, kısmi yanıt korunuyor.
- ComfyUI tohumu (seed) sabitti → hep aynı görsel. Artık her üretimde rastgele (ayarda sabitlenebilir).
- Özel workflow modunda istem hiç gönderilmiyordu. `{{POSITIVE}}`, `{{NEGATIVE}}`, `{{SEED}}` yer tutucuları dolduruluyor.
- Ayarlardaki varsayılan negatif istem kullanılmıyordu; artık kullanılıyor.
- Video bekleme süresi 3 dk'dan 20 dk'ya çıkarıldı; ComfyUI hata durumu yakalanıyor.
- Sohbet silinince üretilen medya dosyaları da siliniyor; sunucudan gelen dosya uzantısı beyaz listeyle sınırlandı.

## Yetişkin içerik korumaları
- Yaş kapısı: tek tık yerine doğum yılı + onay kutusu; 18 altı reddediliyor (öz-beyan, kişisel kullanım için).
- Sistem istemine kesin kural: tüm karakterler 18+; reşit olmayanlarla cinsel içerik reddedilir.
- `SafetyGuard`: reşit olmayanı işaret eden kartlar içe aktarılmıyor; bu tür görsel/video istemleri engelleniyor; negatif isteme her zaman koruyucu terimler ekleniyor.

# v0.3 – Karakter oluşturucu
- Kart dosyası gerekmeden karakter oluşturma ekranı: 6 hazır karakter, rastgele üretim ve seçimle oluşturma
  (stil: realistik / yarı realistik / anime / realistik anime; saç rengi ve modeli, göz, ten, vücut tipi, göğüs, kalça, kıyafet, kişilik, ilişki, ek detay).
- Yaş kaydırıcısı 18–60 arası; 18 altı seçilemez. Görsel istemine her zaman "adult, N years old, mature" eklenir.
- Açıklama, senaryo ve ilk mesajı isteğe bağlı olarak LLM yazar; LLM yoksa veya çıktı güvenlik kontrolünden geçmezse hazır şablon kullanılır.
- Portre, uygulamanın görsel altyapısıyla (A1111/ComfyUI) üretilir ve kart listesinde gösterilir; "Portre üret / yenile" düğmesi.
- Sohbette üretilen görsel/videolara karakterin görünüm tarifi otomatik eklenir (görseller karaktere benzer).
- Veritabanı v2: karakterlere `avatarPath` ve `appearancePrompt` alanları (mevcut veriler korunarak geçiş).

# v0.4 – Bilgisayarsız çalışma (bulut)
- Venice.ai desteği: sohbet (OpenAI uyumlu) ve görsel üretimi (`/image/generate`, safe_mode kapalı) tek API anahtarıyla.
- Ayarlar'da "Hızlı kurulum: Venice.ai" kartı: anahtarı yapıştır, tüm alanlar dolar ve bağlantı test edilir.
- Görsel modeli listesi Venice'ten çekilir, dokunarak seçilir (varsayılan `lustify-sdxl`).
- Sunucu adresi doğrulama: `http://` otomatik eklenir, hatalı/boş adreste Türkçe uyarı ve "Ayarlar" düğmesi; bağlantı test düğmeleri.
- Video üretimi şimdilik yalnızca ComfyUI ile.

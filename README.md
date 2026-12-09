# Kurgu (Android)

Kurgu, **kişisel kullanım** için tasarlanmış tek kullanıcılı bir Android karakter sohbet uygulaması iskeletidir.

Uygulama şunları hedefler:
- SillyTavern uyumlu karakter kartlarını JSON olarak içe aktarma
- Karakter bazlı sohbet başlatma ve mesaj geçmişini cihazda saklama
- OpenAI uyumlu LLM uç noktalarıyla akışlı (streaming) sohbet
- Görsel üretimi (A1111/Forge veya ComfyUI)
- ComfyUI workflow ile kısa video üretimi ve sohbette oynatma
- İlk açılışta 18+ yaş kapısı

## Ne Yapar

- `name, description, personality, scenario, first_mes, mes_example, tags` alanlarını içeren kartları alır.
- Kart listesinden sohbete geçer.
- Sistem istemini karakter kartından türetir.
- Mesajları Room veritabanında yerel tutar.
- Sohbeti silme/yeniden adlandırma sağlar.
- LLM ayarlarını (base URL, model, API anahtarı) kullanıcıdan alır.
- API anahtarını şifreli depolama ile saklar (EncryptedSharedPreferences + Android Keystore anahtarı).
- Üretilen görsel/video dosyalarını cihazda saklar ve sohbete ek olarak gösterir.

## Ne Yapmaz

- Sunucu tarafı model barındırma kodu içermez.
- Model indirme/kurulum otomasyonu yapmaz.
- Çok kullanıcılı hesap, ödeme, abonelik, mağaza yayını içermez.
- Gömülü gizli anahtar veya sabit bir üçüncü taraf gizli servis kullanmaz.

## ComfyUI şablonları

Uygulama, `app/src/main/assets/comfy/workflows` altında iki hazır şablonla gelir:

1. **SDXL text-to-image**
   - `sdxl_txt2img.json`
   - `sdxl_txt2img.meta.json`
2. **Wan 2.1 text-to-video (kısa klip)**
   - `wan_t2v.json`
   - `wan_t2v.meta.json`

### Şablon dosyaları ne işe yarar?
- `*.json`: ComfyUI API formatında gerçek node grafiği (`node_id -> class_type + inputs`).
- `*.meta.json`: token türleri, varsayılanlar, Türkçe açıklamalar, model/donanım notları.

### Gerekli model dosyaları

#### SDXL (görsel)
- Önerilen checkpoint: `sd_xl_base_1.0.safetensors`
- Konum: `ComfyUI/models/checkpoints/`

#### Wan 2.1 (video)
- UNET: `wan2.1_t2v_1.3B_fp16.safetensors` → `ComfyUI/models/diffusion_models/`
- CLIP/T5: `umt5_xxl_fp8_e4m3fn_scaled.safetensors` → `ComfyUI/models/text_encoders/`
- VAE: `wan_2.1_vae.safetensors` → `ComfyUI/models/vae/`
- VHS_VideoCombine için VideoHelperSuite eklentisi gerekir.

### Uygulamada nasıl seçilir?
1. **Ayarlar** ekranını açın.
2. Görsel ve video için ayrı ayrı:
   - **Hazır şablon** veya
   - **Özel JSON dosyası** modunu seçin.
3. Hazır şablonda token varsayılanlarını düzenleyin (seed, steps, cfg, çözünürlük vb.).
4. Kaydedin.

### Token sistemi
- Örnek token’lar: `{{POSITIVE}}`, `{{NEGATIVE}}`, `{{SEED}}`, `{{WIDTH}}`...
- Uygulama token yerleştirirken tip kontrolü yapar:
  - `string`
  - `int`
  - `number`
- Sayısal token’lar JSON’a sayı olarak yazılır (string olarak değil).

### A1111 alternatifi
ComfyUI yerine **A1111/Forge** seçebilirsiniz. Bu durumda uygulama `/sdapi/v1/txt2img` uç noktasını kullanır.

## Kurulum

### 1) Gereksinimler
- Android Studio (JDK 17)
- Android SDK (compile/target 35)
- Minimum cihaz sürümü: Android 8.0 (API 26)

### 2) Projeyi açma
1. Depoyu klonlayın.
2. Android Studio ile klasörü açın.
3. Gradle senkronizasyonunu tamamlayın.
4. `app` modülünü debug olarak çalıştırın.

> Not: Bu depoda `gradle-wrapper.properties` vardır. Wrapper jar yoksa CI içinde `gradle/actions/setup-gradle` + `gradle wrapper` adımı ile tamamlanır.

## GitHub Actions ile APK alma

Bu projede `.github/workflows/android.yml` bulunur.

Workflow:
- JDK 17 kurar
- Gradle cache kullanır
- `./gradlew assembleDebug` çalıştırır
- `app-debug.apk` dosyasını artifact olarak yükler
- Tag push (`v*`) durumunda aynı APK'yı GitHub Release'e ekler

APK indirme:
1. GitHub’da Actions sekmesine girin.
2. İlgili çalıştırmayı açın.
3. `kurgu-debug-apk` artifact’ini indirin.

## Uç Nokta Ayarları

Uygulama içinde **Ayarlar** ekranından girilir:
- LLM Base URL (örn. `http://192.168.1.10:1234`)
- API Anahtarı (varsa)
- Model adı (örn. `qwen2.5-14b-instruct`)
- Görsel/Video backend URL (A1111/Forge veya ComfyUI)
- ComfyUI hazır şablon seçimi veya özel workflow JSON
- Varsayılan negatif istem

Desteklenen tipik uç noktalar:
- LM Studio server
- llama.cpp server
- vLLM OpenAI-compatible endpoint
- OpenRouter (uygun model/hesap ile)
- AUTOMATIC1111 / Forge
- ComfyUI

## Gizlilik Notu

- Mesaj geçmişi, karakter kartları ve üretilen medya cihazda yerel saklanır.
- Uygulama ağ çağrılarını yalnızca sizin girdiğiniz uç noktalara yapar.
- Uygulama içine gömülü gizli anahtar yoktur.

## 18+ ve Yasal Sınırlar

Bu iskelet yalnızca:
- kurgusal,
- açıkça yetişkin karakterler
ile kullanım için tasarlanmıştır.

Yasak/uygunsuz kullanım örnekleri:
- Gerçek kişilerin rızasız cinsel deepfake içeriği
- Çocuk görünümlü/teen içerik
- Yerel yasalara aykırı içerik üretimi

Kullanıcı, ilk açılıştaki yaş onayı ekranını geçmeden sohbet ekranına erişemez.

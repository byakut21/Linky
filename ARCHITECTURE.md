# Kurgu Mimari Notları

## 1. Genel Bileşenler

Tek modül: `:app`

Ana katmanlar:
- **UI (Jetpack Compose)**
  - Yaş kapısı ekranı
  - Karakter listesi ekranı
  - Sohbet ekranı (ayrı görsel/video istemi alanı dahil)
  - Sağlayıcı ayarları ekranı (hazır şablon / özel JSON seçimi)
- **Veri Katmanı (Room)**
  - `characters`
  - `chats`
  - `messages`
- **Ağ Katmanı**
  - OpenAI uyumlu LLM istemcisi (stream)
  - A1111/Forge görsel istemcisi (`/sdapi/v1/txt2img`)
  - ComfyUI iş gönderme/geçmiş yoklama istemcisi (`/prompt`, `/history/{id}`, `/view`)
- **Şablon Katmanı (WorkflowRepository + Engine)**
  - Assets altındaki workflow/meta çiftlerini yükler
  - Token tip denetimi ve yerleştirme yapar
  - Üretime gönderilebilir ComfyUI JSON'u üretir
- **Ayarlar / Güvenlik**
  - Base URL, model, backend türü: SharedPreferences
  - API anahtarı: EncryptedSharedPreferences (Android Keystore tabanlı)

## 2. Veri Modeli

### Character (SillyTavern alanları)
- `name`
- `description`
- `personality`
- `scenario`
- `first_mes`
- `mes_example`
- `tags`

### Chat
- Karaktere bağlı sohbet başlığı ve zaman bilgileri

### Message
- `role` (`SYSTEM`, `USER`, `ASSISTANT`)
- içerik metni
- ekler (görsel/video dosya yolu + mime)

### ProviderConfig (özet)
- LLM ayarları
- Görsel/video backend URL
- ComfyUI modları: `TEMPLATE` / `CUSTOM_JSON`
- Seçili şablon id’leri
- Şablon token override JSON’ları
- Varsayılan negatif istem

## 3. Veri Akışı: İstem → LLM → Akış → Room

1. Kullanıcı mesajı Compose ekranından alınır.
2. Room’a `USER` mesajı yazılır.
3. Karakter kartından türetilmiş `SYSTEM` istemi geçmişte bulunur.
4. OpenAI-uyumlu `/v1/chat/completions` çağrısı `stream=true` ile atılır.
5. SSE `data:` satırlarından delta içerikler okunur.
6. Her delta ile `ASSISTANT` mesajı Room’da güncellenir.
7. UI, Room Flow üzerinden canlı güncellemeyi gösterir.

## 4. ComfyUI Şablon Yerleştirme Akışı

1. Kullanıcı ayarlarda şablon seçer (`sdxl_txt2img`, `wan_t2v`) veya özel JSON seçer.
2. `WorkflowRepository`, `assets/comfy/workflows/*.meta.json` içindeki token tiplerini okur.
3. Üretim anında token değerleri birleştirilir:
   - meta varsayılanları
   - ayarlardaki override değerleri
   - runtime değerleri (`POSITIVE`, `NEGATIVE`)
4. `WorkflowTemplateEngine` token’ları tipine göre dönüştürür:
   - `string` → JSON string
   - `int` → JSON tam sayı
   - `number` → JSON ondalık sayı
5. Üretilen JSON `/prompt` ile ComfyUI’ye gönderilir.
6. `/history/{prompt_id}` ile çıktı yoklanır.
7. `/view` ile dosya indirilir ve yerel depoya kaydedilir.
8. Medya, sohbete ek olarak yazılır.

> Hata durumları (eksik token, tip uyuşmazlığı, geçersiz JSON) kullanıcıya Türkçe ve anlaşılır mesajla döner.

## 5. Hazır Şablonlar ve Düğüm Grafikleri

### 5.1 SDXL text-to-image (`sdxl_txt2img.json`)
Düğümler:
1. `CheckpointLoaderSimple`
2. `CLIPTextEncode` (pozitif)
3. `CLIPTextEncode` (negatif)
4. `EmptyLatentImage`
5. `KSampler` (`dpmpp_2m`, `karras`, steps/cfg/seed token)
6. `VAEDecode`
7. `SaveImage`

Tokenlar:
- `{{POSITIVE}}`, `{{NEGATIVE}}`, `{{SEED}}`, `{{WIDTH}}`, `{{HEIGHT}}`, `{{STEPS}}`, `{{CFG}}`, `{{CHECKPOINT}}`

### 5.2 Wan 2.1 text-to-video (`wan_t2v.json`)
Düğümler:
1. `UNETLoader`
2. `CLIPLoader` (`type: wan`)
3. `VAELoader`
4. `CLIPTextEncode` (pozitif)
5. `CLIPTextEncode` (negatif)
6. `EmptyHunyuanLatentVideo`
7. `KSampler` (`uni_pc`)
8. `VAEDecode`
9. `VHS_VideoCombine` (`format: video/h264-mp4`, `frame_rate` token)

Tokenlar:
- `{{POSITIVE}}`, `{{NEGATIVE}}`, `{{SEED}}`, `{{WIDTH}}`, `{{HEIGHT}}`, `{{LENGTH}}`, `{{STEPS}}`, `{{CFG}}`, `{{FPS}}`, `{{UNET}}`, `{{CLIP}}`, `{{VAE}}`

Not:
- VideoHelperSuite (VHS) yoksa `SaveWEBM` ile çıktı alınıp ffmpeg ile MP4’e çevrilebilir.

## 6. Görsel/Video Akışı

### 6.1 Görsel (A1111/Forge)
1. Prompt + negatif prompt hazırlanır.
2. `POST /sdapi/v1/txt2img` çağrılır.
3. Base64 görsel alınır.
4. Cihazda dosyaya kaydedilir.
5. Sohbete görsel eki olarak yazılır.

### 6.2 Görsel (ComfyUI)
1. Şablon veya özel JSON seçimine göre workflow belirlenir.
2. `POST /prompt` ile iş gönderilir.
3. `GET /history/{prompt_id}` yoklanır.
4. Çıktı `GET /view` ile indirilir.
5. Cihazda saklanır ve sohbete eklenir.

### 6.3 Video (ComfyUI)
1. Wan şablonu veya özel JSON seçilir.
2. `POST /prompt` ile iş gönderilir.
3. `GET /history/{id}` yoklamasıyla video çıktısı beklenir.
4. `GET /view` ile dosya indirilir (mp4/webm).
5. Cihaza kaydedilir, sohbette oynatılır.

### 6.4 Durum ve İptal
- UI’de iş durumu metni ve ilerleme göstergesi görünür.
- Üretim coroutine job iptali ile kullanıcı işlemi durdurabilir.

## 7. Neden Cihaz Üstü Video Yapılmadı?

Kısa video üretimi için gereken model boyutu, VRAM/RAM ve süre mobil cihazlar için pratik değildir:
- Uzun işlem süresi
- Aşırı ısınma
- Batarya tüketimi
- Bellek sınırı / sık kapanma riski

Bu nedenle video üretimi yalnızca dış backend (ComfyUI + GPU) üstünden tasarlanmıştır.

## 8. Cihaz Üstü Görsel Üretim Sınırları

Teorik olarak SD1.5 türevi düşük çözünürlük işleri mobilde denenebilir; ancak:
- RAM baskısı yüksektir,
- üretim süresi uzundur,
- cihaz ısınması belirgindir,
- kalite ve tutarlılık dalgalıdır.

Bu projede varsayılan yol, görsel üretimi için de dış backend kullanmaktır.

## 9. Lisans ve Model Kısıt Notları

Bu depo model dosyası içermez. Kullanılacak model/eklenti lisansları kullanıcı sorumluluğundadır.

Dikkat edilmesi gereken başlıklar:
- **SDXL** lisans koşulları
- **Flux** model lisans ve kullanım şartları
- **Wan** model lisans ve kullanım şartları
- **VideoHelperSuite** eklenti koşulları

Ticari kullanım planı varsa, ilgili model lisansları ayrı ayrı incelenmelidir.

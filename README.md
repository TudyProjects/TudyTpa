# TudyTpa

Paper Dialog onay pencereli, `Herkes / Arkadaşlar / Kapalı` filtreli ve yetki bazlı bekleme süreli modern TPA eklentisi.

## Öne Çıkan Özellikler

- İstek gönderirken ve alırken Paper yerel Dialog onay ekranı (sohbetten kabul seçeneğiyle)
- 3 durumlu gizlilik ayarı: `Herkes`, `Sadece Arkadaşlar` (TudyFriends entegreli) ve `Kapalı`
- Yetki bazlı ışınlanma gecikmesi (`tudytpa.delay.<sn>`), otomatik kabul (`/tpauto`) ve hareketle iptal
- Asenkron SQLite tercih depolaması ve esnek `messages.yml`

## Komutlar

| Komut | Türkçe Alias | Açıklama |
| :--- | :--- | :--- |
| `/tpa <oyuncu>` | `—` | Oyuncuya yanına ışınlanma isteği gönderir |
| `/tpahere <oyuncu>` | `—` | Oyuncuyu kendi yanına çağırma isteği gönderir |
| `/tpaccept [oyuncu]` | `/tpyes` | Gelen ışınlanma isteğini kabul eder |
| `/tpdeny [oyuncu]` | `—` | Gelen ışınlanma isteğini reddeder |
| `/tpcancel [oyuncu]` | `—` | Gönderdiğin bekleyen isteği iptal eder |
| `/tptoggle` | `—` | TPA modunu değiştirir (Herkes / Arkadaşlar / Kapalı) |
| `/tpauto` | `—` | Otomatik TPA kabulünü açar veya kapatır |
| `/tphere <oyuncu>` | `—` | Yetkililer için oyuncuyu anında yanına çeker |
| `/tudytpa reload` | `—` | Yapılandırma ve mesaj dosyalarını yeniler |

## Yetkiler (Permissions)

| Yetki | Varsayılan | Açıklama |
| :--- | :---: | :--- |
| `tudytpa.admin` | `op` | Eklenti yapılandırmasını yenileme yetkisi |
| `tudytpa.delay.<sn>` | `—` | Işınlanma bekleme süresini saniye cinsinden belirler |
| `tudytpa.bypass.warmup` | `op` | Işınlanma bekleme süresini atlar |
| `tudytpa.bypass.toggle` | `op` | TPA kapalı oyunculara istek gönderebilir |
| `tudytpa.tphere` | `op` | `/tphere` komutunu kullanma yetkisi |

## Kurulum

### Gereksinimler
- Paper 26.4.1+ & Java 25
- TudyFriends (opsiyonel)

### Adımlar
1. En güncel `TudyTpa-1.0.jar` dosyasını [Releases](https://github.com/TudyProjects/TudyTpa/releases/latest) sayfasından indirin.
2. İndirdiğiniz `.jar` dosyasını sunucunuzun `plugins/` klasörüne atın.
3. Sunucuyu başlatın; `plugins/TudyTpa/` altında yapılandırma ve veri dosyaları otomatik oluşturulur.
4. `config.yml` üzerinden ayarları ve isteğe bağlı `auto-update: true` otomatik güncelleme seçeneğini düzenleyin.

---
**Geliştirici:** `tudy314` · **Seri:** [TudyProjects](https://github.com/TudyProjects)

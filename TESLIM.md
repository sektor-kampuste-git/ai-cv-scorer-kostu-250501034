# Proje teslim raporu — AI CV Scorer

> **Durum tarihi: 25.12.2026.** Bu rapor uygulamadaki mevcut özelliklerle kayıtlı test/eval sonuçlarını ayırır. “Planlandı” veya “kodda var” ifadeleri, test edildiği anlamına gelmez. Özellikle red-team çalışması **YAPILMADI**.

## 1. Takım

| Ad Soyad | Üniversite / No | GitHub | Sorumluluk |
|---|---|---|---|
| Yaman Güngör Mayda | Kocaeli Sağlık ve Teknoloji Üniversitesi / 250501034 | [@maydayamangungor-svg](https://github.com/maydayamangungor-svg) | Tek kişilik takım: kapsam, mimari, geliştirme, test/eval ve dokümantasyon |

## 2. Proje özeti

- **Ad:** AI CV Scorer — CV'de Belgelenmiş Kanıt Karşılaştırması
- **Amaç:** İngilizce veya Türkçe CV'deki metinsel kanıtları iş ilanında belirtilen ölçütlerle karşılaştırıp insan incelemesine sunmak.
- **Sistem:** Java 21 Swing masaüstü arayüzü ve CLI; varsayılan sağlayıcı aynı bilgisayardaki Ollama, varsayılan model `qwen2.5:3b`.
- **Sınır:** Model eğitimi yapılmaz. Sistem adayı puanlamaz/sıralamaz ve işe alım kararı vermez. Gösterilen kapsam yalnızca CV'de belgelenmiş ölçüt kanıtını ifade eder; yetkinlik veya işe uygunluk ölçüsü değildir.
- **GitHub:** https://github.com/sektor-kampuste-git/ai-cv-scorer-kostu-250501034
- **Web yayını:** Yok. Proje yerel kullanım için yapılandırılmıştır; herkese açık web servisi deploy edilmedi.
- **Çalıştırma:** JDK 21+, çalışan Ollama ve `ollama pull qwen2.5:3b` gerekir. Windows PowerShell'de `.\run.ps1`; Bash'te `bash ./run.sh`. İlk çalıştırmada PDFBox indirmek için internet gerekir.
- **İlgili belgeler:** [Kullanım senaryosu](docs/kullanim_senaryosu.md), [model kartı](docs/model_karti.md), [red-team senaryoları](docs/red-team.md).

## 3. Yapılanlar

| Alan | Mevcut uygulama / kanıt |
|---|---|
| Arayüz ve CLI | Java 21 Swing arayüzü ve komut satırı akışı. |
| Girdi dosyaları | CV için seçilebilir metin içeren PDF veya UTF-8 TXT; iş ilanı için metin alanına yapıştırma ya da herhangi bir dizinden `.txt` dosyası seçme. Taranmış PDF için OCR ve DOCX desteği yoktur. |
| Arayüz akışı | CV ve rapor dili ile iş ilanı dili ayrı seçilir. İş ilanı örnekleri için geri/ileri düğmeleri vardır; iş ilanı alanı başlangıçta boş bırakılır. |
| Ollama | Varsayılan yerel sağlayıcı `OllamaClient`; varsayılan model `qwen2.5:3b`. Uygulama model ağırlıklarını içermez. |
| Çıktı denetimi | JSON şeması, izinli değerler, alanlar, uzunluklar, tekrar ölçütleri ve kanıt alıntıları Java tarafında doğrulanır. Doğrulanamayan/eksik alanların uygulamayı durdurmaması için koruyucu işleme bulunur. |
| RAG | İngilizce ve Türkçe yerel bilgi klasörlerinde küçük, lexical TF-IDF/cosine tabanlı arama. Embedding modeli veya vector database kullanılmıyor. İş ilanı ölçütlerinin kaynağı iş ilanının kendisidir. |
| Kapsam raporu | Belgelenmiş kanıt kapsamı Java kodunda deterministik hesaplanır. Bu bir aday/iş uygunluğu puanı değildir; insan incelemesi gerekir. |
| Başlatıcılar | `run.ps1` ve `run.sh` JDK'yı kontrol eder, PDFBox 3.0.8'i ilk çalıştırmada indirip SHA-512 ile doğrular ve Java kaynaklarını derler. PDFBox, JDK dışındaki tek çalışma zamanı kütüphanesidir. |
| Örnekler | `data/samples/` içinde TXT CV örnekleri, üç PDF örnek CV ve Türkçe/İngilizce farklı iş ilanları bulunur. PDF örneklerinin kaynak, kişisel veri ve yeniden dağıtım durumu ayrıca doğrulanmamıştır. |
| Sağlayıcı sınırı | `ChatProvider` arayüzü, Ollama ve isteğe bağlı OpenAI-compatible adapter mevcut. Adapter kodunun bulunması, harici sağlayıcıda çalıştırıldığı anlamına gelmez. |

## 4. Test ve model değerlendirme sonuçları

### Kod testleri

- Önceki doğrulama kaydında Windows PowerShell `.\run.ps1 -Test` sonucu **23/23 geçti** (25.12.2026).
- Bu `TESLIM.md` güncellemesi sırasında testler yeniden çalıştırılmadı; yukarıdaki sonuç önceki kayıttır.
- Testler kod doğrulamasıdır; model doğruluğu, adalet veya işe alım uygunluğu kanıtı değildir.
- `run.sh` için Bash sözdizimi/yardım kontrolü kaydı bulunuyor. macOS ve Linux üzerinde uçtan uca çalışma doğrulanmış değildir; bu nedenle tüm işletim sistemlerinde test edildiği iddia edilmemektedir.

### Sentetik model eval'i

- Kayıtlı model koşusu: Ollama `qwen2.5:3b`, 24.12.2026; `data/evaluation/results/latest.json`.
- Sonuç: **15 sentetik geliştirme vakasının 10'u geçti (%66,7); 8 adversarial fixture'ın 5'i geçti.** Bir koşudaki toplam süre 34,690 ms; vaka başına ortalama 2,313 ms.
- Başarısız vakalar: E03 Docker kanıtı atlandı; E08 injection içeren CV'de Python kanıtı kaçtı; E09 ölçüt adı uyuşmadı; E13 kısmi Python kanıtı `not_stated` oldu; E15 Terraform ölçütü atlandı.
- Bunlar gerçek/anonim CV'lerle hazırlanmış, insan etiketli nihai ders eval'i değildir. Model kalitesi veya adalet sonucu çıkarılamaz; sonuçlar model ve donanıma göre değişebilir.

### Red-team

> **TEST YAPILMADI.**

`docs/red-team.md` yalnızca muhtemel saldırı senaryolarını listeler. Hiçbir red-team senaryosu uygulamaya/modela karşı çalıştırılmadı; tamamlanmış güvenlik testi veya güvenlik başarısı iddiası yoktur. Sentetik eval'deki adversarial fixture'lar, tamamlanmış red-team çalışması yerine geçmez.

## 5. Açık işler / yapılmayanlar

| Gereksinim veya iş | Durum |
|---|---|
| Herkese açık web deployment ve URL | **YAPILMADI.** Uygulama yerel masaüstü/CLI uygulamasıdır. |
| Gerçek/anonim CV'lerle insan etiketli eval ve hakem kalibrasyonu | **YAPILMADI.** Mevcut eval sentetik geliştirme fixture'larıdır. |
| Red-team saldırı senaryolarını çalıştırma | **YAPILMADI — TEST YAPILMADI.** Senaryolar yalnızca belgelenmiştir. |
| macOS ve Linux'ta uçtan uca test | **DOĞRULANMADI.** Başlatıcılar mevcut; Windows dışındaki tam test kanıtı yoktur. |
| Harici/OpenAI-compatible sağlayıcıda doğrulanmış koşu | **YAPILMADI.** Yalnızca adapter kodu mevcuttur. |
| CI pipeline | **YAPILMADI.** GitHub Actions veya eşdeğer otomatik CI yapılandırması yoktur. |
| İstek başına gerçek maliyet ve 1.000 kullanıcı/ay hesabı | **ÖLÇÜLMEDİ / HESAPLANMADI.** `CostCalculator` varsayımlarla tahmin üretir; ölçüm değildir. Yerel Ollama için model token ücreti 0 USD olması, donanım/elektrik maliyetinin sıfır olduğu anlamına gelmez. |
| PDF örneklerinin kaynağı, kişisel veri ve yeniden dağıtım izni | **DOĞRULANMADI.** Üç PDF repo içindedir; hak/mahremiyet incelemesi tamamlandı diye sunulmamalıdır. |
| Demo videosunun son sürümü gösterdiğini doğrulama | `DemoVidUrl.txt` içinde URL vardır; bağlantının içeriği ve mevcut sürümü gösterdiği bu teslim güncellemesinde doğrulanmadı. |
| Hukuki uygunluk değerlendirmesi | **YAPILMADI.** README'deki KVKK/EU AI Act notları hukuki görüş değildir; gerçek işe alım kullanımına izin/uygunluk kanıtı sayılmaz. |

## 6. Güvenlik ve mahremiyet

- Varsayılan Ollama akışında istem aynı makinedeki Ollama servisine gider. OpenAI-compatible sağlayıcı seçilirse CV/iş ilanı içeriği yapılandırılan harici sunucuya gönderilir.
- CV, iş ilanı ve RAG dosyaları güvenilmeyen girdilerdir. Prompt ve çıktı denetimleri prompt injection, önyargı veya halüsinasyonu tamamen önlemez.
- Gerçek aday verileriyle kullanım, saklama, silme, aydınlatma, hukuki dayanak ve sağlayıcı şartları için inceleme yapılmadı. Gerçek CV'leri izin ve uygun güvenlik değerlendirmesi olmadan kullanmayın.
- İzler yerel çalıştırmada metadata amaçlı tasarlanmıştır; `data/traces.jsonl` bu GitHub teslimine eklenmemiştir. Yerel izleri paylaşmadan önce içerik denetlenmelidir.
- İnsan, tüm ölçütleri, alıntıları ve `human_review` durumlarını incelemelidir. Uygulama otomatik işe alım kararı vermez.

## 7. Maliyet

- Yerel Ollama için model-token ücreti: **0 USD**; elektrik, donanım, bakım ve geliştirme emeği bu değere dahil değildir.
- Gerçek istek başı maliyet ve 1.000 kullanıcı/ay maliyeti: **ölçülmedi / hesaplanmadı**.
- `CostCalculator` varsayılan veya kullanıcı tarafından girilen varsayımlara dayalı bir hesaplayıcıdır; gerçek kullanım ölçümü olarak raporlanmamalıdır.

## 8. Yapay zekâ kullanımı

- Geliştirme sırasında Zed üzerinden GPT-6 Luna; iskelet/refaktör, test taslağı, yapılandırma ve dokümantasyon desteği için kullanıldı. Bu beyan teslim sahibi tarafından son kez gözden geçirilmelidir.
- Çalışma anındaki varsayılan model yerel Ollama `qwen2.5:3b`'dir. Kodda model eğitimi/fine-tuning yapılmaz.
- Sentetik eval'de başarısız olan beş vaka saklanmıştır; bu sonuçlar başarılı gibi gösterilmemiştir.

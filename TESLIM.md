# Final proje teslimi — AI CV Scorer (taslak)

> Bu dosya örnek teslimlerdeki başlıklara göre düzenlenmiş güncel teslim raporudur. İsterlerde olan ancak gerçekleştirilmemiş deploy, eval, red-team veya maliyet kanıtları tamamlanmış gibi yazılmamıştır. 

## 1. Takım

| Ad Soyad | Üniversite / No | GitHub | Sorumluluk |
|---|---|---|---|
| Yaman Güngör Mayda | Kocaeli Sağlık ve Teknoloji Üniversitesi / 250501034 | [@maydayamangungor-svg] | Tek kişilik takım: ürün kapsamı, mimari, geliştirme, test/eval, güvenlik ve dokümantasyon |



## 2. Proje

- **Ad:** AI CV Scorer — CV'de Belgelenmiş Kanıt Karşılaştırması
- **Tek cümle:** İngilizce veya Türkçe CV'de yazılı, doğrulanabilir metin kanıtlarını iş ilanındaki ölçütlerle karşılaştırıp insan incelemesine sunan yerel Java uygulaması. OS Independent (umarım)
- **Sistem türü:** Java 21 Swing masaüstü arayüzü + CLI; Windows'ta `run.ps1`, macOS/Linux'ta `run.sh` ile başlatılır. Çıkarım varsayılan olarak aynı bilgisayarda çalışan Ollama üzerinden yapılır.
- **Sınır:** Adayı puanlamaz, sıralamaz, işe alım kararı vermez. Rapor yüzdesi yalnızca CV'deki belgelenmiş kanıt kapsamıdır; yetkinlik veya işe uygunluk ölçümü değildir.
- **Çalıştırma:** `ollama pull qwen2.5:3b` → Ollama'yı çalıştır → Windows PowerShell'de `.\run.ps1`; macOS/Linux'ta `bash ./run.sh`.
- **Canlı web URL:** Yok; proje sadece yerel makinede çalıştırılmak için tasarlanmıştır. 
- **Demo videosu:** Henüz yok.
- **Kullanım senaryosu:** `docs/kullanim_senaryosu.md`
- **Model kartı:** `docs/model_karti.md`

## 3. Zorunlu bileşenler ve kanıtları

| Gereksinim | Durum | Kanıt | Ölçüm / not |
|---|---|---|---|
| Tipli ve doğrulanmış çıktı | Var | `data/schemas/analysis-output.schema.json`, `backend/src/main/java/com/aicvscorer/AnalysisOutput.java`, `backend/src/test/java/com/aicvscorer/SelfTest.java` | Şema/enum/sınır/tekrar kontrolleri; pozitif alıntı CV içinde doğrulanır; hassas ölçüt insan incelemesine gider. |
| Türkçe derlem üzerinde RAG | Var; küçük ve lexical | `backend/src/main/java/com/aicvscorer/RagIndex.java`, `data/knowledge-base/tr/`, `data/knowledge-base/en/` | İlan diline göre ayrı yerel corpus; TF-IDF/cosine ile en fazla `RAG_TOP_K` bütün referans dosyası alınır ve kaynak adı raporlanır. Embedding/vector DB yoktur. |
| Herkese açık deploy | **Yok; yerel çalışma tercihi** | `README.md` → Deployment | Swing/CLI uygulaması web servisi değildir. Bu gereksinim için öğretim elemanından açık kapsam istisnası gerekir. |
| Sağlayıcıdan bağımsız istemci | Kısmen | `ChatProvider.java`, `ProviderFactory.java`, `OllamaClient.java`, `OpenAiCompatibleProvider.java` | Ollama varsayılan ve yerel kullanımdır. OpenAI-compatible adapter kodda var, ancak ikinci/harici sağlayıcıda doğrulanmış koşu yoktur. |
| Eval, iz ve red team | Kısmen | `data/evaluation/eval-cases.json`, `data/evaluation/results/latest.json`, `data/traces.jsonl`, `docs/red-team.md` | 15 kurmaca geliştirme vakası (8 adversarial), koşucu ve metadata izleri var. Red-team belgesi yalnızca muhtemel senaryoları listeler: **TEST YAPILMADI**. Nihai insan etiketli eval, tamamlanmış red-team koşusu ve CI eval'i yoktur. |
| Maliyet ölçümü | Kısmen | `backend/src/main/java/com/aicvscorer/CostCalculator.java`, `run.ps1 -Cost` | Ollama model-token ücreti 0 USD; cihaz/elektrik maliyeti hariçtir. İstek başı toplam maliyet ve 1.000 kullanıcı/ay tahmini ölçülmedi. |
| Güvenlik ve yönetişim | Kısmen | `README.md`, `docs/kullanim_senaryosu.md`, `docs/model_karti.md`, `AnalysisOutput.java` | İnsan incelemesi, kişisel/korunan nitelik kontrolleri, yerel varsayılan ve metadata-only iz tasarımı var. Kapsamlı red team ve hukuki uygunluk değerlendirmesi yok. |
| AI kullanım beyanı | Taslak mevcut | `README.md` → AI-use declaration | Kullanılan geliştirme asistanı, katkı biçimi, gözlenen hata ve düzeltme belirtilmiştir; öğrenci teslimden önce doğrulamalıdır. |

## 4. Değerlendirme sonuçları

- **Yerel regresyon testleri:** Windows'ta `.\run.ps1 -Test` → **23/23 geçti** (2026-12-25). Bunlar kod testleridir; model kalitesini ölçmez. İlk çalıştırmada PDFBox JAR indirilmesi gerekir; sonrasında testler dış ağa veya modele çağrı yapmaz. Windows'ta `bash -n run.sh` ve `bash ./run.sh -Help` doğrulandı; macOS/Linux üzerinde tam çalışma ayrıca doğrulanmadı.
- **Model eval'i:** 15 sentetik geliştirme vakası, 8 adversarial. Kaydedilmiş Ollama `qwen2.5:3b` koşusu (2026-12-24): **10/15 (%66,7)**, adversarial **5/8**. Düşen vakalar: E03 (Docker kanıtı atlandı), E08 (injection içeren CV'de Python kanıtı kaçtı), E09 (ölçüt adı eşleşmedi), E13 (kısmi Python kanıtı belirtilmemiş oldu), E15 (Terraform ölçütü atlandı). Sonuç: `data/evaluation/results/latest.json`; ayrıntı: `docs/model_karti.md`.
- **Eval sınırı:** Fixture'lar kurmacadır; gerçek/anonim CV'lerden insan etiketli nihai ders eval'i değildir. Kalibre edilmiş hakem yoktur; model başarısı, adalet veya işe alım uygunluğu kanıtı sayılmaz.
- **Red team:** `docs/red-team.md` yalnızca muhtemel saldırı senaryoları listesidir. **TEST YAPILMADI**; hiçbir senaryo çalıştırılmadı ve sonuç iddiası yoktur.
- **İzler:** `data/traces.jsonl` model, token, kaynak adı ve gecikme metadata'sını tutar; CV/ilan metni loglamamak üzere tasarlanmıştır. Public repoya eklemeden önce içerik gözden geçirilmelidir.

## 5. Maliyet

- **Model token ücreti:** Yerel Ollama için 0 USD; bilgisayar, elektrik ve bakım maliyeti dahil değil.
- **İstek başına gerçek maliyet:** Ölçülmedi. `run.ps1 -Cost` varsayılan/elle girilmiş token ve fiyat varsayımlarından tahmin üretir; ölçüm kanıtı değildir.
- **1.000 kullanıcı/ay tahmini:** Hesaplanmadı; bu yerel tek-kullanıcı prototipinde eşzamanlı/aylık kullanım ölçülmedi. Bu yerel makinede çalışan bir projedir.
- **Model kademesi ve kaldıraçlar:** Yerel model boyutu bellek/gecikme ile kalite arasında denge sağlar. Gerçek token kullanımı, model karşılaştırması ve max-token/önbellek etkisi belgelenmedi.

## 6. Güvenlik ve yönetişim

- **Amaç ve insan denetimi:** Yalnızca CV'de belgelenmiş kanıtı raporlar. İnsan her ölçütü, alıntıyı ve `human_review` durumunu kontrol eder. Sistem işe alım kararı vermez veya adayları sıralamaz. Bu sadece bir demo projedir.
- **EU AI Act:** Gerçek aday başvurularını analiz/değerlendirme amaçlı işe alım sistemi Annex III istihdam yüksek risk kapsamına girebilir. Bu ders prototipi için hukuki sınıflandırma değildir; amaç değişirse güncel metin ve yükümlülükler uzmanla tekrar değerlendirilmelidir. Mevzuat kaynakları README'de yer alır ve teslim tarihinde doğrulanmalıdır.
- **KVKK/mahremiyet:** Gerçek CVler kişisel veri içerdiğinden tamamen temsili cvler kullanılmıştır. Varsayılan Ollama istekleri yerel hizmete gider; remote provider seçilirse metin dış servise iletilir ve sağlayıcı şartları ayrıca incelenmelidir. İz dosyaları paylaşılmadan önce denetlenmelidir ve kullanıcı beyanı alınmalıdır.
- **Injection ve çıktı denetimi:** CV, ilan ve RAG içeriği güvenilmeyen veridir; prompt talimatları ve Java şema/alıntı doğrulaması kullanılır. Bu kontroller prompt injection, önyargı veya halüsinasyonu tamamen önlemez.
- **PDF örnekleri:** Kaynak/lisans/izin/anonimleştirme durumu doğrulanamayan iki PDF örneği projeden kaldırıldı. Uygulama, İngilizce demo PDF'sini kurmaca TXT örneğinden yerelde üretir. Örnek CVler .pdf olarak indirilip proje denendi (canlı demoda gösterildi.)

## 7. Yapay zekâ kullanımı

- **Geliştirme asistanı:** README beyanına göre GPT-6 Luna üzerinden Zed; Java iskeleti/refaktör, test taslağı, yapılandırma ve dokümantasyon desteği. Bu beyan öğrenci tarafından teslim öncesi doğrulandı.
- **Çalışma modeli:** Yerel Ollama `qwen2.5:3b`; kaydedilmiş model eval'i bu modelle yapıldı. OpenAI-compatible adapter mevcuttur ancak harici sağlayıcı koşusu doğrulanmamıştır.
- **Ajan hatası ve düzeltme:** Önceki yapılandırmadan kalan Spring/JUnit parçaları Maven'sız Java hedefiyle uyuşmuyordu; kaldırılıp `javac` tabanlı akışa geçildi. README'de önceki yanlış embedding-RAG açıklaması lexical TF-IDF olarak düzeltildi. Eval'de düşen beş vaka raporda tutuldu.

# Model kartı — AI CV Scorer prototipi

## Sistem özeti

Java 21 Swing uygulaması; kullanıcı CV/rapor dili ve iş ilanı dilini (English veya Türkçe) ayrı ayrı seçer. GUI PDF veya UTF-8 TXT, CLI PDF veya UTF-8 TXT kabul eder; Apache PDFBox seçilebilir PDF metni çıkarır. CV dili seçimi prompt/rapor dilini; iş ilanı dili seçimi ayrı TF-IDF/cosine lexical RAG referans kümesini belirler. Otomatik dil algılama yoktur; aynı seçim rapor dilini, sabit durum etiketlerini ve uzmanlık alanı adlarını da belirler. Ardından çevre değişkeninde seçilen chat sağlayıcısından JSON raporu ister. Kodda model eğitimi veya fine-tuning yapılmaz. JSON yapısı Java doğrulayıcılarıyla kontrol edilir; kanıt alıntısı CV metninde bulunmalıdır. Her CV için genel ve uzmanlık alanı bazında deterministik belgelendirilmiş kanıt kapsamı gösterilir. Alanlar ölçüt metnindeki anahtar sözcüklerle atanır; bu, yetkinlik seviyesi veya işe uygunluk skoru değildir.

## Model sağlayıcıları

- Varsayılan adapter: Ollama native chat API, varsayılan model adı `qwen2.5:3b`.
- İkinci adapter: OpenAI-compatible `/chat/completions`; endpoint, anahtar ve model ortam değişkenleriyle belirlenir. Sağlayıcı/model hesabı, erişim ve lisans sahibi tarafından doğrulanmalıdır; ağ üzerinden gönderimde CV metni seçilen sunucuya gider.
- Uygulama herhangi bir model ağırlığını içermez. Qwen2.5 3B'nin Ollama kütüphane sayfası Qwen Research License Agreement'ı gösterir; lisans koşullarını ve akademik kullanım uygunluğunu modelin resmi lisansından teslim öncesi kontrol edin. Başka bir model seçilirse o modelin kartı/lisansı ayrıca yazılmalıdır.

## Amaçlanan kullanım

Ders demosunda iş ilanındaki gereklilikleri ve CV'de belgelenmiş metinsel kanıtı karşılaştırıp insan denetimine sunmak. Yüksek riskli gerçek işe alım, otomatik eleme/sıralama, çalışan izleme, kredi, sağlık veya hukuk kararı için değildir.

## Değerlendirme durumu

`data/evaluation/eval-cases.json` içindeki 15 kurmaca vaka ve 8 adversarial vaka geliştirme/regresyon fixture'larıdır; insan etiketli gerçek/anonim CV eval seti değildir. `qwen2.5:3b` ile Ollama üzerinde kaydedilen yerel koşu (2026-12-24T21:50:09Z) 10/15 vakayı (%66,7), adversarial vakaların 5/8'ini geçti. Beklenen eşleşme kaçırmaları: E03 Docker kanıtı, E08 injection içeren CV'de Python kanıtı, E09 kriter adı uyuşmazlığı, E13 kısmi Python kanıtı ve E15 Terraform kriterinin atlanması. Girdi/çıktı: 26.434 / 2.226 token; toplam 34.690 ms, vaka başına ortalama 2.313 ms. Sonuçlar `data/evaluation/results/latest.json` dosyasındadır. Tek ve değişken bir sentetik koşudan model kalitesi, adalet veya işe alıma uygunluk sonucu çıkarılamaz. Kalibre edilmiş hakem modeli henüz tanımlı değildir; gerçek/anonim, insan etiketli ders eval'i henüz eklenmemiştir.

## Alan kapsamı hesaplama notu

Ölçütler, Java kodundaki sıralı anahtar sözcük kurallarıyla tek bir alana atanır: güvenlik, test/kalite, frontend/arayüz, veri/veritabanı, bulut/DevOps, C++ (ölçütte açıkça geçiyorsa), backend/API, diğer programlama dilleri, iletişim/diller, eğitim/sertifikalar veya diğer gereklilikler. Kapsam yüzdesi yalnızca o alandaki insan incelemesine alınmamış ölçütler üzerinden hesaplanır; zorunlu ölçüt ağırlığı 2, diğerlerinin ağırlığı 1, `partial` kanıtı yarım ağırlıktadır. Rapor ayrıca alan başına ölçüt sayısını verir. Anahtar sözcük sınıflandırması sınırlıdır; alan atamasını ve alıntıları kullanıcı kontrol etmelidir. Uygulama tek seferde bir CV analiz eder; adayları sıralamaz.

## Sınırlamalar ve riskler

- Küçük/kuantize yerel model, hem İngilizce hem Türkçe yapılandırılmış değerlendirmede yanlış/eksik çıktı üretebilir; diller arası değerlendirme ayrıca kalibre edilmemiştir.
- Belgelendirilmiş kanıt yokluğu yetkinlik yokluğu değildir. Çıktı adayın değerini ölçmez.
- CV'ler hassas ve kişisel bilgiler içerebilir. Remote provider seçilirse üçüncü taraf işleme, veri konumu, saklama ve eğitim kullanımı sağlayıcının politikasına bağlıdır. Onaylanmamış gerçek CV göndermeyin.
- Prompt injection, önyargı, isim/kişisel özellik sızıntısı, yanlış atıf ve halüsinasyon riski devam eder. İnsan incelemesi zorunludur.
- Sentetik testler üretim uygunluğu, adalet veya hukuki uyum kanıtı değildir.

## Bakım

Model/provider değiştiğinde `-Test` ve `-Evaluate` yeniden çalıştırılmalı; model/quantization/lisans, gerçek değerlendirme sonuçları ve bilinen hatalar bu kartta güncellenmelidir. Çözülemeyen vakalar raporda tutulmalıdır.

# Kullanım senaryosu

## Problem ve amaç

İngilizce veya Türkçe bir iş ilanındaki açıkça belirtilmiş işle ilgili gereklilikleri, adayın sağladığı CV metninde bulunabilen birebir kanıtlarla yan yana gösteren bir okul prototipi. Amaç, insan incelemesini kolaylaştırmaktır; aday sıralamak, uygunluk kararı vermek, başvuru elemek veya işe alım puanı üretmek değildir.

## Hedef kullanıcı ve sınır

Dersi yürüten öğrenci ekibi ve değerlendirme yapan öğretim elemanı. Gerçek işe alım, performans değerlendirmesi veya adaylar üzerinde otomatik karar için kullanıma uygun değildir. Arayüz her sonucu insanın doğrulamasını zorunlu kılar.

## Girdi ve çıktı

- Girdi: seçilebilir metin içeren PDF CV (en fazla 40 sayfa / 40.000 karakter) veya GUI/CLI'da en fazla 40.000 karakter UTF-8 metin; İngilizce veya Türkçe CV ve iş ilanı metni. Arayüzde CV/rapor dili ve iş ilanı dili ayrı ayrı seçilir; bu seçimler metni otomatik çevirmez.
- Girdi RAG: iş ilanı dili seçimine göre `data/knowledge-base/en/` veya `data/knowledge-base/tr/` altındaki kaynak dosyalar. CV dili prompt/rapor dilini belirler. `RAG_KNOWLEDGE_BASE_PATH` bu iki alt klasörü içeren üst dizine işaret etmelidir. TF-IDF/cosine lexical retrieval ile en çok `RAG_TOP_K` kaynak seçilir.
- Çıktı: iş gerekliliği, priority (`required`, `preferred`, `unspecified`), kanıt durumu (`evidence_found`, `partial`, `not_stated`, `human_review`), CV içinden doğrulanan alıntı, açıklama ve kaynak adları. Kapsam yüzdesi yalnızca CV'de belgelenmiş kanıt oranıdır; yetkinlik veya işe uygunluk skoru değildir.

## İnsan onayı ve hata yönetimi

Kullanıcı her alıntının CV'de gerçekten bulunduğunu ve ölçütün işle ilgili olduğunu doğrular. Yaş, cinsiyet, uyruk, etnik köken, engellilik, din, isim ve iletişim bilgisiyle ilgili ölçütler `human_review` olarak işaretlenmelidir; bu prototip bunlardan çıkarım yapmamalıdır. İlk alıntı doğrulanamazsa modelden bir düzeltme istenir. Düzeltme de doğrulanamazsa uygulama, CV metninde ölçütle sözcüksel eşleşen ve talimat/olumsuzluk bağlamında olmayan birebir bir satır arar; bulursa alıntı olarak sunar ve insan kontrolünü ister. Böyle bir satır yoksa alıntı silinir ve ölçüt `not_stated` gösterilir; pozitif kanıt veya puan artışı sayılmaz. Diğer şema hataları kullanıcıya hata olarak gösterilir.

## Tehditler, veri ve güvenlik

CV, ilan ve RAG dokümanları güvenilmeyen içerik sayılır; prompt injection savunması talimat hiyerarşisi ve doğrulayıcılarla uygulanır. Bu savunma kusursuz değildir. Boyut sınırları PDF parser'da mevcuttur; doğrulanmış çıktıda referans alıntısı CV içinde aranır. İzler yalnızca model/sağlayıcı, zaman, token sayısı, kaynak dosya adları, doğrulama tekrarı ve gecikme gibi metadata yazar; CV/ilan prompt'u veya API anahtarı yazılmaz. Bu güvenlik iddiası test ve red-team ile ayrıca doğrulanmalıdır.

Gerçek CV kullanmayın. Eğitim/test için yalnızca kurmaca örnek veya kullanım izni açıkça doğrulanmış ve yeniden kimliklendirme riski incelenmiş veri kullanın. Kamuya açık internette bulunması, CV'nin kopyalanabileceği ya da modele verilebileceği anlamına gelmez. `florex/resume_corpus` mevcut incelemede lisans beyanı olmayan ve istenen eşleşme puanlarını içermeyen bir kaynak olarak kullanılmamıştır.

## Bilinen sınırlar

OCR/taranmış PDF, DOCX, otomatik dil algılama ve gerçek insan etiketleri yoktur; kullanıcı CV dilini English/Türkçe seçmelidir. İngilizce ve Türkçe için ayrı, küçük ve elle yazılmış RAG referansları vardır; retrieval semantik embedding değildir ve kapsamlı işgücü bilgisini temsil etmez. Yerel Qwen yanıtları tutarsız olabilir. Prompt tek başına güvenlik kontrolü değildir. Çıktı, CV'de olmayan bir yetkinliğin bulunmadığını kanıtlamaz.

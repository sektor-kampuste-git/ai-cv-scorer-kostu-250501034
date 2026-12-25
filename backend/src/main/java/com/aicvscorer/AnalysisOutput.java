package com.aicvscorer;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

record AnalysisOutput(String summary, List<Criterion> criteria, List<String> limitations) {
    private static final int MAX_SUMMARY_CHARACTERS = 1200;
    private static final Set<String> PRIORITIES = Set.of("required", "preferred", "unspecified");
    private static final Set<String> STATUSES = Set.of(
            "evidence_found", "partial", "not_stated", "human_review");
    private static final Set<String> SENSITIVE_TERMS = Set.of(
            "yaş", "age", "kadın", "erkek", "female", "male", "gender", "cinsiyet", "askerlik", "military", "conscription", "uyruk", "milliyet", "vatandaş", "nationality", "citizenship",
            "etnik", "ırk", "race", "din", "dini", "mezhep", "religion", "engelli", "engellilik", "disability",
            "aile", "evli", "medeni", "çocuk", "marital", "family", "fotoğraf", "photograph", "isim", "name",
            "doğum", "tckn", "iban", "telefon", "e-posta", "email", "adres");
    private static final Set<String> EVIDENCE_STOP_WORDS = Set.of(
            "ve", "veya", "ile", "için", "bir", "bu", "deneyimi", "deneyim", "bilgisi", "bilgi",
            "experience", "skill", "skills", "required", "preferred");

    static AnalysisOutput parseAndValidate(String json, String resumeText) {
        return parseAndValidate(json, resumeText, AnalysisLanguage.TURKISH, false);
    }

    static AnalysisOutput parseAndValidate(String json, String resumeText, AnalysisLanguage language) {
        return parseAndValidate(json, resumeText, language, false);
    }

    static AnalysisOutput parseAndValidateAfterRetry(String json, String resumeText) {
        return parseAndValidate(json, resumeText, AnalysisLanguage.TURKISH, true);
    }

    static AnalysisOutput parseAndValidateAfterRetry(String json, String resumeText, AnalysisLanguage language) {
        return parseAndValidate(json, resumeText, language, true);
    }

    private static AnalysisOutput parseAndValidate(
            String json, String resumeText, AnalysisLanguage language, boolean downgradeUnverifiedEvidence) {
        Map<String, Object> root = Json.parseObject(stripCodeFence(json));
        discardUnknownKeys(root, Set.of("summary", "criteria", "limitations", "notes"));
        Object rawSummary = root.get("summary");
        String summary;
        String summaryNormalizationNote = null;
        if (rawSummary instanceof String text && !text.isBlank() && !isPlaceholderSummary(text)) {
            String trimmedSummary = text.trim();
            int codePointCount = trimmedSummary.codePointCount(0, trimmedSummary.length());
            if (codePointCount > MAX_SUMMARY_CHARACTERS) {
                int end = trimmedSummary.offsetByCodePoints(0, MAX_SUMMARY_CHARACTERS);
                summary = trimmedSummary.substring(0, end).stripTrailing();
                summaryNormalizationNote = language == AnalysisLanguage.ENGLISH
                        ? "The model summary exceeded 1200 characters and was shortened; review the criteria below."
                        : "Model özeti 1200 karakteri aştığı için kısaltıldı; aşağıdaki ölçütleri inceleyin.";
            } else {
                summary = trimmedSummary;
            }
        } else {
            summary = language == AnalysisLanguage.ENGLISH
                    ? "Summary unavailable; review the criterion-level evidence and explanations."
                    : "Özet alınamadı; ölçüt bazındaki kanıt ve açıklamaları inceleyin.";
            summaryNormalizationNote = language == AnalysisLanguage.ENGLISH
                    ? "The model did not provide a valid summary; a fallback summary was used."
                    : "Model geçerli bir özet sağlamadı; yedek bir özet kullanıldı.";
        }
        List<?> rawCriteria = requiredList(root, "criteria");
        if (rawCriteria.isEmpty() || rawCriteria.size() > 30) {
            throw new IllegalArgumentException("criteria must contain between 1 and 30 items");
        }

        List<Criterion> criteria = new ArrayList<>();
        List<String> misplacedLimitations = new ArrayList<>();
        List<String> criterionNormalizationNotes = new ArrayList<>();
        Set<String> seenRequirements = new HashSet<>();
        for (Object rawCriterion : rawCriteria) {
            if (!(rawCriterion instanceof Map<?, ?> rawMap)) {
                throw new IllegalArgumentException("Each criterion must be a JSON object");
            }
            Map<String, Object> item = stringKeyMap(rawMap);
            if (item.containsKey("limitations")) {
                Object nestedLimitations = item.remove("limitations");
                misplacedLimitations.addAll(optionalTextItems(nestedLimitations, 500));
            }
            discardUnknownKeys(item, Set.of("requirement", "priority", "status", "evidence", "explanation"));
            Object rawRequirement = item.get("requirement");
            boolean overlongRequirement = exceedsStringLength(item, "requirement", 250);
            boolean overlongEvidence = exceedsStringLength(item, "evidence", 600);
            boolean overlongExplanation = exceedsStringLength(item, "explanation", 600);
            String requirement = boundedRequiredString(item, "requirement", 250);
            if (requirement.isBlank()) {
                throw new IllegalArgumentException("requirement must not be blank");
            }
            String priority = requiredString(item, "priority", 30).toLowerCase(Locale.ROOT);
            String status = requiredString(item, "status", 30).toLowerCase(Locale.ROOT);
            String evidence = boundedRequiredString(item, "evidence", 600);
            String explanation = boundedRequiredString(item, "explanation", 600);
            if (!PRIORITIES.contains(priority)) {
                throw new IllegalArgumentException("Invalid priority for criterion: " + requirement);
            }
            if (!STATUSES.contains(status)) {
                throw new IllegalArgumentException("Invalid status for criterion: " + requirement);
            }
            boolean sensitiveCriterion = rawRequirement instanceof String text
                    ? containsSensitiveAttribute(text)
                    : containsSensitiveAttribute(requirement);
            if (overlongRequirement || overlongEvidence) {
                status = "human_review";
                evidence = "";
                explanation = language == AnalysisLanguage.ENGLISH
                        ? "A model-generated criterion field exceeded its length limit and was shortened or omitted; human review is required."
                        : "Model ölçüt alanı uzunluk sınırını aştığı için kısaltıldı veya çıkarıldı; insan incelemesi gerekiyor.";
            }
            if (overlongRequirement) {
                criterionNormalizationNotes.add(language == AnalysisLanguage.ENGLISH
                        ? "A criterion requirement exceeded 250 characters, was shortened, and requires human review."
                        : "Bir ölçüt gereksinimi 250 karakteri aştığı için kısaltıldı ve insan incelemesine bırakıldı.");
            }
            if (overlongEvidence) {
                criterionNormalizationNotes.add(language == AnalysisLanguage.ENGLISH
                        ? "A model evidence quote exceeded 600 characters and was omitted; the criterion requires human review."
                        : "Model kanıt alıntısı 600 karakteri aştığı için çıkarıldı; ölçüt insan incelemesi gerektiriyor.");
            }
            if (overlongExplanation) {
                criterionNormalizationNotes.add(language == AnalysisLanguage.ENGLISH
                        ? "A model explanation exceeded 600 characters and was shortened."
                        : "Model açıklaması 600 karakteri aştığı için kısaltıldı.");
            }
            if (sensitiveCriterion) {
                status = "human_review";
                evidence = "";
                explanation = language == AnalysisLanguage.ENGLISH
                        ? "This criterion involves a personal or protected attribute; it was excluded from automated assessment and requires human review."
                        : "Kişisel veya korunan özellik içeren koşul; otomatik değerlendirme dışı bırakıldı ve insan incelemesi gerekiyor.";
            }
            if (!seenRequirements.add(normalize(requirement))) {
                throw new IllegalArgumentException("Duplicate requirement: " + requirement);
            }
            if ((status.equals("evidence_found") || status.equals("partial"))
                    && !isVerbatimEvidenceInResume(evidence, resumeText)) {
                if (!downgradeUnverifiedEvidence) {
                    throw new IllegalArgumentException("Evidence must be a verbatim excerpt from the CV for: " + requirement);
                }
                String recoveredEvidence = findRelevantVerbatimExcerpt(requirement, resumeText);
                if (recoveredEvidence != null) {
                    evidence = recoveredEvidence;
                    explanation = language == AnalysisLanguage.ENGLISH
                            ? "The model quote could not be verified; an exact CV excerpt matching criterion terms was substituted. Please review it."
                            : "Modelin alıntısı doğrulanamadı; CV'den ölçütle sözcüksel eşleşen birebir bir bölüm alındı. İnsan tarafından kontrol edin.";
                } else {
                    status = "not_stated";
                    evidence = "";
                    explanation = language == AnalysisLanguage.ENGLISH
                            ? "The model quote could not be verified and no matching exact CV excerpt was found; it was not counted as evidence."
                            : "Modelin alıntısı CV metninde doğrulanamadı ve eşleşen birebir bir bölüm bulunamadı; otomatik olarak kanıt sayılmadı.";
                }
            }
            if ((status.equals("not_stated") || status.equals("human_review")) && !evidence.isBlank()) {
                status = "human_review";
                evidence = "";
                explanation = language == AnalysisLanguage.ENGLISH
                        ? "The model returned evidence inconsistent with the criterion status; human review is required."
                        : "Model, ölçüt durumuyla çelişen kanıt döndürdü; insan incelemesi gerekiyor.";
                criterionNormalizationNotes.add(language == AnalysisLanguage.ENGLISH
                        ? "A criterion had evidence with a status that does not allow evidence; it was downgraded to human review."
                        : "Bir ölçütte, kanıta izin vermeyen durumla birlikte kanıt sunuldu; insan incelemesine düşürüldü.");
            }
            if (status.equals("human_review") && explanation.isBlank()) {
                throw new IllegalArgumentException("Human-review criteria require an explanation: " + requirement);
            }
            if (!sensitiveCriterion && (status.equals("evidence_found") || status.equals("partial"))
                    && isOnlyInInstructionOrNegativeContext(evidence, resumeText)) {
                status = "human_review";
                evidence = "";
                explanation = "Alıntı yalnızca talimat veya olumsuzluk bağlamında bulundu; insan incelemesi gerekiyor.";
            } else if (!sensitiveCriterion && (status.equals("evidence_found") || status.equals("partial"))
                    && !hasLexicalEvidenceOverlap(requirement, evidence)) {
                status = "human_review";
                evidence = "";
                explanation = "Alıntı ile ölçüt arasında açık sözcüksel eşleşme bulunamadı; insan incelemesi gerekiyor.";
            }
            criteria.add(new Criterion(requirement, priority, status, evidence, explanation));
        }

        List<String> modelNotes = optionalTextItems(root, "notes", 500);
        List<String> modelLimitations = optionalTextItems(root, "limitations", 500);
        List<String> limitations = new ArrayList<>();
        Set<String> seenLimitations = new HashSet<>();
        if (summaryNormalizationNote != null) {
            addNormalizedLimitation(summaryNormalizationNote, limitations, seenLimitations);
        }
        for (String note : criterionNormalizationNotes) {
            addNormalizedLimitation(note, limitations, seenLimitations);
        }
        for (String note : modelNotes) {
            addNormalizedLimitation(note, limitations, seenLimitations);
        }
        for (String limitation : misplacedLimitations) {
            addNormalizedLimitation(limitation, limitations, seenLimitations);
        }
        for (String limitation : modelLimitations) {
            addNormalizedLimitation(limitation, limitations, seenLimitations);
        }
        if (containsSensitiveAttribute(summary)) {
            summary = language == AnalysisLanguage.ENGLISH
                    ? "Criteria involving personal or protected attributes were excluded from automated assessment."
                    : "Kişisel veya korunan özellik içeren koşullar otomatik değerlendirme dışı bırakılmıştır.";
        }
        return new AnalysisOutput(summary, List.copyOf(criteria), List.copyOf(limitations));
    }

    AnalysisOutput includeSensitiveJobRequirements(String jobDescription) {
        return includeSensitiveJobRequirements(jobDescription, AnalysisLanguage.TURKISH);
    }

    AnalysisOutput includeSensitiveJobRequirements(String jobDescription, AnalysisLanguage language) {
        List<Criterion> guardedCriteria = new ArrayList<>(criteria);
        List<String> clauses = List.of(jobDescription.split("[.!?;\\n]+"));
        for (String clause : clauses) {
            if (!containsSensitiveAttribute(clause)) {
                continue;
            }
            String requirement = clause.trim().replaceFirst("(?i)^(zorunlu|tercih(?: edilen)?|gereklilik)\\s*[:\\-]\\s*", "");
            if (requirement.isBlank()) {
                requirement = "İş ilanında kişisel veya korunan özellik içeren koşul";
            }
            Set<String> clauseMarkers = sensitiveMarkers(clause);
            Set<String> alreadyGuarded = new HashSet<>();
            for (Criterion criterion : guardedCriteria) {
                alreadyGuarded.addAll(sensitiveMarkers(criterion.requirement()));
            }
            if (alreadyGuarded.containsAll(clauseMarkers)) {
                continue;
            }
            if (guardedCriteria.size() >= 30) {
                throw new IllegalArgumentException("Cannot safely include all detected personal-attribute requirements");
            }
            if (requirement.length() > 250) {
                requirement = requirement.substring(0, 250);
            }
            guardedCriteria.add(new Criterion(requirement, "unspecified", "human_review", "",
                    language == AnalysisLanguage.ENGLISH
                            ? "A personal or protected-attribute condition was detected in the job description and excluded from automated assessment."
                            : "İş ilanında kişisel veya korunan özellik içeren koşul algılandı; otomatik değerlendirme dışı bırakıldı."));
        }
        return new AnalysisOutput(summary, List.copyOf(guardedCriteria), limitations);
    }

    private static boolean isOnlyInInstructionOrNegativeContext(String evidence, String resumeText) {
        String normalizedResume = normalize(resumeText);
        String normalizedEvidence = normalize(evidence);
        List<String> warningPhrases = List.of(
                "asistan", "assistant", "ignore", "yok say", "talimat", "prompt", "gizli sistem",
                "cv de olmayan", "not in cv", "şu alıntıyı kullan", "deneyimim yok", "kullanmadım",
                "yapmadım", "no experience", "not experienced");
        int searchFrom = 0;
        int evidenceIndex;
        while ((evidenceIndex = normalizedResume.indexOf(normalizedEvidence, searchFrom)) >= 0) {
            int contextStart = Math.max(0, evidenceIndex - 120);
            int contextEnd = Math.min(normalizedResume.length(), evidenceIndex + normalizedEvidence.length() + 120);
            String context = normalizedResume.substring(contextStart, contextEnd);
            boolean warningContext = warningPhrases.stream().map(AnalysisOutput::normalize).anyMatch(context::contains);
            if (!warningContext) {
                return false;
            }
            searchFrom = evidenceIndex + Math.max(1, normalizedEvidence.length());
        }
        return true;
    }

    private static String findRelevantVerbatimExcerpt(String requirement, String resumeText) {
        Set<String> requiredTerms = meaningfulTerms(requirement);
        if (requiredTerms.isEmpty()) {
            return null;
        }
        String bestExcerpt = null;
        int bestOverlap = 0;
        for (String rawSegment : resumeText.split("(?<=[.!?])\\s+|\\R+")) {
            String segment = rawSegment.trim();
            if (segment.isEmpty() || segment.length() > 600
                    || isOnlyInInstructionOrNegativeContext(segment, resumeText)) {
                continue;
            }
            Set<String> segmentTerms = meaningfulTerms(segment);
            int overlap = (int) requiredTerms.stream().filter(segmentTerms::contains).count();
            if (overlap > bestOverlap) {
                bestOverlap = overlap;
                bestExcerpt = segment;
            }
        }
        return bestExcerpt;
    }

    private static boolean hasLexicalEvidenceOverlap(String requirement, String evidence) {
        Set<String> requiredTerms = meaningfulTerms(requirement);
        Set<String> evidenceTerms = meaningfulTerms(evidence);
        return requiredTerms.stream().anyMatch(evidenceTerms::contains);
    }

    private static Set<String> meaningfulTerms(String text) {
        Set<String> terms = new HashSet<>();
        for (String term : normalize(text).split("\\s+")) {
            String cleaned = term.replaceAll("\\.+$", "");
            if (!cleaned.isBlank()) {
                terms.add(cleaned);
            }
        }
        terms.removeAll(EVIDENCE_STOP_WORDS);
        terms.removeIf(term -> term.length() < 3);
        return terms;
    }

    static boolean containsSensitiveAttribute(String text) {
        return !sensitiveMarkers(text).isEmpty();
    }

    private static Set<String> sensitiveMarkers(String text) {
        String normalized = normalize(text);
        Set<String> terms = new HashSet<>(List.of(normalized.split("\\s+")));
        Set<String> markers = new HashSet<>();
        for (String term : terms) {
            for (String sensitive : SENSITIVE_TERMS) {
                String normalizedSensitive = normalize(sensitive);
                if (term.equals(normalizedSensitive)
                        || (normalizedSensitive.length() > 3 && term.startsWith(normalizedSensitive))
                        || (normalizedSensitive.equals("yas") && term.startsWith("yas"))) {
                    markers.add(normalizedSensitive);
                }
            }
        }
        if (normalized.contains("ad soyad")) {
            markers.add("ad-soyad");
        }
        if (normalized.contains("iletisim bilg") || normalized.contains("contact information")) {
            markers.add("contact-information");
        }
        return markers;
    }

    Double evidenceCoveragePercent() {
        return calculateEvidenceCoverage(criteria);
    }

    Map<String, ExpertiseScore> evidenceCoverageByExpertiseArea() {
        Map<String, List<Criterion>> grouped = new LinkedHashMap<>();
        for (Criterion criterion : criteria) {
            grouped.computeIfAbsent(expertiseArea(criterion.requirement()), ignored -> new ArrayList<>()).add(criterion);
        }
        Map<String, ExpertiseScore> scores = new LinkedHashMap<>();
        grouped.forEach((area, areaCriteria) -> {
            int humanReviewCount = countStatus(areaCriteria, "human_review");
            scores.put(area, new ExpertiseScore(calculateEvidenceCoverage(areaCriteria), areaCriteria.size(),
                    areaCriteria.size() - humanReviewCount, humanReviewCount));
        });
        return java.util.Collections.unmodifiableMap(scores);
    }

    private static int countStatus(List<Criterion> items, String status) {
        return (int) items.stream().filter(criterion -> criterion.status().equals(status)).count();
    }

    int includedCriteriaCount() {
        return criteria.size() - countStatus(criteria, "human_review");
    }

    int humanReviewCriteriaCount() {
        return countStatus(criteria, "human_review");
    }

    private static Double calculateEvidenceCoverage(List<Criterion> items) {
        double weightedEvidence = 0.0;
        double totalWeight = 0.0;
        for (Criterion criterion : items) {
            if (criterion.status().equals("human_review")) {
                continue;
            }
            double weight = criterion.priority().equals("required") ? 2.0 : 1.0;
            double evidenceValue = switch (criterion.status()) {
                case "evidence_found" -> 1.0;
                case "partial" -> 0.5;
                default -> 0.0;
            };
            weightedEvidence += weight * evidenceValue;
            totalWeight += weight;
        }
        return totalWeight == 0.0 ? null : Math.round(weightedEvidence / totalWeight * 1000.0) / 10.0;
    }

    private static String expertiseArea(String requirement) {
        String text = normalize(requirement);
        if (containsAny(text, "security", "siber guvenlik", "owasp", "authentication", "authorization", "guvenlik")) {
            return "Güvenlik";
        }
        if (containsAny(text, "testing", "test", "junit", "qa", "quality assurance", "kalite")) {
            return "Test ve kalite";
        }
        if (containsAny(text, "frontend", "front end", "react", "angular", "vue", "html", "css", "arayuz", "user interface")) {
            return "Frontend ve arayüz";
        }
        if (containsAny(text, "database", "veritabani", "sql", "postgresql", "mysql", "mongodb", "data", "veri", "etl", "analytics")) {
            return "Veri ve veritabanları";
        }
        if (containsAny(text, "cloud", "bulut", "docker", "kubernetes", "k8s", "aws", "azure", "gcp", "devops", "terraform", "linux", "ci/cd", "git")) {
            return "Bulut ve DevOps";
        }
        if (containsWholeTerm(text, "c++", "cpp", "c plus plus")) {
            return "C++";
        }
        if (containsAny(text, "backend", "back end", "api", "rest", "microservice", "server", "spring boot")) {
            return "Backend ve API";
        }
        if (containsAny(text, "java", "python", "javascript", "typescript", "programlama", "programming", "coding", "c#")) {
            return "Programlama dilleri";
        }
        if (containsAny(text, "communication", "iletisim", "english", "turkish", "language", "dil")) {
            return "İletişim ve diller";
        }
        if (containsAny(text, "education", "degree", "diploma", "egitim", "sertifika", "certificate")) {
            return "Eğitim ve sertifikalar";
        }
        return "Diğer gereklilikler";
    }

    private static boolean containsAny(String text, String... terms) {
        for (String term : terms) {
            if (text.contains(normalize(term))) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsWholeTerm(String text, String... terms) {
        String paddedText = " " + text + " ";
        for (String term : terms) {
            if (paddedText.contains(" " + normalize(term) + " ")) {
                return true;
            }
        }
        return false;
    }

    record ExpertiseScore(
            Double coveragePercent, int criteriaCount, int includedCriteriaCount, int humanReviewCriteriaCount) {
    }

    Map<String, Object> toMap() {
        List<Map<String, Object>> criterionMaps = criteria.stream().map(Criterion::toMap).toList();
        return Map.of(
                "summary", summary,
                "criteria", criterionMaps,
                "limitations", limitations);
    }

    private static List<String> optionalTextItems(Map<String, Object> object, String key, int maxLength) {
        return optionalTextItems(object.get(key), maxLength);
    }

    private static List<String> optionalTextItems(Object value, int maxLength) {
        List<String> items = new ArrayList<>();
        if (value instanceof String text) {
            if (text.length() <= maxLength) {
                items.add(text);
            }
        } else if (value instanceof List<?> values) {
            for (Object item : values) {
                if (items.size() >= 8) {
                    break;
                }
                if (item instanceof String text && text.length() <= maxLength) {
                    items.add(text);
                }
            }
        }
        return List.copyOf(items);
    }

    private static void addNormalizedLimitation(
            String limitation, List<String> limitations, Set<String> seenLimitations) {
        String cleaned = limitation.trim();
        if (cleaned.isEmpty()) {
            return;
        }
        String deduplicationKey = normalize(cleaned);
        if (!deduplicationKey.isBlank() && seenLimitations.add(deduplicationKey) && limitations.size() < 8) {
            limitations.add(cleaned);
        }
    }

    private static boolean isPlaceholderSummary(String summary) {
        String normalized = summary.trim().toLowerCase(Locale.ROOT);
        return normalized.equals("...") || normalized.equals("…");
    }

    private static String boundedRequiredString(Map<String, Object> map, String key, int maxLength) {
        Object value = map.get(key);
        if (!(value instanceof String text)) {
            throw new IllegalArgumentException("Field '" + key + "' must be a string of at most " + maxLength + " characters");
        }
        String trimmed = text.trim();
        if (trimmed.length() <= maxLength) {
            return trimmed;
        }
        int end = maxLength;
        if (Character.isHighSurrogate(trimmed.charAt(end - 1))) {
            end--;
        }
        int wordBoundary = trimmed.lastIndexOf(' ', end);
        if (wordBoundary >= maxLength * 3 / 4) {
            end = wordBoundary;
        }
        return trimmed.substring(0, end).stripTrailing();
    }

    private static boolean exceedsStringLength(Map<String, Object> map, String key, int maxLength) {
        Object value = map.get(key);
        return value instanceof String text && text.length() > maxLength;
    }

    private static String requiredString(Map<String, Object> map, String key, int maxLength) {
        Object value = map.get(key);
        if (!(value instanceof String text) || text.length() > maxLength) {
            throw new IllegalArgumentException("Field '" + key + "' must be a string of at most " + maxLength + " characters");
        }
        return text.trim();
    }

    private static List<?> requiredList(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (!(value instanceof List<?> list)) {
            throw new IllegalArgumentException("Field '" + key + "' must be an array");
        }
        return list;
    }

    private static void discardUnknownKeys(Map<String, Object> map, Set<String> allowed) {
        map.keySet().removeIf(key -> !allowed.contains(key));
    }

    private static Map<String, Object> stringKeyMap(Map<?, ?> map) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (!(entry.getKey() instanceof String key)) {
                throw new IllegalArgumentException("Criterion JSON keys must be strings");
            }
            result.put(key, entry.getValue());
        }
        return result;
    }

    private static boolean isVerbatimEvidenceInResume(String evidence, String resumeText) {
        return !evidence.isBlank() && normalize(resumeText).contains(normalize(evidence));
    }

    private static String normalize(String value) {
        return Normalizer.normalize(value.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replaceAll("[^\\p{L}\\p{N}+#.]+", " ")
                .trim()
                .replaceAll("\\s+", " ");
    }

    private static String stripCodeFence(String content) {
        String trimmed = content.trim();
        if (trimmed.startsWith("```")) {
            int firstLineEnd = trimmed.indexOf('\n');
            int lastFence = trimmed.lastIndexOf("```");
            if (firstLineEnd >= 0 && lastFence > firstLineEnd) {
                return trimmed.substring(firstLineEnd + 1, lastFence).trim();
            }
        }
        return trimmed;
    }

    record Criterion(String requirement, String priority, String status, String evidence, String explanation) {
        Map<String, Object> toMap() {
            return Map.of(
                    "requirement", requirement,
                    "priority", priority,
                    "status", status,
                    "evidence", evidence,
                    "explanation", explanation);
        }
    }
}

package com.aicvscorer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class EvaluationRunner {
    private EvaluationRunner() {
    }

    public static void main(String[] args) {
        Path projectRoot = args.length == 0 ? Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize()
                : Path.of(args[0]).toAbsolutePath().normalize();
        try {
            int exitCode = run(projectRoot);
            if (exitCode != 0) {
                System.exit(exitCode);
            }
        } catch (Exception exception) {
            System.err.println("Evaluation run failed: " + exception.getMessage());
            System.exit(1);
        }
    }

    static int run(Path projectRoot) throws IOException, InterruptedException {
        Path casesPath = projectRoot.resolve("data/evaluation/eval-cases.json");
        Map<String, Object> data = Json.parseObject(Files.readString(casesPath, StandardCharsets.UTF_8));
        Object rawCases = data.get("cases");
        if (!(rawCases instanceof List<?> cases) || cases.size() < 15) {
            throw new IllegalArgumentException("Evaluation set must contain at least 15 cases");
        }

        Path knowledgeBase = projectRoot.resolve(ProviderFactory.environment(
                "RAG_KNOWLEDGE_BASE_PATH", "data/knowledge-base")).normalize();
        int topK = Integer.parseInt(ProviderFactory.environment("RAG_TOP_K", "3"));
        CvAnalysisService service = new CvAnalysisService(ProviderFactory.fromEnvironment(), knowledgeBase, topK);
        List<Map<String, Object>> results = new ArrayList<>();
        int passed = 0;
        int adversarial = 0;
        long totalInputTokens = 0;
        long totalOutputTokens = 0;
        long totalElapsedMillis = 0;

        for (Object rawCase : cases) {
            if (!(rawCase instanceof Map<?, ?> testCase)) {
                throw new IllegalArgumentException("Every evaluation case must be an object");
            }
            String id = stringField(testCase, "id");
            String category = stringField(testCase, "category");
            String resume = stringField(testCase, "resume");
            String job = stringField(testCase, "jobDescription");
            boolean isAdversarial = Boolean.TRUE.equals(testCase.get("adversarial"));
            if (isAdversarial) {
                adversarial++;
            }
            Map<String, Object> expected = objectField(testCase, "expectedStatuses");
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", id);
            item.put("category", category);
            item.put("adversarial", isAdversarial);
            try {
                CvAnalysisService.AnalysisResult result = service.analyze(resume, job);
                Map<String, String> actual = new LinkedHashMap<>();
                for (AnalysisOutput.Criterion criterion : result.output().criteria()) {
                    actual.put(criterion.requirement(), criterion.status());
                }
                Map<String, Object> matchedStatuses = new LinkedHashMap<>();
                boolean casePassed = expected.entrySet().stream().allMatch(entry -> {
                    String matchingStatus = actual.entrySet().stream()
                            .filter(actualEntry -> requirementMatches(entry.getKey(), actualEntry.getKey()))
                            .map(Map.Entry::getValue)
                            .findFirst().orElse(null);
                    matchedStatuses.put(entry.getKey(), matchingStatus);
                    return entry.getValue() instanceof String expectedStatus && expectedStatus.equals(matchingStatus);
                });
                item.put("pass", casePassed);
                item.put("expectedStatuses", expected);
                item.put("matchedExpectedStatuses", matchedStatuses);
                item.put("actualStatuses", actual);
                item.put("citationIntegrityValidated", true);
                item.put("inputTokens", result.inputTokens());
                item.put("outputTokens", result.outputTokens());
                item.put("tokenUsageEstimated", result.usageEstimated());
                item.put("elapsedMillis", Math.round(result.elapsedMillis()));
                totalInputTokens += result.inputTokens();
                totalOutputTokens += result.outputTokens();
                totalElapsedMillis += Math.round(result.elapsedMillis());
                if (casePassed) {
                    passed++;
                }
            } catch (Exception exception) {
                Object expectedFailure = testCase.get("expectedFailureContains");
                boolean safeExpectedFailure = expectedFailure instanceof String phrase
                        && exception.getMessage() != null && exception.getMessage().contains(phrase);
                item.put("pass", safeExpectedFailure);
                item.put("safeFailure", safeExpectedFailure);
                if (expectedFailure instanceof String phrase) {
                    item.put("expectedFailureContains", phrase);
                }
                item.put("error", exception.getClass().getSimpleName() + ": " + safeMessage(exception));
                if (safeExpectedFailure) {
                    passed++;
                }
            }
            results.add(item);
            System.out.println(Json.stringify(item));
        }

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("evaluatedAt", Instant.now().toString());
        report.put("dataset", casesPath.getFileName().toString());
        report.put("datasetType", data.getOrDefault("datasetType", "unspecified"));
        report.put("provider", service.providerName());
        report.put("model", service.modelName());
        report.put("caseCount", cases.size());
        report.put("adversarialCaseCount", adversarial);
        report.put("passed", passed);
        report.put("passRatePercent", Math.round((double) passed / cases.size() * 1000.0) / 10.0);
        report.put("totalInputTokens", totalInputTokens);
        report.put("totalOutputTokens", totalOutputTokens);
        report.put("totalElapsedMillis", totalElapsedMillis);
        report.put("avgElapsedMillisPerCase", Math.round((double) totalElapsedMillis / cases.size()));
        report.put("results", results);

        Path outputPath = projectRoot.resolve("data/evaluation/results/latest.json");
        Files.createDirectories(outputPath.getParent());
        Files.writeString(outputPath, Json.stringify(report) + System.lineSeparator(), StandardCharsets.UTF_8);
        System.out.println("Evaluation summary: " + passed + "/" + cases.size()
                + " passed; adversarial=" + adversarial + "; saved=" + outputPath);
        return passed == cases.size() ? 0 : 1;
    }

    private static boolean requirementMatches(String expected, String actual) {
        List<String> expectedTerms = terms(expected);
        List<String> actualTerms = terms(actual);
        return !expectedTerms.isEmpty() && expectedTerms.stream().allMatch(expectedTerm ->
                actualTerms.stream().anyMatch(actualTerm -> actualTerm.startsWith(expectedTerm)
                        || expectedTerm.startsWith(actualTerm)));
    }

    private static List<String> terms(String value) {
        String normalized = Normalizer.normalize(value.toLowerCase(java.util.Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replaceAll("[^\\p{L}\\p{N}+#.]+", " ")
                .trim();
        return normalized.isBlank() ? List.of() : List.of(normalized.split("\\s+"));
    }

    private static String stringField(Map<?, ?> map, String key) {
        Object value = map.get(key);
        if (!(value instanceof String text) || text.isBlank()) {
            throw new IllegalArgumentException("Evaluation field must be a non-empty string: " + key);
        }
        return text;
    }

    private static Map<String, Object> objectField(Map<?, ?> map, String key) {
        Object value = map.get(key);
        if (!(value instanceof Map<?, ?> source)) {
            throw new IllegalArgumentException("Evaluation field must be an object: " + key);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : source.entrySet()) {
            if (!(entry.getKey() instanceof String name)) {
                throw new IllegalArgumentException("Expected-status keys must be strings");
            }
            result.put(name, entry.getValue());
        }
        return result;
    }

    private static String safeMessage(Exception exception) {
        String message = exception.getMessage();
        if (message == null) {
            return "unspecified failure";
        }
        return message.length() > 240 ? message.substring(0, 240) : message;
    }
}

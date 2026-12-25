package com.aicvscorer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

final class RagIndex {
    private static final Set<String> STOP_WORDS = Set.of(
            "ve", "veya", "ile", "için", "gibi", "bu", "bir", "da", "de", "olan", "olarak",
            "the", "and", "or", "with", "for", "this", "that", "from", "are", "is", "in", "of");

    private final List<Reference> references;
    private final Map<String, Integer> documentFrequency;

    private RagIndex(List<Reference> references, Map<String, Integer> documentFrequency) {
        this.references = List.copyOf(references);
        this.documentFrequency = Map.copyOf(documentFrequency);
    }

    static RagIndex load(Path directory) throws IOException {
        if (!Files.isDirectory(directory)) {
            throw new IOException("Knowledge-base directory not found: " + directory.toAbsolutePath());
        }

        List<Path> files;
        try (Stream<Path> paths = Files.list(directory)) {
            files = paths
                    .filter(Files::isRegularFile)
                    .filter(RagIndex::isTextReference)
                    .sorted()
                    .toList();
        }
        if (files.isEmpty()) {
            throw new IOException("No .md or .txt reference files found in " + directory.toAbsolutePath());
        }

        List<Reference> references = new ArrayList<>();
        Map<String, Integer> documentFrequency = new HashMap<>();
        for (Path file : files) {
            String text = Files.readString(file, StandardCharsets.UTF_8).trim();
            if (text.isEmpty()) {
                throw new IOException("Reference file is empty: " + file);
            }
            Map<String, Integer> termFrequency = termFrequency(text);
            termFrequency.keySet().forEach(term -> documentFrequency.merge(term, 1, Integer::sum));
            references.add(new Reference(file.getFileName().toString(), text, termFrequency));
        }
        return new RagIndex(references, documentFrequency);
    }

    List<RetrievedReference> retrieve(String query, int topK) {
        Map<String, Integer> queryFrequency = termFrequency(query);
        if (queryFrequency.isEmpty()) {
            return List.of();
        }
        List<RetrievedReference> results = references.stream()
                .map(reference -> new RetrievedReference(reference.source(), reference.text(),
                        cosine(queryFrequency, reference.termFrequency())))
                .filter(reference -> reference.similarity() > 0.0)
                .sorted(Comparator.comparingDouble(RetrievedReference::similarity).reversed())
                .limit(topK)
                .toList();
        return results;
    }

    private double cosine(Map<String, Integer> query, Map<String, Integer> document) {
        Map<String, Double> queryVector = tfIdf(query);
        Map<String, Double> documentVector = tfIdf(document);
        double dot = 0.0;
        double queryMagnitude = 0.0;
        double documentMagnitude = 0.0;
        for (double value : queryVector.values()) {
            queryMagnitude += value * value;
        }
        for (double value : documentVector.values()) {
            documentMagnitude += value * value;
        }
        for (Map.Entry<String, Double> term : queryVector.entrySet()) {
            dot += term.getValue() * documentVector.getOrDefault(term.getKey(), 0.0);
        }
        if (queryMagnitude == 0.0 || documentMagnitude == 0.0) {
            return 0.0;
        }
        return dot / (Math.sqrt(queryMagnitude) * Math.sqrt(documentMagnitude));
    }

    private Map<String, Double> tfIdf(Map<String, Integer> terms) {
        Map<String, Double> result = new HashMap<>();
        for (Map.Entry<String, Integer> term : terms.entrySet()) {
            int df = documentFrequency.getOrDefault(term.getKey(), 0);
            double idf = Math.log(1.0 + (double) references.size() / (1.0 + df));
            result.put(term.getKey(), term.getValue() * idf);
        }
        return result;
    }

    private static Map<String, Integer> termFrequency(String text) {
        String normalized = Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        Map<String, Integer> frequencies = new HashMap<>();
        for (String token : normalized.split("[^\\p{L}\\p{N}+#.]+")) {
            if (token.length() > 1 && !STOP_WORDS.contains(token)) {
                frequencies.merge(token, 1, Integer::sum);
            }
        }
        return frequencies;
    }

    private static boolean isTextReference(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".md") || name.endsWith(".txt");
    }

    record RetrievedReference(String source, String text, double similarity) {
    }

    private record Reference(String source, String text, Map<String, Integer> termFrequency) {
    }
}

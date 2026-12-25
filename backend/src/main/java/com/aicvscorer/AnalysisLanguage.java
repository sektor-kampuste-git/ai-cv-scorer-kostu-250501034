package com.aicvscorer;

import java.nio.file.Path;
import java.util.Locale;

/** Shared English/Turkish choice used separately for CV/report and job-description language. */
enum AnalysisLanguage {
    ENGLISH("en", "English"),
    TURKISH("tr", "Türkçe");

    private final String directoryName;
    private final String displayName;

    AnalysisLanguage(String directoryName, String displayName) {
        this.directoryName = directoryName;
        this.displayName = displayName;
    }

    String directoryName() {
        return directoryName;
    }

    Path knowledgeBasePath(Path knowledgeBaseRoot) {
        return knowledgeBaseRoot.resolve(directoryName);
    }

    static AnalysisLanguage parse(String value) {
        String normalized = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "en", "english" -> ENGLISH;
            case "tr", "turkish", "türkçe", "turkce" -> TURKISH;
            default -> throw new IllegalArgumentException("Language must be English or Turkish");
        };
    }

    @Override
    public String toString() {
        return displayName;
    }
}

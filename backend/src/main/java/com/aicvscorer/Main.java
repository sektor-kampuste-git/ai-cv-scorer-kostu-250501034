package com.aicvscorer;

import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        Path projectRoot = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        try {
            if (args.length == 0 || contains(args, "--gui")) {
                if (GraphicsEnvironment.isHeadless()) {
                    throw new IllegalStateException("A desktop environment is required to open the panel");
                }
                CvAnalysisService service = createService(projectRoot);
                SwingUtilities.invokeLater(() -> new CvScorerWindow(projectRoot, service).setVisible(true));
                return;
            }
            if (contains(args, "--help") || contains(args, "-h")) {
                printUsage();
                return;
            }

            Options options = parseArguments(args);
            String resume = readResume(options.resumePath());
            String jobDescription = readTextFile(resolve(projectRoot, options.jobPath()));
            CvAnalysisService.AnalysisResult result = createService(projectRoot)
                    .analyze(resume, jobDescription, options.language(), options.jobLanguage());
            printResult(result);
        } catch (IllegalArgumentException | IOException exception) {
            String message = exception.getMessage();
            if (message == null || message.isBlank()) {
                message = "No details available (" + exception.getClass().getSimpleName() + ")";
            }
            System.err.println("Input/configuration error: " + message);
            printUsage();
            System.exit(2);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            System.err.println("The local model request was interrupted.");
            System.exit(1);
        } catch (Exception exception) {
            Throwable cause = exception.getCause() == null ? exception : exception.getCause();
            System.err.println("Could not run the analysis: " + cause.getMessage());
            System.err.println("Check the configured AI provider, model, credentials, and quota.");
            System.exit(1);
        }
    }

    private static CvAnalysisService createService(Path projectRoot) {
        Path knowledgeBasePath = resolve(projectRoot,
                Path.of(ProviderFactory.environment("RAG_KNOWLEDGE_BASE_PATH", "data/knowledge-base")));
        int topK = parseTopK(ProviderFactory.environment("RAG_TOP_K", "3"));
        return new CvAnalysisService(ProviderFactory.fromEnvironment(), knowledgeBasePath, topK);
    }

    private static String readResume(Path path) throws IOException {
        Path resolvedPath = resolve(Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize(), path);
        if (resolvedPath.getFileName().toString().toLowerCase().endsWith(".pdf")) {
            return PdfTextExtractor.extract(resolvedPath);
        }
        return readTextFile(resolvedPath);
    }

    private static String readTextFile(Path path) throws IOException {
        Path resolvedPath = resolve(Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize(), path);
        if (!Files.isRegularFile(resolvedPath)) {
            throw new IllegalArgumentException("File not found: " + resolvedPath);
        }
        String content = Files.readString(resolvedPath, StandardCharsets.UTF_8).trim();
        if (content.isEmpty()) {
            throw new IllegalArgumentException("File is empty: " + resolvedPath);
        }
        return content;
    }

    private static Options parseArguments(String[] args) {
        Path resumePath = null;
        Path jobPath = null;
        AnalysisLanguage language = AnalysisLanguage.ENGLISH;
        AnalysisLanguage jobLanguage = AnalysisLanguage.ENGLISH;
        for (int index = 0; index < args.length; index++) {
            String argument = args[index];
            int equalsIndex = argument.indexOf('=');
            String option = equalsIndex < 0 ? argument : argument.substring(0, equalsIndex);
            String value;
            if (equalsIndex >= 0) {
                value = argument.substring(equalsIndex + 1);
            } else {
                if (index + 1 >= args.length || args[index + 1].startsWith("--")) {
                    throw new IllegalArgumentException("Missing value for " + option);
                }
                value = args[++index];
            }
            if (value.isBlank()) {
                throw new IllegalArgumentException("Missing value for " + option);
            }
            switch (option) {
                case "--resume" -> resumePath = Path.of(value);
                case "--job" -> jobPath = Path.of(value);
                case "--language" -> language = AnalysisLanguage.parse(value);
                case "--job-language" -> jobLanguage = AnalysisLanguage.parse(value);
                default -> throw new IllegalArgumentException("Unknown option: " + option);
            }
        }
        if (resumePath == null || jobPath == null) {
            throw new IllegalArgumentException("Both --resume and --job are required");
        }
        return new Options(resumePath, jobPath, language, jobLanguage);
    }

    private static Path resolve(Path root, Path path) {
        return (path.isAbsolute() ? path : root.resolve(path)).normalize();
    }

    private static int parseTopK(String value) {
        try {
            int topK = Integer.parseInt(value);
            if (topK < 1) {
                throw new IllegalArgumentException("RAG_TOP_K must be at least 1");
            }
            return topK;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("RAG_TOP_K must be a positive integer", exception);
        }
    }


    private static boolean contains(String[] values, String expected) {
        for (String value : values) {
            if (expected.equals(value)) {
                return true;
            }
        }
        return false;
    }

    private static void printResult(CvAnalysisService.AnalysisResult result) {
        System.out.println("Retrieved RAG sources: " + String.join(", ", result.referenceSources()));
        System.out.println("\n" + result.report());
    }

    private static void printUsage() {
        System.out.println("AI CV Scorer");
        System.out.println("GUI: .\\run.ps1 (PowerShell) or bash ./run.sh");
        System.out.println("CLI: .\\run.ps1 -CommandLine -Resume data/samples/resume-tr.txt -JobDescription data/samples/job-description.txt -Language Turkish -JobLanguage English");
        System.out.println("     bash ./run.sh -CommandLine -Resume data/samples/resume-tr.txt -JobDescription data/samples/job-description.txt -Language Turkish -JobLanguage English");
        System.out.println("Language selects CV/report language; JobLanguage selects job-description language and RAG corpus.");
        System.out.println("The resume may be a selectable-text PDF or a UTF-8 text file.");
    }

    private record Options(
            Path resumePath, Path jobPath, AnalysisLanguage language, AnalysisLanguage jobLanguage) {
    }
}

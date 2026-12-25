package com.aicvscorer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;

final class CvScorerWindow extends JFrame {
    private final Path projectRoot;
    private final CvAnalysisService analysisService;
    private final JTextField resumePathField = new JTextField();
    private final JComboBox<AnalysisLanguage> cvLanguageSelector = new JComboBox<>(AnalysisLanguage.values());
    private final JComboBox<AnalysisLanguage> jobLanguageSelector = new JComboBox<>(AnalysisLanguage.values());
    private final JTextArea jobDescriptionArea = new JTextArea(9, 80);
    private final JTextArea reportArea = new JTextArea();
    private final JLabel statusLabel = new JLabel("Choose a CV and paste a job description or select a sample.");
    private final JLabel sampleJobLabel = new JLabel("No sample selected.");
    private final JLabel reportStatusLabel = new JLabel("Review all evidence manually; this is not a hiring decision.");
    private final JButton analyzeButton = new JButton("Analyze locally");
    private final CardLayout screenLayout = new CardLayout();
    private final JPanel screenPanel = new JPanel(screenLayout);
    private Path selectedResumePath;
    private List<Path> sampleCvFiles = List.of();
    private int sampleCvIndex = -1;
    private List<Path> sampleJobDescriptions = List.of();
    private AnalysisLanguage sampleJobLanguage;
    private int sampleJobIndex = -1;

    CvScorerWindow(Path projectRoot, CvAnalysisService analysisService) {
        super("AI CV Scorer — Evidence Review");
        this.projectRoot = projectRoot;
        this.analysisService = analysisService;
        buildWindow();
    }

    private void buildWindow() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(760, 620));
        setSize(1000, 780);
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JLabel heading = new JLabel("CV and job-description comparison");
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 20f));
        root.add(heading, BorderLayout.NORTH);

        JPanel inputs = new JPanel(new BorderLayout(8, 8));
        inputs.setBorder(BorderFactory.createTitledBorder("Input documents"));

        JPanel pdfRow = new JPanel(new BorderLayout(8, 0));
        resumePathField.setEditable(false);
        resumePathField.setText("No CV file selected");
        JButton previousCvButton = new JButton("Previous CV");
        previousCvButton.setToolTipText("Load the previous CV example from data/samples.");
        previousCvButton.addActionListener(event -> navigateSampleCv(-1));
        JButton nextCvButton = new JButton("Next CV");
        nextCvButton.setToolTipText("Load the next CV example from data/samples.");
        nextCvButton.addActionListener(event -> navigateSampleCv(1));
        JButton choosePdfButton = new JButton("Choose CV (PDF or TXT)...");
        choosePdfButton.addActionListener(event -> chooseCvFile());
        JPanel pdfButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        pdfButtons.add(previousCvButton);
        pdfButtons.add(nextCvButton);
        pdfButtons.add(choosePdfButton);
        pdfRow.add(resumePathField, BorderLayout.CENTER);
        pdfRow.add(pdfButtons, BorderLayout.EAST);

        JPanel jobPanel = new JPanel(new BorderLayout(6, 6));
        JPanel jobHeader = new JPanel(new BorderLayout());
        jobHeader.add(new JLabel("Job description (select a TXT, paste text, or use Previous/Next samples)"), BorderLayout.WEST);
        JButton previousJobButton = new JButton("Previous sample");
        previousJobButton.setToolTipText("Load the previous sample job description.");
        previousJobButton.addActionListener(event -> navigateSampleJob(-1));
        JButton nextJobButton = new JButton("Next sample");
        nextJobButton.setToolTipText("Load the next sample job description.");
        nextJobButton.addActionListener(event -> navigateSampleJob(1));
        JButton chooseJobButton = new JButton("Choose .txt file...");
        chooseJobButton.addActionListener(event -> chooseJobDescriptionFile());
        JPanel jobButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        jobButtons.add(previousJobButton);
        jobButtons.add(nextJobButton);
        jobButtons.add(chooseJobButton);
        jobHeader.add(jobButtons, BorderLayout.EAST);
        JPanel jobHeading = new JPanel(new BorderLayout(4, 4));
        jobHeading.add(jobHeader, BorderLayout.NORTH);
        jobHeading.add(sampleJobLabel, BorderLayout.SOUTH);
        jobDescriptionArea.setLineWrap(true);
        jobDescriptionArea.setWrapStyleWord(true);
        jobPanel.add(jobHeading, BorderLayout.NORTH);
        jobPanel.add(new JScrollPane(jobDescriptionArea), BorderLayout.CENTER);

        JPanel languageRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        languageRow.add(new JLabel("CV/report language:"));
        cvLanguageSelector.setToolTipText("Select the CV language and desired report language.");
        languageRow.add(cvLanguageSelector);
        languageRow.add(new JLabel("Job-description language:"));
        jobLanguageSelector.setToolTipText("Select the job-description language; this selects its RAG corpus.");
        languageRow.add(jobLanguageSelector);
        JPanel cvPanel = new JPanel(new BorderLayout(6, 6));
        cvPanel.add(languageRow, BorderLayout.NORTH);
        cvPanel.add(pdfRow, BorderLayout.CENTER);

        jobPanel.add(new JLabel("<html><small>Fictional UTF-8 TXT samples include Junior Java, Data Analyst, Sales Operations, and Project Coordinator roles.<br>"
                + "Previous/Next cycles through the selected language. You can paste a custom description or choose a UTF-8 TXT file.</small></html>"),
                BorderLayout.SOUTH);
        inputs.add(cvPanel, BorderLayout.NORTH);
        inputs.add(jobPanel, BorderLayout.CENTER);

        JPanel inputScreen = new JPanel(new BorderLayout(10, 10));
        inputScreen.add(inputs, BorderLayout.CENTER);
        JPanel inputFooter = new JPanel(new BorderLayout(8, 0));
        inputFooter.add(statusLabel, BorderLayout.CENTER);
        analyzeButton.addActionListener(event -> analyzeSelectedFiles());
        inputFooter.add(analyzeButton, BorderLayout.EAST);
        inputScreen.add(inputFooter, BorderLayout.SOUTH);
        screenPanel.add(inputScreen, "input");

        JPanel results = new JPanel(new BorderLayout(6, 6));
        results.setBorder(BorderFactory.createTitledBorder("Analysis report"));
        reportArea.setEditable(false);
        reportArea.setLineWrap(true);
        reportArea.setWrapStyleWord(true);
        reportArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        reportArea.setText("Review all evidence manually; this tool does not make hiring decisions.");
        results.add(new JScrollPane(reportArea), BorderLayout.CENTER);

        JPanel reportScreen = new JPanel(new BorderLayout(8, 8));
        reportScreen.add(results, BorderLayout.CENTER);
        JPanel reportFooter = new JPanel(new BorderLayout(8, 0));
        reportFooter.add(reportStatusLabel, BorderLayout.CENTER);
        JButton backButton = new JButton("Back to file selection");
        backButton.addActionListener(event -> {
            screenLayout.show(screenPanel, "input");
            statusLabel.setText("Update the CV or job description, then analyze again.");
        });
        reportFooter.add(backButton, BorderLayout.EAST);
        reportScreen.add(reportFooter, BorderLayout.SOUTH);
        screenPanel.add(reportScreen, "report");

        root.add(screenPanel, BorderLayout.CENTER);
        setContentPane(root);
    }

    private void chooseCvFile() {
        JFileChooser chooser = new JFileChooser(projectRoot.resolve("data/samples").toFile());
        chooser.setDialogTitle("Select a CV PDF or UTF-8 text file");
        chooser.setFileFilter(new FileNameExtensionFilter("CV documents (*.pdf, *.txt)", "pdf", "txt"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            selectedResumePath = chooser.getSelectedFile().toPath();
            resumePathField.setText(selectedResumePath.toString());
            statusLabel.setText(selectedResumePath.toString().toLowerCase(Locale.ROOT).endsWith(".pdf")
                    ? "Selected PDF. It must contain selectable text; scanned-image OCR is not included."
                    : "Selected UTF-8 CV text file.");
        }
    }

    private void navigateSampleCv(int direction) {
        try {
            if (sampleCvFiles.isEmpty()) {
                sampleCvFiles = findSampleCvFiles();
                sampleCvIndex = direction > 0 ? -1 : 0;
            }
            if (sampleCvFiles.isEmpty()) {
                statusLabel.setText("No PDF or resume TXT examples were found in data/samples.");
                return;
            }
            sampleCvIndex = Math.floorMod(sampleCvIndex + direction, sampleCvFiles.size());
            Path sampleCv = sampleCvFiles.get(sampleCvIndex);
            if (sampleCv.getFileName().toString().equalsIgnoreCase("example-resume.pdf")
                    && !Files.isRegularFile(sampleCv)) {
                String sampleText = Files.readString(projectRoot.resolve("data/samples/resume.txt"), StandardCharsets.UTF_8);
                PdfTextExtractor.createExamplePdf(sampleCv, sampleText);
            }
            selectedResumePath = sampleCv;
            resumePathField.setText(sampleCv.toString());
            statusLabel.setText("Loaded CV sample " + (sampleCvIndex + 1) + "/" + sampleCvFiles.size()
                    + ": " + sampleCv.getFileName());
        } catch (IOException exception) {
            showError("Could not load the CV sample", exception);
        }
    }

    private List<Path> findSampleCvFiles() throws IOException {
        Path samplesDirectory = projectRoot.resolve("data/samples");
        List<Path> files = new ArrayList<>();
        try (var entries = Files.list(samplesDirectory)) {
            files.addAll(entries
                    .filter(Files::isRegularFile)
                    .filter(path -> {
                        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
                        return name.endsWith(".pdf") || (name.startsWith("resume") && name.endsWith(".txt"));
                    })
                    .toList());
        }
        Path generatedPdf = samplesDirectory.resolve("example-resume.pdf");
        if (!files.contains(generatedPdf)) {
            files.add(generatedPdf);
        }
        files.sort(Comparator.comparing(path -> path.getFileName().toString()));
        return List.copyOf(files);
    }

    private void chooseJobDescriptionFile() {
        JFileChooser chooser = new JFileChooser(projectRoot.resolve("data/samples").toFile());
        chooser.setDialogTitle("Select a UTF-8 job-description text file");
        chooser.setFileFilter(new FileNameExtensionFilter("Text files (*.txt)", "txt"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            Path selectedFile = chooser.getSelectedFile().toPath();
            try {
                String description = Files.readString(selectedFile, StandardCharsets.UTF_8).trim();
                if (description.isEmpty()) {
                    throw new IOException("The selected job-description file is empty.");
                }
                jobDescriptionArea.setText(description);
                jobDescriptionArea.setCaretPosition(0);
                sampleJobLabel.setText("File: " + selectedFile.getFileName());
                statusLabel.setText("Loaded job description from TXT file.");
            } catch (IOException exception) {
                showError("Could not read the job description", exception);
            }
        }
    }

    private void navigateSampleJob(int direction) {
        AnalysisLanguage language = (AnalysisLanguage) jobLanguageSelector.getSelectedItem();
        if (language == null) {
            statusLabel.setText("Select a job-description language first.");
            return;
        }
        try {
            if (sampleJobLanguage != language || sampleJobDescriptions.isEmpty()) {
                sampleJobDescriptions = sampleJobPaths(language);
                sampleJobLanguage = language;
                sampleJobIndex = direction > 0 ? -1 : 0;
            }
            if (sampleJobDescriptions.isEmpty()) {
                statusLabel.setText("No sample job descriptions are available for this language.");
                return;
            }
            sampleJobIndex = Math.floorMod(sampleJobIndex + direction, sampleJobDescriptions.size());
            Path sampleJob = sampleJobDescriptions.get(sampleJobIndex);
            String description = Files.readString(sampleJob, StandardCharsets.UTF_8).trim();
            if (description.isEmpty()) {
                throw new IOException("The selected sample job description is empty.");
            }
            jobDescriptionArea.setText(description);
            jobDescriptionArea.setCaretPosition(0);
            sampleJobLabel.setText("Sample " + (sampleJobIndex + 1) + "/" + sampleJobDescriptions.size()
                    + ": " + sampleJobTitle(sampleJob));
            statusLabel.setText("Loaded sample job description. Edit it if needed.");
        } catch (IOException exception) {
            showError("Could not load the sample job description", exception);
        }
    }

    private List<Path> sampleJobPaths(AnalysisLanguage language) throws IOException {
        Path samplesRoot = projectRoot.resolve("data/samples");
        List<Path> samples = new ArrayList<>();
        samples.add(samplesRoot.resolve(language == AnalysisLanguage.TURKISH
                ? "job-description-tr.txt" : "job-description.txt"));
        Path languageDirectory = samplesRoot.resolve("job-descriptions").resolve(language.directoryName());
        if (Files.isDirectory(languageDirectory)) {
            try (var paths = Files.list(languageDirectory)) {
                samples.addAll(paths
                        .filter(Files::isRegularFile)
                        .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".txt"))
                        .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                        .toList());
            }
        }
        return List.copyOf(samples);
    }

    private String sampleJobTitle(Path sampleJob) {
        String fileName = sampleJob.getFileName().toString();
        String baseName = fileName.substring(0, fileName.length() - ".txt".length());
        return switch (baseName) {
            case "job-description", "job-description-tr" -> "Junior Java Developer";
            case "data-analyst" -> sampleJobLanguage == AnalysisLanguage.TURKISH ? "Veri Analisti" : "Data Analyst";
            case "sales-operations-analyst" -> sampleJobLanguage == AnalysisLanguage.TURKISH
                    ? "Satış Operasyonları Analisti" : "Sales Operations Analyst";
            case "project-coordinator" -> sampleJobLanguage == AnalysisLanguage.TURKISH
                    ? "Proje Koordinatörü" : "Project Coordinator";
            default -> baseName.replace('-', ' ');
        };
    }

    private void analyzeSelectedFiles() {
        if (!analysisService.providerName().equals("ollama")) {
            int consent = JOptionPane.showConfirmDialog(this,
                    "The configured external AI provider will receive the CV text and job description. "
                            + "Do not continue with personal or unapproved data. Continue?",
                    "External provider privacy notice", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (consent != JOptionPane.YES_OPTION) {
                return;
            }
        }
        if (selectedResumePath == null) {
            JOptionPane.showMessageDialog(this, "Choose a CV PDF/TXT or load the selected-language sample first.",
                    "CV file required", JOptionPane.WARNING_MESSAGE);
            return;
        }
        String jobDescription = jobDescriptionArea.getText().trim();
        if (jobDescription.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Enter or load a job description first.",
                    "Job description required", JOptionPane.WARNING_MESSAGE);
            return;
        }

        Path resumeToAnalyze = selectedResumePath;
        AnalysisLanguage selectedCvLanguage = (AnalysisLanguage) cvLanguageSelector.getSelectedItem();
        AnalysisLanguage selectedJobLanguage = (AnalysisLanguage) jobLanguageSelector.getSelectedItem();
        if (selectedCvLanguage == null || selectedJobLanguage == null) {
            JOptionPane.showMessageDialog(this, "Select the CV and job-description languages before analysis.",
                    "Language required", JOptionPane.WARNING_MESSAGE);
            return;
        }
        analyzeButton.setEnabled(false);
        statusLabel.setText("Extracting CV text, retrieving " + selectedJobLanguage + " references, and querying "
                + analysisService.providerName() + "...");
        reportArea.setText("");

        new SwingWorker<CvAnalysisService.AnalysisResult, Void>() {
            @Override
            protected CvAnalysisService.AnalysisResult doInBackground() throws Exception {
                String resume = readResumeFile(resumeToAnalyze);
                return analysisService.analyze(resume, jobDescription, selectedCvLanguage, selectedJobLanguage);
            }

            @Override
            protected void done() {
                analyzeButton.setEnabled(true);
                try {
                    CvAnalysisService.AnalysisResult result = get();
                    String sources = result.referenceSources().isEmpty()
                            ? (selectedCvLanguage == AnalysisLanguage.ENGLISH
                                    ? "No references retrieved" : "İlgili kaynak bulunamadı")
                            : String.join(", ", result.referenceSources());
                    reportArea.setText((selectedCvLanguage == AnalysisLanguage.ENGLISH
                            ? "RAG references: " : "RAG kaynakları: ") + sources + "\n\n" + result.report());
                    reportArea.setCaretPosition(0);
                    reportStatusLabel.setText("Analysis complete. Verify evidence manually; this is not a hiring decision.");
                    screenLayout.show(screenPanel, "report");
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    statusLabel.setText("Analysis interrupted.");
                } catch (ExecutionException exception) {
                    Throwable cause = exception.getCause() == null ? exception : exception.getCause();
                    showError("Analysis failed", cause);
                }
            }
        }.execute();
    }

    private static String readResumeFile(Path path) throws IOException {
        String fileName = path.getFileName().toString().toLowerCase(Locale.ROOT);
        String text;
        if (fileName.endsWith(".pdf")) {
            text = PdfTextExtractor.extract(path);
        } else if (fileName.endsWith(".txt")) {
            text = Files.readString(path, StandardCharsets.UTF_8).trim();
            if (text.isEmpty()) {
                throw new IOException("The selected CV text file is empty.");
            }
            if (text.length() > 40_000) {
                throw new IOException("The CV text exceeds the 40,000 character demo limit.");
            }
        } else {
            throw new IOException("Choose a PDF or UTF-8 TXT CV.");
        }
        return text;
    }

    private void showError(String title, Throwable error) {
        String message = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
        if (message.startsWith("Evidence must be a verbatim excerpt from the CV")) {
            message = "No report was generated because the model's evidence quote could not be verified in the text extracted from the CV."
                    + " The app stopped rather than presenting unverified evidence.\n\n"
                    + "Try a selectable-text PDF (scanned PDFs are not supported), or load the fictional example PDF. "
                    + "If it keeps happening, check that the CV text is readable and try the analysis again with a different model.\n\n"
                    + "Technical detail: " + message;
        }
        statusLabel.setText(title + ". See the error message.");
        JOptionPane.showMessageDialog(this, message, title, JOptionPane.ERROR_MESSAGE);
    }
}

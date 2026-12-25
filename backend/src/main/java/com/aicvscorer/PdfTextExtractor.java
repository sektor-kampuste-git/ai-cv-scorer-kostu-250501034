package com.aicvscorer;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.text.PDFTextStripper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

final class PdfTextExtractor {
    private static final int MAX_PAGES = 40;
    private static final int MAX_TEXT_CHARACTERS = 40_000;

    private PdfTextExtractor() {
    }

    static String extract(Path pdfPath) throws IOException {
        if (!Files.isRegularFile(pdfPath)) {
            throw new IOException("PDF file not found: " + pdfPath);
        }
        if (!pdfPath.getFileName().toString().toLowerCase().endsWith(".pdf")) {
            throw new IOException("Please select a PDF file");
        }

        try (PDDocument document = Loader.loadPDF(pdfPath.toFile())) {
            if (document.getNumberOfPages() > MAX_PAGES) {
                throw new IOException("The PDF exceeds the " + MAX_PAGES + " page limit for this demo");
            }
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            String text = stripper.getText(document).trim();
            if (text.isEmpty()) {
                throw new IOException("No selectable text was found. Scanned PDFs need OCR, which this demo does not include.");
            }
            if (text.length() > MAX_TEXT_CHARACTERS) {
                throw new IOException("Extracted PDF text exceeds the " + MAX_TEXT_CHARACTERS + " character demo limit");
            }
            return text;
        }
    }

    static void createExamplePdf(Path outputPath, String text) throws IOException {
        Files.createDirectories(outputPath.toAbsolutePath().getParent());
        PDFont font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(font, 11);
                content.newLineAtOffset(50, 750);
                for (String line : text.split("\\R", -1)) {
                    content.showText(toWinAnsi(line));
                    content.newLineAtOffset(0, -16);
                }
                content.endText();
            }
            document.save(outputPath.toFile());
        }
    }

    private static String toWinAnsi(String value) {
        return value
                .replace('\u2013', '-')
                .replace('\u2014', '-')
                .replace('\u2019', '\'')
                .replace('\u201c', '"')
                .replace('\u201d', '"');
    }
}

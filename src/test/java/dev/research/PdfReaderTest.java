package dev.research;

import dev.research.papers.PdfReader;
import java.io.*;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PdfReaderTest {
    private final PdfReader reader = new PdfReader();

    private byte[] pdf(String... texts) throws IOException {
        try (var doc = new PDDocument(); var bytes = new ByteArrayOutputStream()) {
            for (String text : texts) {
                var page = new PDPage();
                doc.addPage(page);
                try (var out = new PDPageContentStream(doc, page)) {
                    out.beginText();
                    out.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 10);
                    out.showText(text);
                    out.endText();
                }
            }
            doc.save(bytes);
            return bytes.toByteArray();
        }
    }

    @Test void preservesPhysicalPageNumbers() throws IOException {
        var result = reader.read(pdf("Alpha", "", "Beta"));
        assertEquals(2, result.size());
        assertEquals(new PdfReader.Passage(3, 1, "Beta"), result.getLast());
    }

    @Test void boundsChunks() throws IOException {
        var parts = reader.read(pdf("x".repeat(1201)));
        assertEquals(1200, parts.getFirst().text().length());
        assertEquals("x", parts.getLast().text());
    }

    @Test void rejectsBadFiles() {
        assertThrows(IOException.class, () -> reader.read(new byte[5242881]));
        assertThrows(IOException.class, () -> reader.read(new byte[]{1,2}));
        assertThrows(IOException.class, () -> reader.read(pdf("")));
    }
}

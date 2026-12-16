package dev.research.papers;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;

public final class PdfReader {
    public record Passage(int page, int ordinal, String text) {}

    public List<Passage> read(byte[] bytes) throws IOException {
        if (bytes.length == 0 || bytes.length > 5242880) throw new IOException("Invalid size");
        var parts = new ArrayList<Passage>();
        try (var pdf = Loader.loadPDF(bytes)) {
            if (pdf.isEncrypted() || pdf.getNumberOfPages() > 100) throw new IOException("Unsupported PDF");
            var stripper = new PDFTextStripper();
            for (int page = 1; page <= pdf.getNumberOfPages(); page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                var text = stripper.getText(pdf).replace('\0', ' ').strip();
                for (int start = 0; start < text.length();) {
                    int end = Math.min(start + 1200, text.length());
                    if (Character.isHighSurrogate(text.charAt(end - 1))) end--;
                    if (end == start || parts.size() >= 250) throw new IOException("Invalid passage");
                    String chunk = text.substring(start, end).strip();
                    if (!chunk.isEmpty()) parts.add(new Passage(page, parts.size(), chunk));
                    start = end;
                }
            }
        }
        if (parts.isEmpty()) throw new IOException("No text");
        return List.copyOf(parts);
    }
}

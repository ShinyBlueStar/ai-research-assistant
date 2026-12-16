package dev.research.papers;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.*;
import java.util.*;
import static dev.research.papers.PassageStore.Hit;

public final class EvidenceService {
    public interface Retrieval {
        List<Hit> search(UUID paper, String question, int limit, boolean semantic);
    }

    public interface Generator {
        String generate(String input);
    }

    public record Citation(UUID paper, int page, int ordinal, String quote) {}
    public record Answer(String status, String answer, List<Citation> citations) {}
    private record Source(int id, UUID paper, int page, String text) {}
    private static final Answer UNKNOWN = new Answer("insufficient_evidence",
            "Insufficient evidence in the selected papers.", List.of());

    private final Retrieval retrieval;
    private final Generator generator;
    private final ObjectMapper json;

    public EvidenceService(Retrieval retrieval, Generator generator, ObjectMapper json) {
        this.retrieval = retrieval;
        this.generator = generator;
        this.json = json;
    }

    public Answer answer(List<UUID> papers, String question, boolean semantic) {
        var hits = new ArrayList<Hit>();
        var sources = new ArrayList<Source>();
        for (var paper : papers) {
            var matches = retrieval.search(paper, question, 5, semantic);
            if (matches.isEmpty()) return UNKNOWN;
            for (var hit : matches) {
                if (!paper.equals(hit.paper()) || hit.page() < 1 || hit.ordinal() < 0) return UNKNOWN;
                sources.add(new Source(hits.size(), paper, hit.page(), hit.text()));
                hits.add(hit);
            }
        }
        try {
            var input = json.writeValueAsString(Map.of("question", question, "sources", sources));
            String raw = generator.generate(input);
            if (raw == null || raw.length() > 16000) return UNKNOWN;
            var result = json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(raw);
            if (result == null || !result.path("answer").isTextual()) return UNKNOWN;
            var body = result.path("answer").asText().strip();
            var refs = result.path("citations");
            if (body.isEmpty() || !refs.isArray() || refs.size() > hits.size()) return UNKNOWN;
            var cited = new HashSet<UUID>();
            var citations = new ArrayList<Citation>();
            for (var ref : refs) {
                var id = ref.path("id");
                if (!id.isInt() || id.intValue() < 0 || id.intValue() >= hits.size()) return UNKNOWN;
                var hit = hits.get(id.intValue());
                var quote = ref.path("quote");
                if (!hit.paper().toString().equals(ref.path("paper").asText())
                        || !ref.path("page").isInt() || hit.page() != ref.get("page").intValue()
                        || !quote.isTextual() || quote.asText().isBlank()
                        || !hit.text().contains(quote.asText())) return UNKNOWN;
                cited.add(hit.paper());
                citations.add(new Citation(hit.paper(), hit.page(), hit.ordinal(), quote.asText()));
            }
            return cited.containsAll(papers) ? new Answer("answered", body, List.copyOf(citations)) : UNKNOWN;
        } catch (JsonProcessingException e) {
            return UNKNOWN;
        }
    }
}

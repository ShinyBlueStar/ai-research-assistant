package dev.research.papers;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class EvidenceServiceTest {
    private static final UUID A = new UUID(0, 1), B = new UUID(0, 2);
    private static final String ONE = """
        {"answer":"12 participants","citations":[{"id":0,"paper":"%s","page":4,"quote":"12 participants"}]}
        """.formatted(A);
    private final ObjectMapper json = new ObjectMapper();
    private final EvidenceService.Retrieval search = (paper, q, limit, semantic) ->
            List.of(new PassageStore.Hit(paper, 4, 7,
                    paper.equals(A) ? "We had 12 participants." : "We had 20 participants.", 0.9));

    private EvidenceService.Answer run(String output, UUID... ids) {
        return new EvidenceService(search, input -> output, json).answer(List.of(ids), "Sample size?", true);
    }

    @Test void returnsStoredOrdinal() {
        var result = run(ONE, A);
        assertEquals("12 participants", result.answer());
        assertEquals(7, result.citations().getFirst().ordinal());
    }

    @Test void comparesBothPapers() {
        var result = run("""
            {"answer":"12 versus 20","citations":[
              {"id":0,"paper":"%s","page":4,"quote":"12 participants"},
              {"id":1,"paper":"%s","page":4,"quote":"20 participants"}]}
            """.formatted(A, B), A, B);
        assertEquals(List.of(A,B), result.citations().stream().map(EvidenceService.Citation::paper).toList());
    }

    @Test void incompleteComparisonAbstains() {
        assertEquals("insufficient_evidence", run(ONE, A, B).status());
    }

    @Test void missingPaperSkipsGeneration() {
        var service = new EvidenceService((id,q,k,s) -> List.of(), input -> fail(), json);
        assertEquals("insufficient_evidence", service.answer(List.of(A), "Size?", false).status());
    }

    @ParameterizedTest
    @ValueSource(strings = {"page", "paper", "quote", "id", "invalid", "empty"})
    void rejectsUnsupportedOutput(String field) {
        String raw = switch (field) {
            case "page" -> ONE.replace(":4", ":5");
            case "paper" -> ONE.replace(A.toString(), B.toString());
            case "quote" -> ONE.replace("12 participants", "90 participants");
            case "id" -> ONE.replace(":0", ":8");
            case "invalid" -> "not JSON";
            default -> "{}";
        };
        var result = run(raw, A);
        assertEquals("insufficient_evidence", result.status());
        assertTrue(result.citations().isEmpty());
    }
}

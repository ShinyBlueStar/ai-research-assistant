package dev.research.papers;

import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.utility.DockerImageName;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Testcontainers(disabledWithoutDocker = true)
class VectorDatabaseTest {
    @Container
    static final PostgreSQLContainer<?> db = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"))
            .withUsername("postgres");

    @Test void ranksByCosineAndIsolatesPapers() {
        var embedding = mock(EmbeddingModel.class);
        when(embedding.embed(anyString())).thenAnswer(call -> {
            float[] vector = new float[768];
            vector[call.<String>getArgument(0).contains("sample") ? 0 : 1] = 1;
            return vector;
        });
        var store = new PassageStore(embedding, db.getPassword(), db.getJdbcUrl());
        var id = UUID.randomUUID();
        store.insert(id, List.of(new PdfReader.Passage(1,0,"methods"),
                new PdfReader.Passage(2,1,"sample size")));
        assertEquals(2, store.search(id,"sample",1,true).getFirst().page());
        assertEquals(1, store.search(id,"methods",1,false).getFirst().page());
        assertTrue(store.search(UUID.randomUUID(),"sample",1,true).isEmpty());
        assertEquals(List.of("sample size"), store.page(id,2));
    }
}

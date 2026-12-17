package dev.research.papers;

import java.util.*;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@Profile("local")
public class PassageStore {
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    private final EmbeddingModel model;

    public PassageStore(EmbeddingModel model, @Value("${DB_PASSWORD}") String password,
                        @Value("${papers.url:jdbc:postgresql://localhost:5432/papers}") String url) {
        this.model = model;
        var source = new DriverManagerDataSource(url, "postgres", password);
        db = new JdbcTemplate(source);
        tx = new TransactionTemplate(new DataSourceTransactionManager(source));
        db.execute("CREATE EXTENSION IF NOT EXISTS vector");
        db.execute("""
            CREATE TABLE IF NOT EXISTS passage(
              paper uuid, page integer, ordinal integer, body text, embedding vector(768),
              PRIMARY KEY(paper, ordinal))
            """);
    }

    public void insert(UUID id, List<PdfReader.Passage> parts) {
        var vectors = parts.stream().map(p -> Arrays.toString(model.embed("search_document: " + p.text()))).toList();
        tx.executeWithoutResult(status -> {
            for (var p : parts) {
                db.update("INSERT INTO passage VALUES (?, ?, ?, ?, ?::vector)",
                        id, p.page(), p.ordinal(), p.text(), vectors.get(p.ordinal()));
            }
        });
    }

    public List<String> page(UUID id, int page) {
        return db.queryForList("SELECT body FROM passage WHERE paper=? AND page=? ORDER BY ordinal",
                String.class, id, page);
    }

    public record Hit(UUID paper, int page, int ordinal, String text, double score) {}

    public List<Hit> search(UUID paper, String query, int limit, boolean semantic) {
        String sql = semantic ? """
            SELECT *, 1 - (embedding <=> ?::vector) AS score FROM passage
            WHERE paper = ? ORDER BY score DESC, ordinal LIMIT ?
            """ : """
            SELECT *, ts_rank(to_tsvector('english', body), q) AS score FROM passage,
            plainto_tsquery('english', ?) q WHERE paper = ? AND to_tsvector('english', body) @@ q
            ORDER BY score DESC, ordinal LIMIT ?
            """;
        String term = semantic ? Arrays.toString(model.embed("search_query: " + query)) : query;
        return db.query(sql, (rs, i) -> new Hit(paper, rs.getInt("page"), rs.getInt("ordinal"),
                rs.getString("body"), rs.getDouble("score")), term, paper, limit);
    }
}

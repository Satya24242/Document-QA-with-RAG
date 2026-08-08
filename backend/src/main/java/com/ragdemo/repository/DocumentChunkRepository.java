package com.ragdemo.repository;

import com.ragdemo.model.DocumentChunk;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Locale;
import java.util.StringJoiner;

/**
 * Talks to Postgres/pgvector directly via JdbcTemplate. pgvector's `vector` column
 * type isn't natively understood by JPA/Hibernate without extra type-mapping config,
 * so plain JDBC with the vector passed as a text literal (CAST(? AS vector)) is the
 * simplest reliable way to read/write it.
 */
@Repository
public class DocumentChunkRepository {

    private final JdbcTemplate jdbcTemplate;

    public DocumentChunkRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void save(String documentName, Integer pageNumber, int chunkIndex, String content, float[] embedding) {
        jdbcTemplate.update(
                """
                INSERT INTO document_chunk (document_name, page_number, chunk_index, content, embedding)
                VALUES (?, ?, ?, ?, CAST(? AS vector))
                """,
                documentName, pageNumber, chunkIndex, content, toVectorLiteral(embedding)
        );
    }

    public List<DocumentChunk> findNearest(float[] queryEmbedding, int topK) {
        String literal = toVectorLiteral(queryEmbedding);
        return jdbcTemplate.query(
                """
                SELECT id, document_name, page_number, chunk_index, content, embedding::text AS embedding_text
                FROM document_chunk
                ORDER BY embedding <=> CAST(? AS vector)
                LIMIT ?
                """,
                (rs, rowNum) -> new DocumentChunk(
                        rs.getLong("id"),
                        rs.getString("document_name"),
                        (Integer) rs.getObject("page_number"),
                        rs.getInt("chunk_index"),
                        rs.getString("content"),
                        parseVectorLiteral(rs.getString("embedding_text"))
                ),
                literal, topK
        );
    }

    /** Formats a float[] as pgvector's expected text literal: "[0.01,0.02,...]" */
    public static String toVectorLiteral(float[] vector) {
        StringJoiner joiner = new StringJoiner(",", "[", "]");
        for (float f : vector) {
            joiner.add(String.format(Locale.ROOT, "%.8f", f));
        }
        return joiner.toString();
    }

    /** Parses pgvector's text output ("[0.01,0.02,...]") back into a float[]. */
    public static float[] parseVectorLiteral(String literal) {
        String trimmed = literal.substring(1, literal.length() - 1); // strip [ ]
        if (trimmed.isBlank()) return new float[0];
        String[] parts = trimmed.split(",");
        float[] result = new float[parts.length];
        for (int i = 0; i < parts.length; i++) {
            result[i] = Float.parseFloat(parts[i]);
        }
        return result;
    }
}

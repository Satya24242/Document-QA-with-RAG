package com.ragdemo.model;

/** Plain data holder - no ORM annotations. Persistence is handled via JdbcTemplate
 *  in DocumentChunkRepository, which sidesteps the extra config normally needed to
 *  teach Hibernate about Postgres's custom `vector` column type. */
public class DocumentChunk {

    private final Long id;
    private final String documentName;
    private final Integer pageNumber;
    private final Integer chunkIndex;
    private final String content;
    private final float[] embedding;

    public DocumentChunk(Long id, String documentName, Integer pageNumber, Integer chunkIndex,
                          String content, float[] embedding) {
        this.id = id;
        this.documentName = documentName;
        this.pageNumber = pageNumber;
        this.chunkIndex = chunkIndex;
        this.content = content;
        this.embedding = embedding;
    }

    public Long getId() { return id; }
    public String getDocumentName() { return documentName; }
    public Integer getPageNumber() { return pageNumber; }
    public Integer getChunkIndex() { return chunkIndex; }
    public String getContent() { return content; }
    public float[] getEmbedding() { return embedding; }
}

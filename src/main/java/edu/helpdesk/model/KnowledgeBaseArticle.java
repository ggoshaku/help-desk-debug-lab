package edu.helpdesk.model;

import java.time.LocalDateTime;

public class KnowledgeBaseArticle {
    private final long id;
    private final String title;
    private final String content;
    private final long categoryId;
    private final long authorId;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;

    public KnowledgeBaseArticle(long id,
                                String title,
                                String content,
                                long categoryId,
                                long authorId,
                                LocalDateTime createdAt,
                                LocalDateTime updatedAt) {
        this.id = id;
        this.title = title;
        this.content = content;
        this.categoryId = categoryId;
        this.authorId = authorId;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public long getId() { return id; }
    public String getTitle() { return title; }
    public String getContent() { return content; }
    public long getCategoryId() { return categoryId; }
    public long getAuthorId() { return authorId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }

    @Override
    public String toString() {
        return "article#" + id + " [category=" + categoryId + "] " + title + " | author=" + authorId + "\n    " + content;
    }
}

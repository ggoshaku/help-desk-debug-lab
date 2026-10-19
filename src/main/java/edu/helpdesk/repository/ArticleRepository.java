package edu.helpdesk.repository;

import edu.helpdesk.model.KnowledgeBaseArticle;

import java.util.List;
import java.util.Optional;

public interface ArticleRepository {
    KnowledgeBaseArticle create(String title, String content, long categoryId, long authorId);

    Optional<KnowledgeBaseArticle> findById(long id);

    List<KnowledgeBaseArticle> findAll();

    List<KnowledgeBaseArticle> searchByTitle(String query);

    List<KnowledgeBaseArticle> findByCategory(long categoryId);

    Optional<KnowledgeBaseArticle> update(long id, String title, String content, long categoryId);

    boolean delete(long id);
}

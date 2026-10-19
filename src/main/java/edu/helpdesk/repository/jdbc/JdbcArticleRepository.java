package edu.helpdesk.repository.jdbc;

import edu.helpdesk.config.Database;
import edu.helpdesk.exception.DataAccessException;
import edu.helpdesk.model.KnowledgeBaseArticle;
import edu.helpdesk.repository.ArticleRepository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class JdbcArticleRepository implements ArticleRepository {
    @Override
    public KnowledgeBaseArticle create(String title, String content, long categoryId, long authorId) {
        String sql = """
                INSERT INTO knowledge_articles(title, content, category_id, author_id)
                VALUES (?, ?, ?, ?)
                RETURNING *
                """;
        return list(sql, ps -> {
            ps.setString(1, title);
            ps.setString(2, content);
            ps.setLong(3, categoryId);
            ps.setLong(4, authorId);
        }).get(0);
    }

    @Override
    public Optional<KnowledgeBaseArticle> findById(long id) {
        return list("SELECT * FROM knowledge_articles WHERE id = ?", ps -> ps.setLong(1, id)).stream().findFirst();
    }

    @Override
    public List<KnowledgeBaseArticle> findAll() {
        return list("SELECT * FROM knowledge_articles ORDER BY id", ps -> { });
    }

    @Override
    public List<KnowledgeBaseArticle> searchByTitle(String query) {
        return list("SELECT * FROM knowledge_articles WHERE title ILIKE ? ORDER BY id", ps -> ps.setString(1, "%" + query + "%"));
    }

    @Override
    public List<KnowledgeBaseArticle> findByCategory(long categoryId) {
        return list("SELECT * FROM knowledge_articles WHERE category_id = ? ORDER BY id", ps -> ps.setLong(1, categoryId));
    }

    @Override
    public Optional<KnowledgeBaseArticle> update(long id, String title, String content, long categoryId) {
        String sql = """
                UPDATE knowledge_articles
                SET title = ?, content = ?, category_id = ?, updated_at = CURRENT_TIMESTAMP
                WHERE id = ?
                RETURNING *
                """;
        return list(sql, ps -> {
            ps.setString(1, title);
            ps.setString(2, content);
            ps.setLong(3, categoryId);
            ps.setLong(4, id);
        }).stream().findFirst();
    }

    @Override
    public boolean delete(long id) {
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement("DELETE FROM knowledge_articles WHERE id = ?")) {
            ps.setLong(1, id);
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            throw new DataAccessException("Не удалось удалить статью " + id, e);
        }
    }

    private List<KnowledgeBaseArticle> list(String sql, SqlBinder binder) {
        List<KnowledgeBaseArticle> result = new ArrayList<>();
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            binder.bind(ps);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) result.add(map(rs));
            }
            return result;
        } catch (SQLException e) {
            throw new DataAccessException("Ошибка работы со статьями базы знаний", e);
        }
    }

    private KnowledgeBaseArticle map(ResultSet rs) throws SQLException {
        return new KnowledgeBaseArticle(
                rs.getLong("id"),
                rs.getString("title"),
                rs.getString("content"),
                rs.getLong("category_id"),
                rs.getLong("author_id"),
                rs.getTimestamp("created_at").toLocalDateTime(),
                rs.getTimestamp("updated_at").toLocalDateTime()
        );
    }

    @FunctionalInterface
    private interface SqlBinder {
        void bind(PreparedStatement statement) throws SQLException;
    }
}

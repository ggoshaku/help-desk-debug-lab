package edu.helpdesk.service;

import edu.helpdesk.model.KnowledgeBaseArticle;
import edu.helpdesk.model.Ticket;
import edu.helpdesk.model.User;
import edu.helpdesk.model.UserRole;
import edu.helpdesk.repository.ArticleRepository;
import edu.helpdesk.repository.TicketRepository;
import edu.helpdesk.repository.UserRepository;

import java.util.List;

public class ArticleService {
    private final ArticleRepository articles;
    private final TicketRepository tickets;
    private final UserRepository users;

    public ArticleService(ArticleRepository articles, TicketRepository tickets, UserRepository users) {
        this.articles = articles;
        this.tickets = tickets;
        this.users = users;
    }

    public KnowledgeBaseArticle create(String title, String content, long categoryId, long authorId) {
        requireText(title, content);
        User author = users.findById(authorId).orElseThrow(() -> new IllegalArgumentException("Автор не найден"));
        if (author.getRole() == UserRole.CUSTOMER) {
            throw new IllegalArgumentException("Клиент не может писать статьи базы знаний");
        }
        return articles.create(title.trim(), content.trim(), categoryId, authorId);
    }

    public KnowledgeBaseArticle update(long id, String title, String content, long categoryId) {
        requireText(title, content);
        return articles.update(id, title.trim(), content.trim(), categoryId)
                .orElseThrow(() -> new IllegalArgumentException("Статья не найдена"));
    }

    public void delete(long id) {
        if (!articles.delete(id)) {
            throw new IllegalArgumentException("Статья не найдена");
        }
    }

    public KnowledgeBaseArticle find(long id) {
        return articles.findById(id).orElseThrow(() -> new IllegalArgumentException("Статья не найдена"));
    }

    public List<KnowledgeBaseArticle> findAll() {
        return articles.findAll();
    }

    public List<KnowledgeBaseArticle> search(String query) {
        if (query == null || query.isBlank()) throw new IllegalArgumentException("Строка поиска пуста");
        return articles.searchByTitle(query.trim());
    }

    public List<KnowledgeBaseArticle> forTicket(long ticketId) {
        Ticket ticket = tickets.findById(ticketId).orElseThrow(() -> new IllegalArgumentException("Заявка не найдена"));
        return ticket.getCategoryId() == null ? List.of() : articles.findByCategory(ticket.getCategoryId());
    }

    private void requireText(String title, String content) {
        if (title == null || title.isBlank()) throw new IllegalArgumentException("Заголовок статьи обязателен");
        if (content == null || content.isBlank()) throw new IllegalArgumentException("Текст статьи обязателен");
    }
}

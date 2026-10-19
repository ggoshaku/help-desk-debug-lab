package edu.helpdesk;

import edu.helpdesk.config.Database;
import edu.helpdesk.exception.DataAccessException;
import edu.helpdesk.model.KnowledgeBaseArticle;
import edu.helpdesk.model.Ticket;
import edu.helpdesk.model.TicketPriority;
import edu.helpdesk.model.TicketStatus;
import edu.helpdesk.repository.CommentRepository;
import edu.helpdesk.repository.TicketRepository;
import edu.helpdesk.repository.UserRepository;
import edu.helpdesk.repository.jdbc.JdbcArticleRepository;
import edu.helpdesk.repository.jdbc.JdbcCommentRepository;
import edu.helpdesk.repository.jdbc.JdbcTicketRepository;
import edu.helpdesk.repository.jdbc.JdbcUserRepository;
import edu.helpdesk.service.ArticleService;
import edu.helpdesk.service.TicketService;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;

public class Diagnostics {
    private int passed;
    private int failed;

    public static void main(String[] args) {
        new Diagnostics().run();
    }

    private void run() {
        System.out.println("=== HELP DESK DIAGNOSTICS ===");
        System.out.println("PASS означает соответствие ожидаемому поведению, FAIL — обнаруженный дефект.\n");

        check("Подключение к БД и исходные 3 заявки", this::databaseAndSeed);
        check("Заявка #1 имеет тему «Не работает Wi-Fi»", this::mappingTitle);
        check("Фильтр NEW возвращает только новую заявку", this::statusFilter);
        check("Назначение меняет ровно одну заявку", this::assignmentTouchesOneTicket);
        check("Комментарии заявки #1 не содержат комментарии других заявок", this::commentsAreFiltered);
        check("Поиск по фрагменту «Wi» находит Wi-Fi", this::partialSearch);
        check("Переход NEW -> RESOLVED запрещён", this::invalidTransitionRejected);
        check("CUSTOMER нельзя назначить исполнителем", this::customerCannotBeAssignee);
        check("Статус и история изменяются атомарно", this::statusChangeIsAtomic);
        check("Email пользователя уникален на уровне БД", this::emailIsUnique);
        check("БД запрещает неизвестный приоритет", this::priorityIsConstrained);

        check("База знаний: пустой заголовок/текст и автор-клиент отклоняются", this::articleValidation);
        check("База знаний: поиск по фрагменту заголовка без учёта регистра", this::articleSearch);
        check("База знаний: к заявке подбираются статьи её категории", this::articlesForTicket);
        check("База знаний: создание, изменение и удаление статьи", this::articleCrud);

        System.out.println("\nИтог: PASS=" + passed + ", FAIL=" + failed);
        System.out.println("Перед повторным запуском диагностики данные автоматически восстанавливаются для каждого теста.");
    }

    private TicketService service() {
        TicketRepository tickets = new JdbcTicketRepository();
        UserRepository users = new JdbcUserRepository();
        CommentRepository comments = new JdbcCommentRepository();
        return new TicketService(tickets, users, comments);
    }

    private void databaseAndSeed() throws Exception {
        reset();
        try (Connection c = Database.getConnection(); Statement st = c.createStatement(); ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM tickets")) {
            rs.next();
            require(rs.getInt(1) == 3, "Ожидалось 3 заявки, получено " + rs.getInt(1));
        }
    }

    private void mappingTitle() throws Exception {
        reset();
        String title = service().find(1).getTitle();
        require("Не работает Wi-Fi".equals(title), "Получена тема: " + title);
    }

    private void statusFilter() throws Exception {
        reset();
        var list = service().findByStatus(TicketStatus.NEW);
        require(list.size() == 1 && list.get(0).getId() == 1, "Получено записей: " + list.size());
    }

    private void assignmentTouchesOneTicket() throws Exception {
        reset();
        TicketRepository repo = new JdbcTicketRepository();
        repo.assign(1, 2);
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM tickets WHERE assignee_id = 2"); ResultSet rs = ps.executeQuery()) {
            rs.next();
            require(rs.getInt(1) == 2, "После назначения у Сергея заявок: " + rs.getInt(1) + " (с учётом исходной #2 должно быть 2)");
        }
    }

    private void commentsAreFiltered() throws Exception {
        reset();
        var list = service().comments(1);
        require(list.size() == 1 && list.stream().allMatch(c -> c.getTicketId() == 1), "Получено комментариев: " + list.size());
    }

    private void partialSearch() throws Exception {
        reset();
        var list = service().search("Wi");
        require(list.stream().anyMatch(t -> t.getId() == 1), "Заявка #1 не найдена");
    }

    private void invalidTransitionRejected() throws Exception {
        reset();
        boolean rejected = false;
        try {
            service().changeStatus(1, TicketStatus.RESOLVED, 2);
        } catch (IllegalStateException e) {
            rejected = true;
        }
        require(rejected, "Переход NEW -> RESOLVED был принят");
    }

    private void customerCannotBeAssignee() throws Exception {
        reset();
        boolean rejected = false;
        try {
            service().assignTicket(1, 1);
        } catch (IllegalArgumentException e) {
            rejected = true;
        } catch (IllegalStateException e) {
            // Ошибка количества обновлённых строк — это другой дефект и не считается проверкой роли.
        }
        require(rejected, "Пользователь CUSTOMER был принят как исполнитель");
    }

    private void statusChangeIsAtomic() throws Exception {
        reset();
        try {
            new JdbcTicketRepository().changeStatusAndRecordHistory(
                    1, TicketStatus.NEW, TicketStatus.IN_PROGRESS, 9999
            );
        } catch (Exception ignored) {
        }
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement("SELECT status FROM tickets WHERE id = 1")) {
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                require("NEW".equals(rs.getString(1)), "После ошибки история не записалась, но статус стал " + rs.getString(1));
            }
        }
    }

    private void emailIsUnique() throws Exception {
        reset();
        boolean rejected = false;
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement("INSERT INTO users(full_name, email, role, department_id) VALUES ('Дубликат', 'anna@example.com', 'CUSTOMER', 2)")) {
            ps.executeUpdate();
        } catch (Exception e) {
            rejected = true;
        }
        require(rejected, "БД разрешила второй anna@example.com");
    }

    private void priorityIsConstrained() throws Exception {
        reset();
        boolean rejected = false;
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement("""
                INSERT INTO tickets(title, description, status, priority, author_id, category_id)
                VALUES ('Проверка', 'Проверка ограничения', 'NEW', 'SUPER', 1, 1)
                """)) {
            ps.executeUpdate();
        } catch (Exception e) {
            rejected = true;
        }
        require(rejected, "БД приняла priority='SUPER'");
    }

    private ArticleService articleService() {
        return new ArticleService(new JdbcArticleRepository(), new JdbcTicketRepository(), new JdbcUserRepository());
    }

    private void articleValidation() throws Exception {
        reset();
        ArticleService articles = articleService();
        requireRejected(() -> articles.create("   ", "Текст", 1, 2), "Статья с пустым заголовком была создана");
        requireRejected(() -> articles.create("Заголовок", " ", 1, 2), "Статья с пустым текстом была создана");
        requireRejected(() -> articles.create("Заголовок", "Текст", 1, 1), "Клиент смог создать статью");
        boolean rejectedByDb = false;
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement("INSERT INTO knowledge_articles(title, content, category_id, author_id) VALUES (' ', 'Текст', 1, 2)")) {
            ps.executeUpdate();
        } catch (Exception e) {
            rejectedByDb = true;
        }
        require(rejectedByDb, "БД приняла статью с пустым заголовком");
    }

    private void articleSearch() throws Exception {
        reset();
        var ids = articleService().search("ПРИНТЕР").stream().map(KnowledgeBaseArticle::getId).toList();
        require(ids.equals(List.of(2L)), "Найдены статьи: " + ids + ", ожидалась [2]");
    }

    private void articlesForTicket() throws Exception {
        reset();
        ArticleService articles = articleService();
        var ids = articles.forTicket(1).stream().map(KnowledgeBaseArticle::getId).toList();
        require(ids.equals(List.of(1L, 4L)), "Статьи для заявки #1 (Сеть): " + ids + ", ожидались [1, 4]");
        Ticket withoutCategory = service().createTicket("Без категории", "Проверка", TicketPriority.LOW, 1, null);
        require(articles.forTicket(withoutCategory.getId()).isEmpty(), "Для заявки без категории найдены статьи");
    }

    private void articleCrud() throws Exception {
        reset();
        ArticleService articles = articleService();
        KnowledgeBaseArticle created = articles.create("Сброс пароля", "Обратитесь к администратору домена.", 3, 4);
        KnowledgeBaseArticle updated = articles.update(created.getId(), "Сброс пароля домена", "Используйте портал самообслуживания.", 3);
        require(updated.getTitle().equals("Сброс пароля домена"), "Заголовок не изменился: " + updated.getTitle());
        require(updated.getUpdatedAt().isAfter(created.getUpdatedAt()), "updated_at не изменился");
        articles.delete(created.getId());
        require(new JdbcArticleRepository().findById(created.getId()).isEmpty(), "Статья не удалена");
        require(articles.findAll().size() == 4, "После удаления статей: " + articles.findAll().size());
    }

    private void requireRejected(Runnable action, String message) {
        boolean rejected = false;
        try {
            action.run();
        } catch (IllegalArgumentException e) {
            rejected = true;
        }
        require(rejected, message);
    }

    private void reset() throws Exception {
        try (Connection c = Database.getConnection(); Statement st = c.createStatement()) {
            st.execute("TRUNCATE knowledge_articles, ticket_status_history, ticket_comments, tickets, users, categories, departments RESTART IDENTITY CASCADE");
            st.execute("INSERT INTO departments(name) VALUES ('Техническая поддержка'), ('Бухгалтерия')");
            st.execute("INSERT INTO categories(name) VALUES ('Сеть'), ('Оборудование'), ('Программное обеспечение')");
            st.execute("""
                    INSERT INTO users(full_name, email, role, department_id) VALUES
                    ('Анна Петрова', 'anna@example.com', 'CUSTOMER', 2),
                    ('Сергей Иванов', 'sergey@helpdesk.local', 'SUPPORT', 1),
                    ('Ольга Смирнова', 'olga@helpdesk.local', 'SUPPORT', 1),
                    ('Олег Администратор', 'admin@helpdesk.local', 'ADMIN', 1),
                    ('Пётр Соколов', 'petr@example.com', 'CUSTOMER', 2)
                    """);
            st.execute("""
                    INSERT INTO tickets(title, description, status, priority, author_id, assignee_id, category_id) VALUES
                    ('Не работает Wi-Fi', 'Ноутбук подключается к сети, но интернет недоступен', 'NEW', 'HIGH', 1, NULL, 1),
                    ('Принтер недоступен', 'Сетевой принтер не отвечает на задания печати', 'IN_PROGRESS', 'MEDIUM', 5, 2, 2),
                    ('CRM закрывается при запуске', 'После обновления CRM завершается сразу после авторизации', 'RESOLVED', 'CRITICAL', 1, 3, 3)
                    """);
            st.execute("""
                    INSERT INTO ticket_comments(ticket_id, author_id, text) VALUES
                    (1, 1, 'Проблема появилась после обновления Windows.'),
                    (2, 2, 'Проверьте питание принтера и перезапустите устройство.'),
                    (3, 3, 'Переустановлен повреждённый модуль клиента CRM.')
                    """);
            st.execute("""
                    INSERT INTO ticket_status_history(ticket_id, old_status, new_status, changed_by) VALUES
                    (1, NULL, 'NEW', 1),
                    (2, NULL, 'NEW', 5),
                    (2, 'NEW', 'IN_PROGRESS', 2),
                    (3, NULL, 'NEW', 1),
                    (3, 'NEW', 'IN_PROGRESS', 3),
                    (3, 'IN_PROGRESS', 'RESOLVED', 3)
                    """);
            st.execute("""
                    INSERT INTO knowledge_articles(title, content, category_id, author_id) VALUES
                    ('Нет интернета при подключённом Wi-Fi', 'Выполните ipconfig /release и ipconfig /renew, затем проверьте DNS-серверы.', 1, 2),
                    ('Принтер не принимает задания', 'Очистите очередь печати и перезапустите службу диспетчера печати.', 2, 3),
                    ('CRM закрывается после обновления', 'Удалите каталог кэша клиента CRM и переустановите повреждённый модуль.', 3, 3),
                    ('Настройка VPN-подключения', 'Импортируйте профиль VPN из личного кабинета и войдите с корпоративной учётной записью.', 1, 2)
                    """);
        }
    }

    private void check(String name, CheckedAction action) {
        try {
            action.run();
            passed++;
            System.out.println("[PASS] " + name);
        } catch (Throwable e) {
            failed++;
            System.out.println("[FAIL] " + name + " -> " + rootMessage(e));
        }
    }

    private void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private String rootMessage(Throwable t) {
        Throwable current = t;
        while (current.getCause() != null) current = current.getCause();
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
    }

    @FunctionalInterface
    private interface CheckedAction {
        void run() throws Exception;
    }
}

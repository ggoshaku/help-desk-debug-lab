CREATE TABLE knowledge_articles (
    id BIGSERIAL PRIMARY KEY,
    title VARCHAR(200) NOT NULL CHECK (length(trim(title)) > 0),
    content TEXT NOT NULL CHECK (length(trim(content)) > 0),
    category_id BIGINT NOT NULL REFERENCES categories(id),
    author_id BIGINT NOT NULL REFERENCES users(id),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_articles_category ON knowledge_articles(category_id);

INSERT INTO knowledge_articles(title, content, category_id, author_id) VALUES
    ('Нет интернета при подключённом Wi-Fi', 'Выполните ipconfig /release и ipconfig /renew, затем проверьте DNS-серверы.', 1, 2),
    ('Принтер не принимает задания', 'Очистите очередь печати и перезапустите службу диспетчера печати.', 2, 3),
    ('CRM закрывается после обновления', 'Удалите каталог кэша клиента CRM и переустановите повреждённый модуль.', 3, 3),
    ('Настройка VPN-подключения', 'Импортируйте профиль VPN из личного кабинета и войдите с корпоративной учётной записью.', 1, 2);

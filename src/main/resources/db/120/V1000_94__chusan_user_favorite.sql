CREATE TABLE chusan_user_favorite
(
    id        BIGINT AUTO_INCREMENT NOT NULL PRIMARY KEY,
    user_id   BIGINT                NOT NULL,
    fav_type  INT                   NOT NULL,
    item_kind INT                   NOT NULL,
    item_id   INT                   NOT NULL,
    CONSTRAINT fku_chusan_user_favorite FOREIGN KEY (user_id) REFERENCES chusan_user_data (id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT unique_user_favorite UNIQUE (user_id, fav_type, item_kind, item_id)
);

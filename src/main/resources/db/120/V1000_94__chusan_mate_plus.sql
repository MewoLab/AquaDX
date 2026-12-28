CREATE TABLE chusan_user_login_challenge
(
    id                      BIGINT AUTO_INCREMENT           NOT NULL PRIMARY KEY,
    user_id                 BIGINT                          NOT NULL,
    challenge_id            INTEGER                         NOT NULL,

    status                  INTEGER                         NOT NULL,
    count                   INTEGER                         NOT NULL,
    ex_loop_count           INTEGER                         NOT NULL,
    last_update_date        DATETIME DEFAULT CURRENT_DATE   NOT NULL,

    is_valid                BOOLEAN                         NOT NULL,

    CONSTRAINT fku_chusan_user_login_challenge FOREIGN KEY (user_id) REFERENCES chusan_user_data (id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT unique_user_login_challenge UNIQUE (user_id, challenge_id)
);
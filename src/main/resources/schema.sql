-- 短链表：一条短链一行
CREATE TABLE IF NOT EXISTS link (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    short_code   VARCHAR(16)  NOT NULL COMMENT '短码，URL 里那一段',
    original_url TEXT         NOT NULL COMMENT '原始长网址',
    click_count  INT          NOT NULL DEFAULT 0 COMMENT '点击次数（冗余字段，真实记录见 link_click）',
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    expires_at   DATETIME     NULL COMMENT '过期时间，空表示永不过期',
    PRIMARY KEY (id),
    UNIQUE KEY uk_short_code (short_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '短链接表';

-- 点击记录表：每次访问记一行
CREATE TABLE IF NOT EXISTS link_click (
    id         BIGINT   NOT NULL AUTO_INCREMENT,
    link_id    BIGINT   NOT NULL COMMENT '指向 link.id',
    clicked_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '点击时间',
    PRIMARY KEY (id),
    KEY idx_link_id (link_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '短链点击记录表';

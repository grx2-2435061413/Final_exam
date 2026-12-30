CREATE TABLE IF NOT EXISTS user_account (
    uid VARCHAR(36) PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    nickname VARCHAR(50) NOT NULL,
    avatar_url VARCHAR(255) NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS login_ticket (
    code VARCHAR(64) PRIMARY KEY,
    uid VARCHAR(36) NOT NULL,
    client VARCHAR(30) NOT NULL,
    state VARCHAR(100) NULL,
    expires_at DATETIME NOT NULL,
    used TINYINT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL,
    INDEX idx_ticket_uid (uid)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

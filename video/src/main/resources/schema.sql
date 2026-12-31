CREATE TABLE IF NOT EXISTS site_user (
    user_id VARCHAR(36) PRIMARY KEY,
    phone VARCHAR(20) NOT NULL,
    username VARCHAR(50) NOT NULL,
    nickname VARCHAR(50) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    failed_attempts INT NOT NULL DEFAULT 0,
    locked TINYINT NOT NULL DEFAULT 0,
    last_login_at DATETIME NULL,
    created_at DATETIME NOT NULL,
    UNIQUE KEY uk_site_user_phone (phone),
    UNIQUE KEY uk_site_user_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS site_admin (
    admin_id VARCHAR(36) PRIMARY KEY,
    login_name VARCHAR(50) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    display_name VARCHAR(50) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS video (
    video_id VARCHAR(50) PRIMARY KEY,
    title VARCHAR(150) NOT NULL,
    summary VARCHAR(500) NULL,
    video_url VARCHAR(500) NOT NULL,
    content LONGTEXT NULL,
    cover_url VARCHAR(500) NULL,
    content_category VARCHAR(50) NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    push_home TINYINT NOT NULL DEFAULT 0,
    published_at DATETIME NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    INDEX idx_video_status (status),
    INDEX idx_video_category (content_category),
    INDEX idx_video_home (push_home, published_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS video_comment (
    comment_id VARCHAR(36) PRIMARY KEY,
    video_id VARCHAR(50) NOT NULL,
    uid VARCHAR(20) NOT NULL,
    nickname VARCHAR(50) NOT NULL,
    content VARCHAR(1000) NOT NULL,
    created_at DATETIME NOT NULL,
    INDEX idx_video_comment_video (video_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS video_favorite (
    uid VARCHAR(20) NOT NULL,
    video_id VARCHAR(50) NOT NULL,
    created_at DATETIME NOT NULL,
    PRIMARY KEY (uid, video_id),
    INDEX idx_video_favorite_video (video_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS video_history (
    uid VARCHAR(20) NOT NULL,
    video_id VARCHAR(50) NOT NULL,
    watched_at DATETIME NOT NULL,
    PRIMARY KEY (uid, video_id),
    INDEX idx_video_history_time (uid, watched_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS ad_slot (
    slot_id VARCHAR(36) PRIMARY KEY,
    slot_name VARCHAR(100) NOT NULL,
    position_code VARCHAR(50) NULL,
    ad_format VARCHAR(30) NOT NULL DEFAULT 'IMAGE_TEXT',
    width INT NULL,
    height INT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ENABLED',
    sync_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    synced_at DATETIME NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS ad_request_local (
    request_id VARCHAR(64) PRIMARY KEY,
    uid VARCHAR(36) NOT NULL,
    slot_id VARCHAR(36) NOT NULL,
    ad_id VARCHAR(36) NOT NULL,
    landing_url VARCHAR(500) NOT NULL,
    created_at DATETIME NOT NULL,
    INDEX idx_local_req_uid (uid)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS ad_event_outbox (
    event_id VARCHAR(36) PRIMARY KEY,
    request_id VARCHAR(64) NOT NULL,
    ad_id VARCHAR(36) NOT NULL,
    slot_id VARCHAR(36) NOT NULL,
    uid VARCHAR(36) NOT NULL,
    event_type VARCHAR(20) NOT NULL,
    occurred_at DATETIME NOT NULL,
    report_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    retry_count INT NOT NULL DEFAULT 0,
    reported_at DATETIME NULL,
    INDEX idx_outbox_status (report_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS platform_admin (
    admin_id VARCHAR(36) PRIMARY KEY,
    login_name VARCHAR(50) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    display_name VARCHAR(50) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS member (
    member_id VARCHAR(36) PRIMARY KEY,
    member_type VARCHAR(20) NOT NULL,
    member_name VARCHAR(100) NOT NULL,
    site_url VARCHAR(255) NULL,
    contact_name VARCHAR(50) NULL,
    contact_phone VARCHAR(30) NULL,
    app_id VARCHAR(64) NOT NULL UNIQUE,
    app_secret VARCHAR(128) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS b_end_account (
    account_id VARCHAR(36) PRIMARY KEY,
    member_id VARCHAR(36) NULL,
    login_name VARCHAR(50) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    role VARCHAR(30) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    last_login_at DATETIME NULL,
    created_at DATETIME NOT NULL,
    INDEX idx_b_account_member (member_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS category (
    category_code VARCHAR(30) PRIMARY KEY,
    category_name VARCHAR(50) NOT NULL,
    sort_no INT NOT NULL DEFAULT 0,
    enabled TINYINT NOT NULL DEFAULT 1
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS ad_campaign (
    ad_id VARCHAR(36) PRIMARY KEY,
    member_id VARCHAR(36) NOT NULL,
    created_by_account_id VARCHAR(36) NOT NULL,
    ad_name VARCHAR(100) NOT NULL,
    title VARCHAR(100) NOT NULL,
    description VARCHAR(500) NULL,
    image_url VARCHAR(500) NULL,
    landing_url VARCHAR(500) NOT NULL,
    target_category_code VARCHAR(30) NOT NULL,
    billing_mode VARCHAR(10) NOT NULL,
    bid DECIMAL(18,6) NOT NULL,
    budget_total DECIMAL(18,2) NOT NULL,
    budget_daily DECIMAL(18,2) NOT NULL,
    start_time DATETIME NOT NULL,
    end_time DATETIME NOT NULL,
    audit_status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    reject_reason VARCHAR(500) NULL,
    paused TINYINT NOT NULL DEFAULT 0,
    reviewed_by VARCHAR(36) NULL,
    reviewed_at DATETIME NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    INDEX idx_ad_status (audit_status),
    INDEX idx_ad_member (member_id),
    INDEX idx_ad_category (target_category_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS ad_review (
    review_id VARCHAR(36) PRIMARY KEY,
    ad_id VARCHAR(36) NOT NULL,
    admin_id VARCHAR(36) NOT NULL,
    action VARCHAR(20) NOT NULL,
    reason VARCHAR(500) NULL,
    reviewed_at DATETIME NOT NULL,
    INDEX idx_review_ad (ad_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS behavior_event (
    event_id VARCHAR(36) PRIMARY KEY,
    source_member_id VARCHAR(36) NOT NULL,
    uid VARCHAR(36) NOT NULL,
    event_type VARCHAR(30) NOT NULL,
    product_id VARCHAR(50) NULL,
    category_code VARCHAR(30) NULL,
    occurred_at DATETIME NULL,
    received_at DATETIME NOT NULL,
    INDEX idx_b_uid (uid),
    INDEX idx_b_received (received_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS user_interest (
    uid VARCHAR(36) NOT NULL,
    category_code VARCHAR(30) NOT NULL,
    score INT NOT NULL DEFAULT 0,
    update_source VARCHAR(20) NOT NULL DEFAULT 'SYSTEM',
    updated_at DATETIME NOT NULL,
    PRIMARY KEY (uid, category_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS media_slot (
    slot_id VARCHAR(36) PRIMARY KEY,
    media_member_id VARCHAR(36) NOT NULL,
    slot_name VARCHAR(100) NOT NULL,
    position_code VARCHAR(50) NULL,
    ad_format VARCHAR(30) NOT NULL DEFAULT 'IMAGE_TEXT',
    width INT NULL,
    height INT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ENABLED',
    updated_at DATETIME NOT NULL,
    INDEX idx_slot_media (media_member_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS ad_request (
    request_id VARCHAR(64) PRIMARY KEY,
    media_member_id VARCHAR(36) NOT NULL,
    slot_id VARCHAR(36) NOT NULL,
    uid VARCHAR(36) NOT NULL,
    ad_id VARCHAR(36) NULL,
    result_code VARCHAR(30) NOT NULL,
    requested_at DATETIME NOT NULL,
    INDEX idx_req_media (media_member_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS ad_event (
    event_id VARCHAR(36) PRIMARY KEY,
    request_id VARCHAR(64) NOT NULL,
    ad_id VARCHAR(36) NOT NULL,
    media_member_id VARCHAR(36) NOT NULL,
    slot_id VARCHAR(36) NOT NULL,
    uid VARCHAR(36) NOT NULL,
    event_type VARCHAR(20) NOT NULL,
    occurred_at DATETIME NULL,
    received_at DATETIME NOT NULL,
    valid TINYINT NOT NULL DEFAULT 1,
    invalid_reason VARCHAR(255) NULL,
    INDEX idx_event_request_type (request_id, event_type),
    INDEX idx_event_media (media_member_id),
    INDEX idx_event_received (received_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS billing_record (
    bill_id VARCHAR(36) PRIMARY KEY,
    event_id VARCHAR(36) NOT NULL,
    ad_id VARCHAR(36) NOT NULL,
    media_member_id VARCHAR(36) NOT NULL,
    slot_id VARCHAR(36) NOT NULL,
    uid VARCHAR(36) NOT NULL,
    billing_mode VARCHAR(10) NOT NULL,
    amount DECIMAL(18,6) NOT NULL,
    commission_rate DECIMAL(8,4) NOT NULL,
    platform_commission DECIMAL(18,6) NOT NULL,
    media_income DECIMAL(18,6) NOT NULL,
    stat_date DATE NOT NULL,
    settlement_id VARCHAR(36) NULL,
    created_at DATETIME NOT NULL,
    UNIQUE KEY uk_bill_event (event_id),
    INDEX idx_bill_media_date (media_member_id, stat_date),
    INDEX idx_bill_settlement (settlement_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS settlement_statement (
    statement_id VARCHAR(36) PRIMARY KEY,
    media_member_id VARCHAR(36) NOT NULL,
    period_start DATE NOT NULL,
    period_end DATE NOT NULL,
    impression_count INT NOT NULL DEFAULT 0,
    click_count INT NOT NULL DEFAULT 0,
    gross_amount DECIMAL(18,2) NOT NULL DEFAULT 0,
    commission_amount DECIMAL(18,2) NOT NULL DEFAULT 0,
    net_amount DECIMAL(18,2) NOT NULL DEFAULT 0,
    status VARCHAR(20) NOT NULL DEFAULT 'GENERATED',
    generated_at DATETIME NOT NULL,
    confirmed_at DATETIME NULL,
    UNIQUE KEY uk_statement_period (media_member_id, period_start, period_end)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS platform_config (
    config_key VARCHAR(50) PRIMARY KEY,
    config_value VARCHAR(100) NOT NULL,
    description VARCHAR(255) NULL,
    updated_at DATETIME NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

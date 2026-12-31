CREATE TABLE IF NOT EXISTS site_user (
    user_id VARCHAR(36) PRIMARY KEY,
    phone VARCHAR(20) NOT NULL UNIQUE,
    username VARCHAR(50) NOT NULL UNIQUE,
    nickname VARCHAR(50) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    failed_attempts INT NOT NULL DEFAULT 0,
    locked INT NOT NULL DEFAULT 0,
    last_login_at DATETIME NULL,
    created_at DATETIME NOT NULL,
    INDEX idx_site_user_phone (phone)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS site_admin (
    admin_id VARCHAR(36) PRIMARY KEY,
    login_name VARCHAR(50) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    display_name VARCHAR(50) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS product (
    product_id VARCHAR(50) PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    category_code VARCHAR(30) NOT NULL,
    price DECIMAL(18,2) NOT NULL,
    stock INT NOT NULL DEFAULT 0,
    description TEXT NULL,
    image_url VARCHAR(500) NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ON_SALE',
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    INDEX idx_product_category (category_code),
    INDEX idx_product_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS orders (
    order_id VARCHAR(40) PRIMARY KEY,
    uid VARCHAR(20) NOT NULL,
    total_amount DECIMAL(18,2) NOT NULL,
    receiver_name VARCHAR(50) NOT NULL,
    receiver_phone VARCHAR(30) NOT NULL,
    receiver_address VARCHAR(255) NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at DATETIME NOT NULL,
    shipped_at DATETIME NULL,
    INDEX idx_orders_uid (uid),
    INDEX idx_orders_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS order_item (
    item_id VARCHAR(40) PRIMARY KEY,
    order_id VARCHAR(40) NOT NULL,
    product_id VARCHAR(50) NOT NULL,
    product_name_snapshot VARCHAR(100) NOT NULL,
    category_code VARCHAR(30) NOT NULL,
    unit_price DECIMAL(18,2) NOT NULL,
    quantity INT NOT NULL,
    INDEX idx_item_order (order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS cart_item (
    cart_item_id VARCHAR(40) PRIMARY KEY,
    uid VARCHAR(20) NOT NULL,
    product_id VARCHAR(50) NOT NULL,
    quantity INT NOT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    UNIQUE KEY uk_cart_user_product (uid, product_id),
    INDEX idx_cart_uid (uid)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS receiver_address (
    address_id VARCHAR(40) PRIMARY KEY,
    uid VARCHAR(20) NOT NULL,
    receiver_name VARCHAR(50) NOT NULL,
    receiver_phone VARCHAR(20) NOT NULL,
    receiver_address VARCHAR(255) NOT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    UNIQUE KEY uk_receiver_address_unique (uid, receiver_name, receiver_phone, receiver_address),
    INDEX idx_receiver_address_uid (uid)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS ad_draft_cancel (
    ad_id VARCHAR(60) PRIMARY KEY,
    cancelled_at DATETIME NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS behavior_event (
    event_id VARCHAR(40) PRIMARY KEY,
    uid VARCHAR(20) NOT NULL,
    event_type VARCHAR(30) NOT NULL,
    product_id VARCHAR(50) NULL,
    category_code VARCHAR(30) NULL,
    occurred_at DATETIME NOT NULL,
    report_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    retry_count INT NOT NULL DEFAULT 0,
    reported_at DATETIME NULL,
    INDEX idx_behavior_status (report_status),
    INDEX idx_behavior_uid (uid),
    INDEX idx_behavior_occurred (occurred_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

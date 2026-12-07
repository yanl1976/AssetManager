-- AssetManager schema. Compatible with MySQL 8 and H2 (MODE=MySQL) for local verification.
-- All migrated business tables keep legacy_id; no display text is used as a join key.

CREATE TABLE IF NOT EXISTS legacy_id_map (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    entity_type VARCHAR(64) NOT NULL,
    legacy_id BIGINT NOT NULL,
    new_id BIGINT NOT NULL,
    created_at DATETIME,
    CONSTRAINT uk_legacy_map UNIQUE (entity_type, legacy_id)
);

CREATE TABLE IF NOT EXISTS organization (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    legacy_id BIGINT,
    name VARCHAR(128) NOT NULL,
    parent_id BIGINT,
    level INT DEFAULT 1,
    code VARCHAR(64),
    status VARCHAR(32) DEFAULT 'active',
    org_type VARCHAR(32) DEFAULT 'DEPT',
    yzj_dept_id VARCHAR(64),
    created_at DATETIME, updated_at DATETIME,
    created_by VARCHAR(64), updated_by VARCHAR(64), deleted TINYINT DEFAULT 0,
    CONSTRAINT uk_org_legacy UNIQUE (legacy_id),
    CONSTRAINT uk_org_code UNIQUE (code, deleted),
    CONSTRAINT uk_org_yzj_dept UNIQUE (yzj_dept_id)
);

CREATE TABLE IF NOT EXISTS asset_category (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    legacy_id BIGINT,
    name VARCHAR(128) NOT NULL,
    code VARCHAR(64),
    parent_id BIGINT,
    depreciation_years INT DEFAULT 5,
    is_stock INT DEFAULT 0,
    status VARCHAR(32) DEFAULT 'active',
    asset_type VARCHAR(64),
    created_at DATETIME, updated_at DATETIME,
    created_by VARCHAR(64), updated_by VARCHAR(64), deleted TINYINT DEFAULT 0,
    CONSTRAINT uk_category_legacy UNIQUE (legacy_id),
    CONSTRAINT uk_category_code UNIQUE (code, deleted)
);

CREATE TABLE IF NOT EXISTS supplier (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    legacy_id BIGINT,
    name VARCHAR(128) NOT NULL,
    contact VARCHAR(64), phone VARCHAR(64), address VARCHAR(256),
    status VARCHAR(32) DEFAULT 'active',
    created_at DATETIME, updated_at DATETIME,
    created_by VARCHAR(64), updated_by VARCHAR(64), deleted TINYINT DEFAULT 0,
    CONSTRAINT uk_supplier_legacy UNIQUE (legacy_id)
);

CREATE TABLE IF NOT EXISTS asset_status (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    legacy_id BIGINT,
    name VARCHAR(64) NOT NULL,
    code VARCHAR(64) NOT NULL,
    description VARCHAR(256),
    sort_order INT DEFAULT 0,
    status VARCHAR(32) DEFAULT 'active',
    color VARCHAR(32), color_bg VARCHAR(32), color_text VARCHAR(32),
    created_at DATETIME, updated_at DATETIME,
    created_by VARCHAR(64), updated_by VARCHAR(64), deleted TINYINT DEFAULT 0,
    CONSTRAINT uk_status_legacy UNIQUE (legacy_id),
    CONSTRAINT uk_status_code UNIQUE (code, deleted)
);

CREATE TABLE IF NOT EXISTS person (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    legacy_id BIGINT,
    name VARCHAR(64) NOT NULL,
    org_id BIGINT, dept VARCHAR(128), position VARCHAR(128),
    phone VARCHAR(64), email VARCHAR(128),
    status VARCHAR(32) DEFAULT 'active',
    group_id BIGINT, job_number VARCHAR(64), yzj_open_id VARCHAR(64),
    created_at DATETIME, updated_at DATETIME,
    created_by VARCHAR(64), updated_by VARCHAR(64), deleted TINYINT DEFAULT 0,
    CONSTRAINT uk_person_legacy UNIQUE (legacy_id),
    CONSTRAINT uk_person_job_number UNIQUE (job_number, deleted),
    CONSTRAINT uk_person_yzj_open UNIQUE (yzj_open_id)
);

CREATE TABLE IF NOT EXISTS asset (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    legacy_id BIGINT,
    asset_no VARCHAR(64) NOT NULL,
    name VARCHAR(128) NOT NULL,
    category_id BIGINT, org_id BIGINT,
    brand VARCHAR(64), model VARCHAR(128), serial_no VARCHAR(128), spec VARCHAR(256),
    purchase_date DATE, purchase_price DECIMAL(14,2) DEFAULT 0,
    supplier_id BIGINT,
    original_value DECIMAL(14,2) DEFAULT 0,
    residual_value DECIMAL(14,2) DEFAULT 0,
    net_value DECIMAL(14,2) DEFAULT 0,
    depreciation_method VARCHAR(64),
    depreciation_months INT DEFAULT 60,
    depreciation_start DATE,
    current_depreciation DECIMAL(14,2) DEFAULT 0,
    status VARCHAR(64) DEFAULT '在库',
    status_id BIGINT,
    location VARCHAR(128), keeper VARCHAR(64), keeper_person_id BIGINT, dept VARCHAR(128),
    qr_code VARCHAR(128), barcode VARCHAR(128), remark VARCHAR(512),
    wear_level VARCHAR(64), tool_usage_count INT DEFAULT 0,
    tool_last_maintain DATE, tool_maintenance_cycle INT,
    is_tool INT DEFAULT 0, batch_number VARCHAR(64),
    warranty_end_date DATE, fixed_asset_number VARCHAR(64), register_date DATE,
    config_params TEXT, accessories TEXT, custom_fields TEXT,
    created_at DATETIME, updated_at DATETIME,
    created_by VARCHAR(64), updated_by VARCHAR(64), deleted TINYINT DEFAULT 0,
    CONSTRAINT uk_asset_legacy UNIQUE (legacy_id),
    CONSTRAINT uk_asset_no UNIQUE (asset_no, deleted)
);

CREATE TABLE IF NOT EXISTS asset_transaction (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    legacy_id BIGINT,
    asset_id BIGINT NOT NULL,
    transaction_type VARCHAR(64) NOT NULL,
    from_status VARCHAR(64), to_status VARCHAR(64),
    from_user VARCHAR(64), to_user VARCHAR(64),
    from_person_id BIGINT, to_person_id BIGINT,
    from_dept VARCHAR(128), to_dept VARCHAR(128),
    from_org BIGINT, to_org BIGINT,
    apply_date DATE, handle_date DATE, handler VARCHAR(64), remark VARCHAR(512),
    status VARCHAR(32) DEFAULT 'completed',
    quantity INT DEFAULT 1,
    approval_status VARCHAR(32) DEFAULT 'approved',
    approver VARCHAR(64), approval_date DATE, approval_remark VARCHAR(512),
    created_at DATETIME, updated_at DATETIME,
    created_by VARCHAR(64), updated_by VARCHAR(64), deleted TINYINT DEFAULT 0,
    CONSTRAINT uk_transaction_legacy UNIQUE (legacy_id),
    INDEX idx_txn_asset (asset_id), INDEX idx_txn_date (apply_date)
);

CREATE TABLE IF NOT EXISTS asset_repair (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    legacy_id BIGINT,
    asset_id BIGINT NOT NULL,
    repair_type VARCHAR(64), repair_date DATE, repair_cost DECIMAL(14,2),
    repair_desc VARCHAR(512), handler VARCHAR(64),
    repair_method VARCHAR(64), repair_vendor VARCHAR(128), repair_result VARCHAR(64),
    after_repair VARCHAR(64), repair_complete_date DATE, repair_result_desc VARCHAR(512),
    attachments TEXT,
    created_at DATETIME, updated_at DATETIME,
    created_by VARCHAR(64), updated_by VARCHAR(64), deleted TINYINT DEFAULT 0,
    CONSTRAINT uk_repair_legacy UNIQUE (legacy_id)
);

CREATE TABLE IF NOT EXISTS scrap_application (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    legacy_id BIGINT,
    asset_id BIGINT NOT NULL,
    applicant VARCHAR(64), apply_date DATE,
    scrap_reason VARCHAR(512), asset_condition VARCHAR(256),
    status VARCHAR(32) DEFAULT 'pending',
    reviewer VARCHAR(64), review_date DATE, review_remark VARCHAR(512),
    disposal_method VARCHAR(64), disposal_date DATE, disposal_remark VARCHAR(512),
    created_at DATETIME, updated_at DATETIME,
    created_by VARCHAR(64), updated_by VARCHAR(64), deleted TINYINT DEFAULT 0,
    CONSTRAINT uk_scrap_legacy UNIQUE (legacy_id)
);

CREATE TABLE IF NOT EXISTS tool_exchange (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    legacy_id BIGINT,
    old_asset_id BIGINT, new_asset_id BIGINT,
    old_asset_ids VARCHAR(512), new_item_ids VARCHAR(512),
    applicant VARCHAR(64), apply_date DATE, reason VARCHAR(512),
    old_wear_level VARCHAR(64),
    status VARCHAR(32) DEFAULT 'pending',
    reviewer VARCHAR(64), review_date DATE, review_remark VARCHAR(512),
    new_item_id BIGINT, new_item_name VARCHAR(128),
    created_at DATETIME, updated_at DATETIME,
    created_by VARCHAR(64), updated_by VARCHAR(64), deleted TINYINT DEFAULT 0,
    CONSTRAINT uk_exchange_legacy UNIQUE (legacy_id)
);

CREATE TABLE IF NOT EXISTS stock_category (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    legacy_id BIGINT,
    name VARCHAR(128) NOT NULL, code VARCHAR(64),
    parent_id BIGINT, org_id BIGINT, manager_ids VARCHAR(256),
    created_at DATETIME, updated_at DATETIME,
    created_by VARCHAR(64), updated_by VARCHAR(64), deleted TINYINT DEFAULT 0,
    CONSTRAINT uk_stock_category_legacy UNIQUE (legacy_id)
);

CREATE TABLE IF NOT EXISTS stock_item (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    legacy_id BIGINT,
    item_no VARCHAR(64) NOT NULL, name VARCHAR(128) NOT NULL,
    category_id BIGINT, org_id BIGINT,
    unit VARCHAR(32) DEFAULT '个', unit_price DECIMAL(14,2) DEFAULT 0,
    quantity INT DEFAULT 0, min_stock INT DEFAULT 0,
    supplier_id BIGINT, remark VARCHAR(512),
    created_at DATETIME, updated_at DATETIME,
    created_by VARCHAR(64), updated_by VARCHAR(64), deleted TINYINT DEFAULT 0,
    CONSTRAINT uk_stock_item_legacy UNIQUE (legacy_id),
    CONSTRAINT uk_stock_item_no UNIQUE (item_no, deleted)
);

CREATE TABLE IF NOT EXISTS stock_record (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    legacy_id BIGINT,
    item_id BIGINT NOT NULL,
    record_type VARCHAR(64) NOT NULL,
    quantity INT DEFAULT 0, price DECIMAL(14,2) DEFAULT 0, total DECIMAL(14,2) DEFAULT 0,
    applicant VARCHAR(64), handler VARCHAR(64), handle_date DATE, remark VARCHAR(512),
    created_at DATETIME, updated_at DATETIME,
    created_by VARCHAR(64), updated_by VARCHAR(64), deleted TINYINT DEFAULT 0,
    CONSTRAINT uk_stock_record_legacy UNIQUE (legacy_id),
    INDEX idx_stock_record_item (item_id)
);

CREATE TABLE IF NOT EXISTS depreciation_record (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    legacy_id BIGINT,
    asset_id BIGINT NOT NULL,
    depreciation_year INT NOT NULL, depreciation_month INT NOT NULL,
    original_value DECIMAL(14,2) DEFAULT 0, depreciation DECIMAL(14,2) DEFAULT 0,
    accumulated DECIMAL(14,2) DEFAULT 0, net_value DECIMAL(14,2) DEFAULT 0,
    created_at DATETIME, updated_at DATETIME,
    created_by VARCHAR(64), updated_by VARCHAR(64), deleted TINYINT DEFAULT 0,
    CONSTRAINT uk_depreciation_legacy UNIQUE (legacy_id)
);

CREATE TABLE IF NOT EXISTS asset_code_rule (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    legacy_id BIGINT,
    category_id BIGINT, category_name VARCHAR(128) NOT NULL,
    prefix_code VARCHAR(64) NOT NULL, description VARCHAR(256),
    sort_order INT DEFAULT 0, status VARCHAR(32) DEFAULT 'active',
    created_at DATETIME, updated_at DATETIME,
    created_by VARCHAR(64), updated_by VARCHAR(64), deleted TINYINT DEFAULT 0,
    CONSTRAINT uk_code_rule_legacy UNIQUE (legacy_id)
);

CREATE TABLE IF NOT EXISTS sys_user (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    legacy_id BIGINT,
    username VARCHAR(64) NOT NULL, password VARCHAR(128) NOT NULL,
    name VARCHAR(64), org_id BIGINT,
    role VARCHAR(64) DEFAULT 'user', status VARCHAR(32) DEFAULT 'active',
    manage_org_ids VARCHAR(512), manage_dept_ids VARCHAR(512),
    manage_category_ids VARCHAR(512), manage_permissions VARCHAR(512),
    manage_stock_categories VARCHAR(512),
    created_at DATETIME, updated_at DATETIME,
    created_by VARCHAR(64), updated_by VARCHAR(64), deleted TINYINT DEFAULT 0,
    CONSTRAINT uk_user_legacy UNIQUE (legacy_id),
    CONSTRAINT uk_username UNIQUE (username, deleted)
);

CREATE TABLE IF NOT EXISTS sys_role (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    legacy_id BIGINT,
    name VARCHAR(64) NOT NULL, description VARCHAR(256), permissions VARCHAR(512),
    created_at DATETIME, updated_at DATETIME,
    created_by VARCHAR(64), updated_by VARCHAR(64), deleted TINYINT DEFAULT 0,
    CONSTRAINT uk_role_legacy UNIQUE (legacy_id),
    CONSTRAINT uk_role_name UNIQUE (name, deleted)
);

CREATE TABLE IF NOT EXISTS system_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    legacy_id BIGINT,
    username VARCHAR(64), user_type VARCHAR(64), action VARCHAR(128),
    target_type VARCHAR(64), target_name VARCHAR(128),
    detail TEXT, ip_address VARCHAR(64),
    created_at DATETIME, updated_at DATETIME,
    created_by VARCHAR(64), updated_by VARCHAR(64), deleted TINYINT DEFAULT 0,
    CONSTRAINT uk_log_legacy UNIQUE (legacy_id)
);

CREATE TABLE IF NOT EXISTS system_config (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    legacy_id BIGINT,
    config_key VARCHAR(128) NOT NULL, config_value VARCHAR(512), description VARCHAR(256),
    created_at DATETIME, updated_at DATETIME,
    created_by VARCHAR(64), updated_by VARCHAR(64), deleted TINYINT DEFAULT 0,
    CONSTRAINT uk_config_legacy UNIQUE (legacy_id),
    CONSTRAINT uk_config_key UNIQUE (config_key, deleted)
);

CREATE TABLE IF NOT EXISTS system_setting (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    legacy_id BIGINT,
    setting_key VARCHAR(128), setting_value VARCHAR(512),
    created_at DATETIME, updated_at DATETIME,
    created_by VARCHAR(64), updated_by VARCHAR(64), deleted TINYINT DEFAULT 0,
    CONSTRAINT uk_setting_legacy UNIQUE (legacy_id)
);

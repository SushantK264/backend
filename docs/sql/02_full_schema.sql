-- UNITECH Child Part Traceability Management System
-- Complete Relational Schema Reference (MySQL 8.0.x)
-- Hibernate ddl-auto=update provisions these tables automatically per service database.

-- ===================== master_data_db =====================
-- component_sequences: atomic global serial counters per Component ID
CREATE TABLE IF NOT EXISTS master_data_db.component_sequences (
    component_number VARCHAR(100) PRIMARY KEY,
    next_seq BIGINT NOT NULL DEFAULT 1,
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6)
);

-- sticker_print_history: tracks initial print & reprints with reasons and copy counts
CREATE TABLE IF NOT EXISTS master_data_db.sticker_print_history (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    bom_id BIGINT NOT NULL,
    bom_number VARCHAR(100) NOT NULL,
    panel_number VARCHAR(100) NOT NULL,
    request_number VARCHAR(80),
    qr_code_id VARCHAR(120) NOT NULL,
    component_number VARCHAR(100) NOT NULL,
    print_type VARCHAR(40) NOT NULL,
    copy_number INT NOT NULL DEFAULT 1,
    reprint_reason VARCHAR(500),
    printer_name VARCHAR(120),
    printed_by VARCHAR(100) NOT NULL,
    printed_at TIMESTAMP(6) NOT NULL
);

-- printer_configurations: thermal & single-column print setup
CREATE TABLE IF NOT EXISTS master_data_db.printer_configurations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    config_name VARCHAR(100) NOT NULL UNIQUE,
    printer_model VARCHAR(120) NOT NULL,
    paper_mode VARCHAR(30) NOT NULL DEFAULT 'thermal',
    dpi INT NOT NULL DEFAULT 300,
    width_mm INT NOT NULL DEFAULT 100,
    height_mm INT NOT NULL DEFAULT 20,
    offset_x_mm DECIMAL(6,2) NOT NULL DEFAULT 0.00,
    offset_y_mm DECIMAL(6,2) NOT NULL DEFAULT 0.00,
    show_company_header BOOLEAN NOT NULL DEFAULT TRUE,
    updated_by VARCHAR(100),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
);

-- ===================== production_db =====================
-- order_station_statuses: per-order, per-station operator & completion state
CREATE TABLE IF NOT EXISTS production_db.order_station_statuses (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    production_order_id BIGINT NOT NULL,
    station_id BIGINT NOT NULL,
    station_name VARCHAR(100) NOT NULL,
    assigned_operator VARCHAR(100),
    status VARCHAR(40) NOT NULL DEFAULT 'PENDING',
    completed_by VARCHAR(100),
    completed_at TIMESTAMP(6),
    UNIQUE KEY uk_order_station (production_order_id, station_id)
);

-- ===================== traceability_db =====================
-- component_replacements: immutable after-delivery replacement history preserving original genealogy_links
CREATE TABLE IF NOT EXISTS traceability_db.component_replacements (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    finished_product_id BIGINT NOT NULL,
    genealogy_link_id BIGINT NOT NULL,
    original_child_part_id VARCHAR(120) NOT NULL,
    original_component_id VARCHAR(100) NOT NULL,
    original_component_description VARCHAR(255) NOT NULL,
    replacement_child_part_id VARCHAR(120) NOT NULL UNIQUE,
    replacement_component_id VARCHAR(100) NOT NULL,
    replacement_date TIMESTAMP(6) NOT NULL,
    replacement_reason VARCHAR(500) NOT NULL,
    replaced_by VARCHAR(100) NOT NULL,
    service_reference VARCHAR(100) NOT NULL,
    recorded_by VARCHAR(100) NOT NULL,
    recorded_at TIMESTAMP(6) NOT NULL
);

-- enterprise_audit_events: centralized cross-department immutable audit trail
CREATE TABLE IF NOT EXISTS traceability_db.enterprise_audit_events (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id VARCHAR(100) NOT NULL,
    user_role VARCHAR(40) NOT NULL,
    department VARCHAR(40) NOT NULL,
    action VARCHAR(80) NOT NULL,
    previous_status VARCHAR(60),
    new_status VARCHAR(60),
    occurred_at TIMESTAMP(6) NOT NULL,
    request_number VARCHAR(80),
    product_serial_number VARCHAR(80),
    panel_number VARCHAR(100),
    details VARCHAR(1000)
);

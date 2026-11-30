-- MySQL 8.0+ | 内衣工厂 ERP 核心 schema
CREATE DATABASE IF NOT EXISTS lingerie_erp DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE lingerie_erp;

CREATE TABLE customer (id BIGINT PRIMARY KEY AUTO_INCREMENT, code VARCHAR(32) NOT NULL UNIQUE, name VARCHAR(128) NOT NULL, contact VARCHAR(64), phone VARCHAR(32), currency CHAR(3) NOT NULL DEFAULT 'CNY', credit_limit DECIMAL(14,2) NOT NULL DEFAULT 0, status TINYINT NOT NULL DEFAULT 1, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP) ENGINE=InnoDB;
CREATE TABLE style (id BIGINT PRIMARY KEY AUTO_INCREMENT, style_no VARCHAR(48) NOT NULL UNIQUE, customer_id BIGINT, name VARCHAR(128) NOT NULL, category VARCHAR(48), status TINYINT NOT NULL DEFAULT 1, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, CONSTRAINT fk_style_customer FOREIGN KEY(customer_id) REFERENCES customer(id)) ENGINE=InnoDB;
CREATE TABLE color (id BIGINT PRIMARY KEY AUTO_INCREMENT, code VARCHAR(24) NOT NULL UNIQUE, name VARCHAR(48) NOT NULL) ENGINE=InnoDB;
CREATE TABLE size (id BIGINT PRIMARY KEY AUTO_INCREMENT, code VARCHAR(24) NOT NULL UNIQUE, name VARCHAR(48) NOT NULL, sort_no INT NOT NULL DEFAULT 0) ENGINE=InnoDB;
CREATE TABLE style_sku (id BIGINT PRIMARY KEY AUTO_INCREMENT, style_id BIGINT NOT NULL, color_id BIGINT NOT NULL, size_id BIGINT NOT NULL, sku_code VARCHAR(64) NOT NULL UNIQUE, barcode VARCHAR(96) UNIQUE, UNIQUE KEY uk_style_color_size(style_id,color_id,size_id), FOREIGN KEY(style_id) REFERENCES style(id), FOREIGN KEY(color_id) REFERENCES color(id), FOREIGN KEY(size_id) REFERENCES size(id)) ENGINE=InnoDB;
CREATE TABLE sales_order (id BIGINT PRIMARY KEY AUTO_INCREMENT, order_no VARCHAR(40) NOT NULL UNIQUE, customer_id BIGINT NOT NULL, status VARCHAR(24) NOT NULL DEFAULT 'SAMPLE_PENDING', due_date DATE, currency CHAR(3) NOT NULL DEFAULT 'CNY', version_no INT NOT NULL DEFAULT 1, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, KEY idx_order_due_status(due_date,status), FOREIGN KEY(customer_id) REFERENCES customer(id)) ENGINE=InnoDB;
CREATE TABLE sales_order_line (id BIGINT PRIMARY KEY AUTO_INCREMENT, order_id BIGINT NOT NULL, sku_id BIGINT NOT NULL, quantity INT NOT NULL, unit_price DECIMAL(14,4) NOT NULL, delivered_qty INT NOT NULL DEFAULT 0, CHECK(quantity > 0), UNIQUE KEY uk_order_sku(order_id,sku_id), FOREIGN KEY(order_id) REFERENCES sales_order(id), FOREIGN KEY(sku_id) REFERENCES style_sku(id)) ENGINE=InnoDB;
CREATE TABLE order_revision (id BIGINT PRIMARY KEY AUTO_INCREMENT, order_id BIGINT NOT NULL, version_no INT NOT NULL, snapshot_json JSON NOT NULL, change_reason VARCHAR(500) NOT NULL, changed_by BIGINT, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, UNIQUE KEY uk_order_revision(order_id,version_no), FOREIGN KEY(order_id) REFERENCES sales_order(id)) ENGINE=InnoDB;
CREATE TABLE material (id BIGINT PRIMARY KEY AUTO_INCREMENT, code VARCHAR(48) NOT NULL UNIQUE, name VARCHAR(128) NOT NULL, category VARCHAR(32) NOT NULL, unit VARCHAR(16) NOT NULL, dormant_days INT NOT NULL DEFAULT 180, status TINYINT NOT NULL DEFAULT 1) ENGINE=InnoDB;
CREATE TABLE bom (id BIGINT PRIMARY KEY AUTO_INCREMENT, style_id BIGINT NOT NULL, version_no INT NOT NULL, status VARCHAR(16) NOT NULL DEFAULT 'DRAFT', effective_at DATETIME, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, UNIQUE KEY uk_bom_style_version(style_id,version_no), FOREIGN KEY(style_id) REFERENCES style(id)) ENGINE=InnoDB;
CREATE TABLE bom_line (id BIGINT PRIMARY KEY AUTO_INCREMENT, bom_id BIGINT NOT NULL, color_id BIGINT NOT NULL, size_id BIGINT NOT NULL, material_id BIGINT NOT NULL, qty_per_piece DECIMAL(14,6) NOT NULL, loss_rate DECIMAL(8,5) NOT NULL DEFAULT 0, UNIQUE KEY uk_bom_variant_material(bom_id,color_id,size_id,material_id), FOREIGN KEY(bom_id) REFERENCES bom(id), FOREIGN KEY(color_id) REFERENCES color(id), FOREIGN KEY(size_id) REFERENCES size(id), FOREIGN KEY(material_id) REFERENCES material(id)) ENGINE=InnoDB;
CREATE TABLE supplier (id BIGINT PRIMARY KEY AUTO_INCREMENT, code VARCHAR(32) NOT NULL UNIQUE, name VARCHAR(128) NOT NULL, contact VARCHAR(64), phone VARCHAR(32), status TINYINT NOT NULL DEFAULT 1) ENGINE=InnoDB;
CREATE TABLE material_lot (id BIGINT PRIMARY KEY AUTO_INCREMENT, material_id BIGINT NOT NULL, supplier_id BIGINT, lot_no VARCHAR(64) NOT NULL, dye_lot VARCHAR(64), color_id BIGINT, received_qty DECIMAL(14,3) NOT NULL, available_qty DECIMAL(14,3) NOT NULL, unit_cost DECIMAL(14,4) NOT NULL DEFAULT 0, received_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, UNIQUE KEY uk_material_lot(material_id,lot_no), KEY idx_lot_available(material_id,available_qty), FOREIGN KEY(material_id) REFERENCES material(id), FOREIGN KEY(supplier_id) REFERENCES supplier(id), FOREIGN KEY(color_id) REFERENCES color(id), CHECK(available_qty >= 0)) ENGINE=InnoDB;
CREATE TABLE production_order (id BIGINT PRIMARY KEY AUTO_INCREMENT, order_no VARCHAR(40) NOT NULL UNIQUE, sales_order_id BIGINT, bom_id BIGINT NOT NULL, status VARCHAR(24) NOT NULL DEFAULT 'PLANNED', priority TINYINT NOT NULL DEFAULT 0, planned_start DATE, planned_end DATE, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, KEY idx_prod_status_priority(status,priority,planned_end), FOREIGN KEY(sales_order_id) REFERENCES sales_order(id), FOREIGN KEY(bom_id) REFERENCES bom(id)) ENGINE=InnoDB;
CREATE TABLE production_order_line (id BIGINT PRIMARY KEY AUTO_INCREMENT, production_order_id BIGINT NOT NULL, sku_id BIGINT NOT NULL, planned_qty INT NOT NULL, good_qty INT NOT NULL DEFAULT 0, defect_qty INT NOT NULL DEFAULT 0, finished_qty INT NOT NULL DEFAULT 0, UNIQUE KEY uk_prod_sku(production_order_id,sku_id), FOREIGN KEY(production_order_id) REFERENCES production_order(id), FOREIGN KEY(sku_id) REFERENCES style_sku(id), CHECK(planned_qty > 0)) ENGINE=InnoDB;
CREATE TABLE operation (id BIGINT PRIMARY KEY AUTO_INCREMENT, code VARCHAR(32) NOT NULL UNIQUE, name VARCHAR(64) NOT NULL, sequence_no INT NOT NULL, piece_rate DECIMAL(12,4) NOT NULL DEFAULT 0, handoff_qty INT NOT NULL DEFAULT 1, active TINYINT NOT NULL DEFAULT 1) ENGINE=InnoDB;
CREATE TABLE work_report (id BIGINT PRIMARY KEY AUTO_INCREMENT, report_no VARCHAR(40) NOT NULL UNIQUE, production_order_id BIGINT NOT NULL, production_line_id BIGINT NOT NULL, operation_id BIGINT NOT NULL, worker_id BIGINT NOT NULL, good_qty INT NOT NULL, defect_qty INT NOT NULL DEFAULT 0, rework_qty INT NOT NULL DEFAULT 0, status VARCHAR(16) NOT NULL DEFAULT 'PENDING', piece_rate DECIMAL(12,4) NOT NULL, wage_amount DECIMAL(14,2) NOT NULL DEFAULT 0, reported_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, KEY idx_report_worker_date(worker_id,reported_at), KEY idx_report_order_operation(production_order_id,operation_id,status), FOREIGN KEY(production_order_id) REFERENCES production_order(id), FOREIGN KEY(production_line_id) REFERENCES production_order_line(id), FOREIGN KEY(operation_id) REFERENCES operation(id), CHECK(good_qty >= 0 AND defect_qty >= 0 AND rework_qty >= 0)) ENGINE=InnoDB;
CREATE TABLE inventory_txn (id BIGINT PRIMARY KEY AUTO_INCREMENT, txn_no VARCHAR(40) NOT NULL UNIQUE, item_type VARCHAR(16) NOT NULL, item_id BIGINT NOT NULL, lot_id BIGINT, sku_id BIGINT, location_code VARCHAR(32) NOT NULL, txn_type VARCHAR(24) NOT NULL, quantity DECIMAL(14,3) NOT NULL, ref_type VARCHAR(24), ref_id BIGINT, created_by BIGINT, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, KEY idx_inventory_item(item_type,item_id,location_code,created_at), KEY idx_inventory_sku(sku_id,location_code), FOREIGN KEY(lot_id) REFERENCES material_lot(id), FOREIGN KEY(sku_id) REFERENCES style_sku(id), CHECK(quantity <> 0)) ENGINE=InnoDB;
CREATE TABLE wip_balance (id BIGINT PRIMARY KEY AUTO_INCREMENT, production_line_id BIGINT NOT NULL, operation_id BIGINT NOT NULL, good_qty INT NOT NULL DEFAULT 0, defect_qty INT NOT NULL DEFAULT 0, updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP, UNIQUE KEY uk_wip_stage(production_line_id,operation_id), FOREIGN KEY(production_line_id) REFERENCES production_order_line(id), FOREIGN KEY(operation_id) REFERENCES operation(id), CHECK(good_qty >= 0 AND defect_qty >= 0)) ENGINE=InnoDB;
CREATE TABLE wip_handoff (id BIGINT PRIMARY KEY AUTO_INCREMENT, production_line_id BIGINT NOT NULL, from_operation_id BIGINT, to_operation_id BIGINT NOT NULL, quantity INT NOT NULL, handed_by BIGINT, received_by BIGINT, status VARCHAR(16) NOT NULL DEFAULT 'PENDING', barcode VARCHAR(96) UNIQUE, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, KEY idx_handoff_stage(to_operation_id,status), FOREIGN KEY(production_line_id) REFERENCES production_order_line(id), FOREIGN KEY(from_operation_id) REFERENCES operation(id), FOREIGN KEY(to_operation_id) REFERENCES operation(id), CHECK(quantity > 0)) ENGINE=InnoDB;
CREATE TABLE quality_inspection (id BIGINT PRIMARY KEY AUTO_INCREMENT, production_line_id BIGINT NOT NULL, inspection_type VARCHAR(16) NOT NULL, inspected_qty INT NOT NULL, passed_qty INT NOT NULL, defect_code VARCHAR(32), result VARCHAR(8) NOT NULL, inspector_id BIGINT, inspected_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, KEY idx_quality_line(production_line_id,inspected_at), FOREIGN KEY(production_line_id) REFERENCES production_order_line(id), CHECK(passed_qty <= inspected_qty)) ENGINE=InnoDB;
CREATE TABLE app_user (id BIGINT PRIMARY KEY AUTO_INCREMENT, username VARCHAR(64) NOT NULL UNIQUE, display_name VARCHAR(64) NOT NULL, password_hash VARCHAR(255) NOT NULL, active TINYINT NOT NULL DEFAULT 1) ENGINE=InnoDB;
CREATE TABLE role (id BIGINT PRIMARY KEY AUTO_INCREMENT, code VARCHAR(32) NOT NULL UNIQUE, name VARCHAR(64) NOT NULL) ENGINE=InnoDB;
CREATE TABLE permission (id BIGINT PRIMARY KEY AUTO_INCREMENT, code VARCHAR(64) NOT NULL UNIQUE, name VARCHAR(100) NOT NULL) ENGINE=InnoDB;
CREATE TABLE user_role (user_id BIGINT NOT NULL, role_id BIGINT NOT NULL, PRIMARY KEY(user_id,role_id), FOREIGN KEY(user_id) REFERENCES app_user(id), FOREIGN KEY(role_id) REFERENCES role(id)) ENGINE=InnoDB;
CREATE TABLE role_permission (role_id BIGINT NOT NULL, permission_id BIGINT NOT NULL, PRIMARY KEY(role_id,permission_id), FOREIGN KEY(role_id) REFERENCES role(id), FOREIGN KEY(permission_id) REFERENCES permission(id)) ENGINE=InnoDB;
CREATE TABLE audit_log (id BIGINT PRIMARY KEY AUTO_INCREMENT, user_id BIGINT, action VARCHAR(64) NOT NULL, entity_type VARCHAR(48) NOT NULL, entity_id BIGINT, before_json JSON, after_json JSON, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, KEY idx_audit_entity(entity_type,entity_id,created_at), KEY idx_audit_user(user_id,created_at), FOREIGN KEY(user_id) REFERENCES app_user(id)) ENGINE=InnoDB;

-- 业务补充：收货/领退料/质检放行/成品入出库/应收应付均保留单据头与流水。
CREATE TABLE material_demand (id BIGINT PRIMARY KEY AUTO_INCREMENT, production_order_id BIGINT NOT NULL, material_id BIGINT NOT NULL, required_qty DECIMAL(14,3) NOT NULL, issued_qty DECIMAL(14,3) NOT NULL DEFAULT 0, status VARCHAR(16) NOT NULL DEFAULT 'OPEN', UNIQUE KEY uk_demand_order_material(production_order_id,material_id), FOREIGN KEY(production_order_id) REFERENCES production_order(id), FOREIGN KEY(material_id) REFERENCES material(id)) ENGINE=InnoDB;
CREATE TABLE material_issue (id BIGINT PRIMARY KEY AUTO_INCREMENT, issue_no VARCHAR(40) NOT NULL UNIQUE, production_order_id BIGINT NOT NULL, material_id BIGINT NOT NULL, lot_id BIGINT NOT NULL, quantity DECIMAL(14,3) NOT NULL, txn_type VARCHAR(16) NOT NULL, approval_status VARCHAR(16) NOT NULL DEFAULT 'APPROVED', created_by BIGINT, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, KEY idx_issue_order(production_order_id,created_at), FOREIGN KEY(production_order_id) REFERENCES production_order(id), FOREIGN KEY(material_id) REFERENCES material(id), FOREIGN KEY(lot_id) REFERENCES material_lot(id), CHECK(quantity > 0)) ENGINE=InnoDB;
CREATE TABLE finished_receipt (id BIGINT PRIMARY KEY AUTO_INCREMENT, receipt_no VARCHAR(40) NOT NULL UNIQUE, production_line_id BIGINT NOT NULL, sku_id BIGINT NOT NULL, quantity INT NOT NULL, quality_inspection_id BIGINT NOT NULL UNIQUE, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, FOREIGN KEY(production_line_id) REFERENCES production_order_line(id), FOREIGN KEY(sku_id) REFERENCES style_sku(id), FOREIGN KEY(quality_inspection_id) REFERENCES quality_inspection(id), CHECK(quantity > 0)) ENGINE=InnoDB;
CREATE TABLE shipment (id BIGINT PRIMARY KEY AUTO_INCREMENT, shipment_no VARCHAR(40) NOT NULL UNIQUE, order_id BIGINT NOT NULL, status VARCHAR(16) NOT NULL DEFAULT 'DRAFT', shipped_at DATETIME, FOREIGN KEY(order_id) REFERENCES sales_order(id)) ENGINE=InnoDB;
CREATE TABLE shipment_line (id BIGINT PRIMARY KEY AUTO_INCREMENT, shipment_id BIGINT NOT NULL, sku_id BIGINT NOT NULL, quantity INT NOT NULL, FOREIGN KEY(shipment_id) REFERENCES shipment(id), FOREIGN KEY(sku_id) REFERENCES style_sku(id), CHECK(quantity > 0)) ENGINE=InnoDB;
CREATE TABLE finance_entry (id BIGINT PRIMARY KEY AUTO_INCREMENT, entry_no VARCHAR(40) NOT NULL UNIQUE, party_type VARCHAR(16) NOT NULL, party_id BIGINT NOT NULL, source_type VARCHAR(24) NOT NULL, source_id BIGINT NOT NULL, debit DECIMAL(14,2) NOT NULL DEFAULT 0, credit DECIMAL(14,2) NOT NULL DEFAULT 0, due_date DATE, settled_at DATETIME, KEY idx_finance_open(party_type,party_id,settled_at,due_date)) ENGINE=InnoDB;
CREATE TABLE attachment (id BIGINT PRIMARY KEY AUTO_INCREMENT, entity_type VARCHAR(32) NOT NULL, entity_id BIGINT NOT NULL, file_name VARCHAR(255) NOT NULL, object_key VARCHAR(512) NOT NULL, content_type VARCHAR(128), uploaded_by BIGINT, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, KEY idx_attachment_entity(entity_type,entity_id), FOREIGN KEY(uploaded_by) REFERENCES app_user(id)) ENGINE=InnoDB;
CREATE TABLE inventory_balance (id BIGINT PRIMARY KEY AUTO_INCREMENT, item_type VARCHAR(16) NOT NULL, item_id BIGINT NOT NULL, lot_id BIGINT NOT NULL DEFAULT 0, sku_id BIGINT NOT NULL DEFAULT 0, location_code VARCHAR(32) NOT NULL, quantity DECIMAL(14,3) NOT NULL DEFAULT 0, UNIQUE KEY uk_balance_dimension(item_type,item_id,lot_id,sku_id,location_code), KEY idx_balance_lookup(item_type,item_id,location_code), CHECK(quantity >= 0)) ENGINE=InnoDB;
CREATE TABLE purchase_order (id BIGINT PRIMARY KEY AUTO_INCREMENT, po_no VARCHAR(40) NOT NULL UNIQUE, supplier_id BIGINT NOT NULL, status VARCHAR(16) NOT NULL DEFAULT 'DRAFT', ordered_at DATETIME, due_date DATE, FOREIGN KEY(supplier_id) REFERENCES supplier(id)) ENGINE=InnoDB;
CREATE TABLE purchase_order_line (id BIGINT PRIMARY KEY AUTO_INCREMENT, purchase_order_id BIGINT NOT NULL, material_id BIGINT NOT NULL, ordered_qty DECIMAL(14,3) NOT NULL, received_qty DECIMAL(14,3) NOT NULL DEFAULT 0, unit_cost DECIMAL(14,4) NOT NULL DEFAULT 0, FOREIGN KEY(purchase_order_id) REFERENCES purchase_order(id), FOREIGN KEY(material_id) REFERENCES material(id), CHECK(ordered_qty > 0)) ENGINE=InnoDB;
CREATE TABLE material_receipt (id BIGINT PRIMARY KEY AUTO_INCREMENT, receipt_no VARCHAR(40) NOT NULL UNIQUE, purchase_order_line_id BIGINT NOT NULL, lot_id BIGINT NOT NULL, quantity DECIMAL(14,3) NOT NULL, received_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, FOREIGN KEY(purchase_order_line_id) REFERENCES purchase_order_line(id), FOREIGN KEY(lot_id) REFERENCES material_lot(id), CHECK(quantity > 0)) ENGINE=InnoDB;
CREATE TABLE sample_request (id BIGINT PRIMARY KEY AUTO_INCREMENT, request_no VARCHAR(40) NOT NULL UNIQUE, customer_id BIGINT NOT NULL, style_id BIGINT, requested_by BIGINT, status VARCHAR(20) NOT NULL DEFAULT 'OPEN', requirement_text TEXT, target_date DATE, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, FOREIGN KEY(customer_id) REFERENCES customer(id), FOREIGN KEY(style_id) REFERENCES style(id), FOREIGN KEY(requested_by) REFERENCES app_user(id)) ENGINE=InnoDB;
CREATE TABLE sample_version (id BIGINT PRIMARY KEY AUTO_INCREMENT, sample_request_id BIGINT NOT NULL, version_no INT NOT NULL, version_type VARCHAR(20) NOT NULL, pattern_maker BIGINT, sewing_owner BIGINT, labor_minutes INT, sample_cost DECIMAL(14,2), customer_result VARCHAR(8), confirmed_at DATETIME, notes TEXT, UNIQUE KEY uk_sample_version(sample_request_id,version_no), FOREIGN KEY(sample_request_id) REFERENCES sample_request(id), FOREIGN KEY(pattern_maker) REFERENCES app_user(id), FOREIGN KEY(sewing_owner) REFERENCES app_user(id)) ENGINE=InnoDB;
CREATE TABLE operation_route (id BIGINT PRIMARY KEY AUTO_INCREMENT, style_id BIGINT NOT NULL, version_no INT NOT NULL, operation_id BIGINT NOT NULL, sequence_no INT NOT NULL, piece_rate DECIMAL(12,4) NOT NULL DEFAULT 0, UNIQUE KEY uk_route_step(style_id,version_no,sequence_no), FOREIGN KEY(style_id) REFERENCES style(id), FOREIGN KEY(operation_id) REFERENCES operation(id)) ENGINE=InnoDB;
CREATE TABLE production_exception (id BIGINT PRIMARY KEY AUTO_INCREMENT, production_order_id BIGINT NOT NULL, exception_type VARCHAR(24) NOT NULL, description VARCHAR(500) NOT NULL, status VARCHAR(16) NOT NULL DEFAULT 'OPEN', reported_by BIGINT, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, resolved_at DATETIME, FOREIGN KEY(production_order_id) REFERENCES production_order(id), FOREIGN KEY(reported_by) REFERENCES app_user(id)) ENGINE=InnoDB;
CREATE TABLE payroll_adjustment (id BIGINT PRIMARY KEY AUTO_INCREMENT, worker_id BIGINT NOT NULL, report_id BIGINT, adjustment_type VARCHAR(16) NOT NULL, amount DECIMAL(14,2) NOT NULL, reason VARCHAR(500) NOT NULL, created_by BIGINT, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, FOREIGN KEY(worker_id) REFERENCES app_user(id), FOREIGN KEY(report_id) REFERENCES work_report(id), FOREIGN KEY(created_by) REFERENCES app_user(id)) ENGINE=InnoDB;
CREATE TABLE external_factory (id BIGINT PRIMARY KEY AUTO_INCREMENT, code VARCHAR(32) NOT NULL UNIQUE, name VARCHAR(128) NOT NULL, contact VARCHAR(64), phone VARCHAR(32), status TINYINT NOT NULL DEFAULT 1) ENGINE=InnoDB;
CREATE TABLE subcontract_order (id BIGINT PRIMARY KEY AUTO_INCREMENT, order_no VARCHAR(40) NOT NULL UNIQUE, factory_id BIGINT NOT NULL, production_order_id BIGINT NOT NULL, status VARCHAR(16) NOT NULL DEFAULT 'OPEN', processing_fee DECIMAL(14,4) NOT NULL DEFAULT 0, sent_at DATETIME, returned_at DATETIME, FOREIGN KEY(factory_id) REFERENCES external_factory(id), FOREIGN KEY(production_order_id) REFERENCES production_order(id)) ENGINE=InnoDB;
CREATE TABLE notification_outbox (id BIGINT PRIMARY KEY AUTO_INCREMENT, channel VARCHAR(16) NOT NULL, recipient VARCHAR(128) NOT NULL, template_code VARCHAR(64) NOT NULL, payload JSON NOT NULL, status VARCHAR(16) NOT NULL DEFAULT 'PENDING', attempts INT NOT NULL DEFAULT 0, next_attempt_at DATETIME, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, KEY idx_outbox_pending(status,next_attempt_at)) ENGINE=InnoDB;
CREATE TABLE sales_quote (id BIGINT PRIMARY KEY AUTO_INCREMENT, quote_no VARCHAR(40) NOT NULL UNIQUE, customer_id BIGINT NOT NULL, status VARCHAR(16) NOT NULL DEFAULT 'DRAFT', valid_until DATE, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, FOREIGN KEY(customer_id) REFERENCES customer(id)) ENGINE=InnoDB;
CREATE TABLE sales_quote_line (id BIGINT PRIMARY KEY AUTO_INCREMENT, quote_id BIGINT NOT NULL, sku_id BIGINT NOT NULL, unit_price DECIMAL(14,4) NOT NULL, min_qty INT NOT NULL DEFAULT 1, FOREIGN KEY(quote_id) REFERENCES sales_quote(id), FOREIGN KEY(sku_id) REFERENCES style_sku(id)) ENGINE=InnoDB;
CREATE TABLE inventory_reservation (id BIGINT PRIMARY KEY AUTO_INCREMENT, order_id BIGINT NOT NULL, sku_id BIGINT NOT NULL, quantity INT NOT NULL, status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE', created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, KEY idx_reservation_sku(sku_id,status), FOREIGN KEY(order_id) REFERENCES sales_order(id), FOREIGN KEY(sku_id) REFERENCES style_sku(id), CHECK(quantity>0)) ENGINE=InnoDB;
CREATE TABLE wip_adjustment (id BIGINT PRIMARY KEY AUTO_INCREMENT, production_line_id BIGINT NOT NULL, operation_id BIGINT NOT NULL, adjustment_type VARCHAR(16) NOT NULL, quantity INT NOT NULL, reason VARCHAR(500) NOT NULL, created_by BIGINT, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, FOREIGN KEY(production_line_id) REFERENCES production_order_line(id), FOREIGN KEY(operation_id) REFERENCES operation(id), FOREIGN KEY(created_by) REFERENCES app_user(id), CHECK(quantity>0)) ENGINE=InnoDB;
CREATE TABLE customer_return (id BIGINT PRIMARY KEY AUTO_INCREMENT, return_no VARCHAR(40) NOT NULL UNIQUE, order_id BIGINT NOT NULL, sku_id BIGINT NOT NULL, quantity INT NOT NULL, disposition VARCHAR(16) NOT NULL, status VARCHAR(16) NOT NULL DEFAULT 'RECEIVED', created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, FOREIGN KEY(order_id) REFERENCES sales_order(id), FOREIGN KEY(sku_id) REFERENCES style_sku(id), CHECK(quantity>0)) ENGINE=InnoDB;
CREATE TABLE material_count (id BIGINT PRIMARY KEY AUTO_INCREMENT, count_no VARCHAR(40) NOT NULL UNIQUE, material_id BIGINT NOT NULL, lot_id BIGINT NOT NULL, system_qty DECIMAL(14,3) NOT NULL, counted_qty DECIMAL(14,3) NOT NULL, reason VARCHAR(500), status VARCHAR(16) NOT NULL DEFAULT 'PENDING', created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, FOREIGN KEY(material_id) REFERENCES material(id), FOREIGN KEY(lot_id) REFERENCES material_lot(id)) ENGINE=InnoDB;
CREATE TABLE app_session (token_hash CHAR(64) PRIMARY KEY, user_id BIGINT NOT NULL, expires_at DATETIME NOT NULL, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, KEY idx_session_expiry(expires_at), FOREIGN KEY(user_id) REFERENCES app_user(id)) ENGINE=InnoDB;
CREATE TABLE system_setting (setting_key VARCHAR(64) PRIMARY KEY, setting_value TEXT NOT NULL, updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP) ENGINE=InnoDB;
CREATE TABLE subcontract_movement (id BIGINT PRIMARY KEY AUTO_INCREMENT, subcontract_order_id BIGINT NOT NULL, material_id BIGINT NOT NULL, lot_id BIGINT, quantity DECIMAL(14,3) NOT NULL, movement_type VARCHAR(16) NOT NULL, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, FOREIGN KEY(subcontract_order_id) REFERENCES subcontract_order(id), FOREIGN KEY(material_id) REFERENCES material(id), FOREIGN KEY(lot_id) REFERENCES material_lot(id), CHECK(quantity>0)) ENGINE=InnoDB;
CREATE TABLE payroll_period (id BIGINT PRIMARY KEY AUTO_INCREMENT, period_code VARCHAR(16) NOT NULL UNIQUE, start_date DATE NOT NULL, end_date DATE NOT NULL, status VARCHAR(16) NOT NULL DEFAULT 'OPEN', created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP) ENGINE=InnoDB;
CREATE TABLE payroll_period_line (id BIGINT PRIMARY KEY AUTO_INCREMENT, period_id BIGINT NOT NULL, worker_id BIGINT NOT NULL, report_count INT NOT NULL, good_qty INT NOT NULL, gross_amount DECIMAL(14,2) NOT NULL, adjustment_amount DECIMAL(14,2) NOT NULL DEFAULT 0, net_amount DECIMAL(14,2) NOT NULL, UNIQUE KEY uk_payroll_period_worker(period_id,worker_id), FOREIGN KEY(period_id) REFERENCES payroll_period(id), FOREIGN KEY(worker_id) REFERENCES app_user(id)) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS work_team_member (
  worker_id BIGINT PRIMARY KEY,
  leader_id BIGINT NOT NULL,
  INDEX idx_team_leader (leader_id, worker_id),
  FOREIGN KEY (worker_id) REFERENCES app_user(id),
  FOREIGN KEY (leader_id) REFERENCES app_user(id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS extra_material_request (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 production_order_id BIGINT NOT NULL,
 material_id BIGINT NOT NULL,
 quantity DECIMAL(14,3) NOT NULL CHECK(quantity > 0),
 reason VARCHAR(500) NOT NULL,
 status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
 requested_by BIGINT NOT NULL,
 reviewed_by BIGINT,
 created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 reviewed_at DATETIME,
 FOREIGN KEY (production_order_id,material_id) REFERENCES material_demand(production_order_id,material_id),
 FOREIGN KEY (requested_by) REFERENCES app_user(id),
 FOREIGN KEY (reviewed_by) REFERENCES app_user(id),
 INDEX idx_extra_demand_status(production_order_id,material_id,status)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS production_resource (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 resource_type VARCHAR(12) NOT NULL,
 code VARCHAR(48) NOT NULL,
 name VARCHAR(96) NOT NULL,
 daily_capacity INT NOT NULL CHECK(daily_capacity > 0),
 UNIQUE KEY uk_resource_type_code(resource_type,code),
 CHECK(resource_type IN ('TEAM','MACHINE'))
) ENGINE=InnoDB;
CREATE TABLE IF NOT EXISTS production_resource_booking (
 production_order_id BIGINT NOT NULL,
 resource_id BIGINT NOT NULL,
 work_date DATE NOT NULL,
 quantity INT NOT NULL CHECK(quantity > 0),
 PRIMARY KEY(production_order_id,resource_id,work_date),
 INDEX idx_resource_work_date(resource_id,work_date),
 FOREIGN KEY(production_order_id) REFERENCES production_order(id),
 FOREIGN KEY(resource_id) REFERENCES production_resource(id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS finished_stock_batch (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 sku_id BIGINT NOT NULL,
 batch_code VARCHAR(64) NOT NULL,
 bin_code VARCHAR(32) NOT NULL,
 quantity INT NOT NULL CHECK(quantity>=0),
 received_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 UNIQUE KEY uk_fg_batch_bin(sku_id,batch_code,bin_code),
 KEY idx_fg_fifo(sku_id,received_at,id),
 FOREIGN KEY(sku_id) REFERENCES style_sku(id)
) ENGINE=InnoDB;
CREATE TABLE IF NOT EXISTS finished_shipment_allocation (
 shipment_id BIGINT NOT NULL,
 batch_id BIGINT NOT NULL,
 quantity INT NOT NULL CHECK(quantity>0),
 PRIMARY KEY(shipment_id,batch_id),
 FOREIGN KEY(shipment_id) REFERENCES shipment(id),
 FOREIGN KEY(batch_id) REFERENCES finished_stock_batch(id)
) ENGINE=InnoDB;
CREATE TABLE IF NOT EXISTS finished_receipt_batch (
 receipt_id BIGINT PRIMARY KEY,
 batch_id BIGINT NOT NULL,
 FOREIGN KEY(receipt_id) REFERENCES finished_receipt(id),
 FOREIGN KEY(batch_id) REFERENCES finished_stock_batch(id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS finished_reservation_batch (
 reservation_id BIGINT PRIMARY KEY,
 batch_id BIGINT NOT NULL,
 FOREIGN KEY(reservation_id) REFERENCES inventory_reservation(id),
 FOREIGN KEY(batch_id) REFERENCES finished_stock_batch(id),
 INDEX idx_batch_reservation(batch_id,reservation_id)
) ENGINE=InnoDB;

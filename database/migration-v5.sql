USE lingerie_erp;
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

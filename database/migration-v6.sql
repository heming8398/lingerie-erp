USE lingerie_erp;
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

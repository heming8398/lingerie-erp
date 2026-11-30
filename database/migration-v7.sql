USE lingerie_erp;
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

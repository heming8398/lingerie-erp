USE lingerie_erp;
CREATE TABLE IF NOT EXISTS finished_reservation_batch (
 reservation_id BIGINT PRIMARY KEY,
 batch_id BIGINT NOT NULL,
 FOREIGN KEY(reservation_id) REFERENCES inventory_reservation(id),
 FOREIGN KEY(batch_id) REFERENCES finished_stock_batch(id),
 INDEX idx_batch_reservation(batch_id,reservation_id)
) ENGINE=InnoDB;

USE lingerie_erp;
CREATE TABLE IF NOT EXISTS work_team_member (
  worker_id BIGINT PRIMARY KEY,
  leader_id BIGINT NOT NULL,
  INDEX idx_team_leader (leader_id, worker_id),
  FOREIGN KEY (worker_id) REFERENCES app_user(id),
  FOREIGN KEY (leader_id) REFERENCES app_user(id)
) ENGINE=InnoDB;
INSERT IGNORE INTO permission(code,name) VALUES ('finance.write','财务对账过账');
INSERT IGNORE INTO role_permission(role_id,permission_id)
SELECT r.id,p.id FROM role r JOIN permission p ON p.code='finance.write'
WHERE r.code IN ('FINANCE','ADMIN');

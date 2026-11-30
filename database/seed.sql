USE lingerie_erp;
INSERT INTO operation(code,name,sequence_no,piece_rate,handoff_qty) VALUES
('CUT','裁床',10,0,20),('BIND','捆条',20,0,20),('SEW','车缝',30,0,20),('CUP','上杯',40,0,20),('GUSSET','上鸡心',50,0,20),('QC','品检',60,0,20),('TRIM','剪线',70,0,20),('IRON','熨烫',80,0,20),('PACK','包装',90,0,20);
INSERT IGNORE INTO role(code,name) VALUES ('ADMIN','管理员'),('SAMPLE','版房'),('WAREHOUSE','仓库员'),('SUPERVISOR','生产主管'),('WORKER','工人'),('LEADER','组长'),('FINANCE','财务'),('BOSS','老板');
INSERT IGNORE INTO permission(code,name) VALUES ('order.read','查看订单'),('order.write','维护订单'),('bom.write','维护BOM'),('inventory.write','库存操作'),('report.submit','提交报工'),('report.review','审核报工'),('finance.read','查看财务'),('system.admin','系统管理');
INSERT IGNORE INTO role_permission(role_id,permission_id) SELECT r.id,p.id FROM role r CROSS JOIN permission p WHERE r.code IN ('ADMIN','BOSS');
INSERT IGNORE INTO role_permission(role_id,permission_id) SELECT r.id,p.id FROM role r JOIN permission p ON p.code='order.read' WHERE r.code IN ('SAMPLE','WAREHOUSE','SUPERVISOR','WORKER','LEADER','FINANCE');
INSERT IGNORE INTO role_permission(role_id,permission_id) SELECT r.id,p.id FROM role r JOIN permission p ON p.code='report.submit' WHERE r.code='WORKER';
INSERT IGNORE INTO role_permission(role_id,permission_id) SELECT r.id,p.id FROM role r JOIN permission p ON p.code IN ('report.submit','report.review') WHERE r.code='LEADER';
INSERT IGNORE INTO role_permission(role_id,permission_id) SELECT r.id,p.id FROM role r JOIN permission p ON p.code IN ('inventory.write') WHERE r.code='WAREHOUSE';
INSERT IGNORE INTO role_permission(role_id,permission_id) SELECT r.id,p.id FROM role r JOIN permission p ON p.code IN ('bom.write','order.write') WHERE r.code IN ('SAMPLE','SUPERVISOR');
INSERT IGNORE INTO role_permission(role_id,permission_id) SELECT r.id,p.id FROM role r JOIN permission p ON p.code='finance.read' WHERE r.code='FINANCE';
INSERT IGNORE INTO permission(code,name) VALUES ('finance.write','财务对账过账');
INSERT IGNORE INTO role_permission(role_id,permission_id)
SELECT r.id,p.id FROM role r JOIN permission p ON p.code='finance.write'
WHERE r.code IN ('FINANCE','ADMIN');

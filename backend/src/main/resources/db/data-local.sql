INSERT INTO sys_role (id, name, description, permissions) VALUES (1, 'admin', '系统管理员', '*');
INSERT INTO sys_user (id, username, password, name, org_id, role, status) VALUES (1, 'admin', '$2b$12$CfZcfPDqgZnYkE3nrZQgBud10r9zY4UUG2tl3Qa/fruqQoE95a.hu', '管理员', 1, 'admin', 'active');
INSERT INTO asset_status (id, name, code, description, sort_order) VALUES (1, '在库', 'IN_STOCK', '资产在库', 1);
INSERT INTO asset_status (id, name, code, description, sort_order) VALUES (2, '已借出', 'BORROWED', '资产已借出', 2);
INSERT INTO asset_status (id, name, code, description, sort_order) VALUES (3, '维修中', 'REPAIRING', '资产维修中', 3);
INSERT INTO asset_status (id, name, code, description, sort_order) VALUES (4, '已报废', 'SCRAPPED', '资产已报废', 4);
INSERT INTO asset_status (id, name, code, description, sort_order) VALUES (5, '已处置', 'OVERAGE', '资产已处置', 5);

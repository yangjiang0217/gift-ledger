-- =====================================================================
-- 升级脚本：往来对象改为「姓名 + 地址」标识，去掉电话字段
-- 适用：已按旧结构建过库的环境；新建库直接用 init.sql，无需执行本脚本
-- 执行前请先备份（可用系统内“一键备份下载”导出 zip）
-- =====================================================================

USE gift_ledger;

-- 1) 地址归一为必填字符串：NULL 统一成空串，便于唯一索引生效
UPDATE contact SET address = '' WHERE address IS NULL;

-- 2) 合并同名同地址的重复对象：记录改挂到保留的最小 ID 上，再删除重复行
CREATE TEMPORARY TABLE tmp_contact_dup AS
SELECT c.id AS dup_id, k.keep_id
FROM contact c
JOIN (
  SELECT MIN(id) AS keep_id, name, address
  FROM contact
  GROUP BY name, address
  HAVING COUNT(*) > 1
) k ON k.name = c.name AND k.address = c.address
WHERE c.id <> k.keep_id;

UPDATE gift_record r
JOIN tmp_contact_dup d ON d.dup_id = r.contact_id
SET r.contact_id = d.keep_id;

DELETE c FROM contact c JOIN tmp_contact_dup d ON d.dup_id = c.id;

DROP TEMPORARY TABLE tmp_contact_dup;

-- 3) 结构调整：地址改为非空、去掉电话列
ALTER TABLE contact
  MODIFY COLUMN address VARCHAR(200) NOT NULL DEFAULT '' COMMENT '对方地址：同名对象靠地址区分';

ALTER TABLE contact DROP COLUMN phone;

-- 4) 唯一约束与检索索引
ALTER TABLE contact
  ADD UNIQUE KEY uk_contact_name_address (name, address),
  ADD KEY idx_contact_name (name);

-- =====================================================================
-- 升级脚本：往来对象改为只停用不删除
-- 1) contact 增加 status 列（1 启用 / 0 停用），存量对象默认启用
-- 2) 对象不再物理删除：停用后历史往来记录照常显示，日志引用不会悬空
-- 执行方式：mysql -u root -p gift_ledger < upgrade_2026_12_contact_status.sql
-- =====================================================================

USE gift_ledger;

ALTER TABLE contact
  ADD COLUMN status TINYINT NOT NULL DEFAULT 1
  COMMENT '状态：1 启用 / 0 停用。对象不删除，停用后不再出现在选择列表，历史记录照常显示'
  AFTER remark;

-- 存量数据一律置为启用（ADD COLUMN 的默认值已覆盖，这里再兜一次）
UPDATE contact SET status = 1 WHERE status IS NULL;

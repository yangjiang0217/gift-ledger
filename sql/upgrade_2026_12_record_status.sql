-- =====================================================================
-- 升级脚本：往来记录改为只作废不删除
-- 1) gift_record 增加 status 列（1 正常 / 0 已作废）
-- 2) 存量记录一律置为正常，否则升级后会从列表和统计里消失
-- 执行方式：mysql -u root -p gift_ledger < upgrade_2026_12_record_status.sql
-- =====================================================================

USE gift_ledger;

ALTER TABLE gift_record
  ADD COLUMN status TINYINT NOT NULL DEFAULT 1
  COMMENT '状态：1 正常 / 0 已作废。记录不删除，作废后不计入统计与导出，可恢复'
  AFTER remark;

-- 关键：存量数据必须回填为 1，NULL 会被“只查正常记录”的条件过滤掉
UPDATE gift_record SET status = 1 WHERE status IS NULL;

-- 统计与列表都按 status 过滤，补一个索引
ALTER TABLE gift_record ADD INDEX idx_record_status (status);

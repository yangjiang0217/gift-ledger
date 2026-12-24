-- =====================================================================
-- 升级脚本：加入“借还”记录（亲友间借出/借入/收回/偿还）
-- 1) gift_record 增加 record_kind（gift 人情往来 / debt 借还）
-- 2) gift_record 增加 debt_sub_type（lend/collect/borrow/repay，仅借还时有值）
-- 3) 存量记录一律回填为 gift，否则加类型筛选后人情的账会消失
-- 4) direction 列原本 NOT NULL，借还没有“收到/送出”，改为可空
-- 执行方式：mysql -u root -p gift_ledger < upgrade_2026_12_debt.sql
-- =====================================================================

USE gift_ledger;

ALTER TABLE gift_record
  ADD COLUMN record_kind VARCHAR(10) NOT NULL DEFAULT 'gift'
  COMMENT '记录类型：gift 人情往来 / debt 借还'
  AFTER contact_id,
  ADD COLUMN debt_sub_type VARCHAR(10) NULL
  COMMENT '借还子类型：lend 借出 / collect 收回 / borrow 借入 / repay 偿还'
  AFTER record_kind;

-- 关键：存量都是人情往来，不回填会被“只看人情”的条件筛掉
UPDATE gift_record SET record_kind = 'gift' WHERE record_kind IS NULL;

-- 借还没有方向，靠 debt_sub_type 表达；老数据不受影响（仍是收到/送出）
ALTER TABLE gift_record
  MODIFY COLUMN direction VARCHAR(10) NULL COMMENT '人情方向：收到、送出（借还记录为空）';

ALTER TABLE gift_record ADD INDEX idx_record_kind (record_kind);

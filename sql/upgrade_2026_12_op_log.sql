-- =====================================================================
-- 升级脚本：新增操作日志表 op_log
-- 适用版本：已有数据的存量库（新装库直接用 init.sql 即可）
-- 执行方式：mysql -u root -p gift_ledger < upgrade_2026_12_op_log.sql
-- =====================================================================

USE gift_ledger;

CREATE TABLE IF NOT EXISTS op_log (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主键ID',
  user_id     BIGINT       COMMENT '操作人用户ID，登录失败时为空',
  username    VARCHAR(50)  COMMENT '操作人账号，登录失败时为尝试登录的账号',
  real_name   VARCHAR(50)  COMMENT '操作人姓名，按当时的值留存',
  action      VARCHAR(32)  NOT NULL COMMENT '操作编码：AUTH_LOGIN / RECORD_CREATE / USER_DISABLE 等',
  target_type VARCHAR(20)  COMMENT '对象类型：RECORD 记录 / CONTACT 对象 / USER 账号 / AUTH 登录 / BACKUP 备份',
  target_id   BIGINT       COMMENT '对象ID，没有具体对象时为空',
  detail      VARCHAR(500) COMMENT '中文详情，直接给人看',
  ip          VARCHAR(64)  COMMENT '来源IP，取 X-Forwarded-For 第一段',
  result      TINYINT      NOT NULL DEFAULT 1 COMMENT '结果：1 成功 / 0 失败',
  created_at  DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '发生时间',
  INDEX idx_oplog_created (created_at),
  INDEX idx_oplog_user (user_id),
  INDEX idx_oplog_action (action)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='操作日志表';

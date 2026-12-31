-- ---------------------------------------------------------------------
-- 升级脚本：首登必须改密（sys_user.must_change_pwd）
--
-- 适用：已经跑起来的旧库（例如 /data 下的交付实例），新库直接建表就带这一列，无需执行。
-- 幂等：重复执行不报错。
--
-- 顺带把所有存量账号都标成「必须先改密码」：老的 admin123 这类口令
-- 只要还没改，登录后就只能停在改密码页面，改完才放行。
-- ---------------------------------------------------------------------

-- 脚本自带库名，直接 `mysql -uroot -p < 本文件` 即可，不用先 use
USE gift_ledger;

SET @has_col := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND COLUMN_NAME = 'must_change_pwd'
);
SET @ddl := IF(@has_col = 0,
  'ALTER TABLE sys_user ADD COLUMN must_change_pwd TINYINT NOT NULL DEFAULT 0 COMMENT ''是否必须先改密码：1 必须改 / 0 正常。初始管理员、新建账号、被重置密码后置 1'' AFTER pwd_version',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 存量账号统一要求改一次密码：包括仍在用初始口令的 admin
UPDATE sys_user SET must_change_pwd = 1 WHERE must_change_pwd <> 1;

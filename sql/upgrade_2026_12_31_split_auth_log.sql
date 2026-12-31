-- ---------------------------------------------------------------------
-- 拆分登录日志：op_log 只留业务操作，登录记录搬到 auth_log
--
-- 背景：登录流水会一直增长，混在业务日志里既有列表噪音，也会把每份备份包越撑越大。
-- 拆开后 auth_log 不进备份包（备份里只带它的空结构）。
--
-- 执行方式：mysql -uroot -p < upgrade_2026_12_31_split_auth_log.sql
-- 重复执行安全：迁移按 id 覆盖，删完 op_log 里就没有登录类记录了。
-- ---------------------------------------------------------------------
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS auth_log (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主键ID',
  user_id     BIGINT       COMMENT '登录用户ID，登录失败时为空',
  username    VARCHAR(50)  COMMENT '尝试登录的账号',
  real_name   VARCHAR(50)  COMMENT '用户姓名，按当时的值留存',
  action      VARCHAR(32)  NOT NULL COMMENT 'AUTH_LOGIN 成功 / AUTH_LOGIN_FAIL 失败 / AUTH_LOGIN_LOCK 锁定',
  detail      VARCHAR(500) COMMENT '中文详情，直接给人看',
  ip          VARCHAR(64)  COMMENT '来源IP，取 X-Forwarded-For 第一段',
  result      TINYINT      NOT NULL DEFAULT 1 COMMENT '结果：1 成功 / 0 失败',
  created_at  DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '发生时间',
  INDEX idx_authlog_created (created_at),
  INDEX idx_authlog_user (user_id),
  INDEX idx_authlog_action (action)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='登录日志表（不进备份包）';

-- 保留原 id，迁移前后一一对应，方便核对
INSERT INTO auth_log (id, user_id, username, real_name, action, detail, ip, result, created_at)
SELECT id, user_id, username, real_name, action, detail, ip, result, created_at
FROM op_log
WHERE action IN ('AUTH_LOGIN', 'AUTH_LOGIN_FAIL', 'AUTH_LOGIN_LOCK')
ON DUPLICATE KEY UPDATE
  username = VALUES(username),
  real_name = VALUES(real_name),
  action = VALUES(action),
  detail = VALUES(detail),
  ip = VALUES(ip),
  result = VALUES(result),
  created_at = VALUES(created_at);

DELETE FROM op_log WHERE action IN ('AUTH_LOGIN', 'AUTH_LOGIN_FAIL', 'AUTH_LOGIN_LOCK');

-- 用户只停用、不删除：给 sys_user 增加状态列
-- 适用于已经按旧版本建过库的环境，新装直接用 init.sql 即可

ALTER TABLE sys_user
  ADD COLUMN status TINYINT NOT NULL DEFAULT 1
  COMMENT '状态：1 启用 / 0 停用。用户只停用不删除，停用后不能登录'
  AFTER role;

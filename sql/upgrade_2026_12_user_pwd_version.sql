-- 密码版本号：自己改密码、或被管理员重置密码时 +1，之前签发的 token 立刻失效
-- 适用于已经按旧版本建过库的环境，新装直接用 init.sql 即可

ALTER TABLE sys_user
  ADD COLUMN pwd_version INT NOT NULL DEFAULT 0
  COMMENT '密码版本号：改密码或被管理员重置时 +1，之前签发的 token 立刻失效'
  AFTER avatar;

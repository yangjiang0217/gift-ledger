-- 个人信息与头像：给 sys_user 增加头像列
-- 适用于已经按旧版本建过库的环境，新装直接用 init.sql 即可

ALTER TABLE sys_user
  ADD COLUMN avatar TEXT
  COMMENT '头像：预置头像标识（如 g1）或自定义图片的 dataURL，空表示用姓名首字'
  AFTER status;

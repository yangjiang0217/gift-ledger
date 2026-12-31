-- =====================================================================
-- 人情账本 gift_ledger 初始化建表脚本（MySQL 8.0 / InnoDB / utf8mb4）
-- 角色：admin 管理员 / normal 录入用户 / viewer 只读用户
-- =====================================================================

SET NAMES utf8mb4;
CREATE DATABASE IF NOT EXISTS gift_ledger
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_general_ci;

USE gift_ledger;

-- ---------------------------------------------------------------------
-- 用户表
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS sys_user (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主键ID',
  username      VARCHAR(50)  NOT NULL UNIQUE COMMENT '登录账号',
  password_hash VARCHAR(100) NOT NULL COMMENT 'BCrypt 加密后的密码，不存明文',
  real_name     VARCHAR(50)  COMMENT '真实姓名',
  role          VARCHAR(20)  NOT NULL DEFAULT 'normal'
                COMMENT '角色：admin 管理员 / normal 录入用户 / viewer 只读用户',
  status        TINYINT      NOT NULL DEFAULT 1
                COMMENT '状态：1 启用 / 0 停用。用户只停用不删除，停用后不能登录',
  avatar        TEXT         COMMENT '头像：预置头像标识（如 g1）或自定义图片的 dataURL，空表示用姓名首字',
  pwd_version   INT          NOT NULL DEFAULT 0
                COMMENT '密码版本号：改密码或被管理员重置时 +1，之前签发的 token 立刻失效',
  must_change_pwd TINYINT    NOT NULL DEFAULT 0
                COMMENT '是否必须先改密码：1 必须改 / 0 正常。初始管理员、新建账号、被重置密码后置 1',
  created_at    DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at    DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统用户表';

-- ---------------------------------------------------------------------
-- 联系人表
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS contact (
  id         BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主键ID',
  name       VARCHAR(50)  NOT NULL COMMENT '往来对象姓名（可能重名）',
  address    VARCHAR(200) NOT NULL DEFAULT '' COMMENT '对方地址：同名对象靠地址区分，必填项按业务规则校验',
  remark     VARCHAR(500) COMMENT '备注',
  status     TINYINT NOT NULL DEFAULT 1
             COMMENT '状态：1 启用 / 0 停用。对象不删除，停用后不再出现在选择列表，历史记录照常显示',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_contact_name_address (name, address) COMMENT '姓名+地址唯一，防止同一个对象重复建档',
  KEY idx_contact_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='往来联系人表';

-- ---------------------------------------------------------------------
-- 人情往来记录表
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS gift_record (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主键ID',
  contact_id    BIGINT NOT NULL COMMENT '关联联系人ID',
  record_kind   VARCHAR(10) NOT NULL DEFAULT 'gift' COMMENT '记录类型：gift 人情往来 / debt 借还',
  debt_sub_type VARCHAR(10) NULL COMMENT '借还子类型：lend 借出 / collect 收回 / borrow 借入 / repay 偿还',
  record_date   DATE NOT NULL COMMENT '人情发生日期（仅年月日）',
  reason        VARCHAR(50)  COMMENT '事由：结婚、满月、乔迁、生日、丧事等',
  gift_category VARCHAR(20)  COMMENT '礼品类型：现金、微信、实物、烟酒、请客、其他',
  amount        DECIMAL(12,2) COMMENT '金额（现金类填写，实物可空）',
  gift_content  VARCHAR(200) COMMENT '礼品明细：金额或物品名称',
  direction     VARCHAR(10) NULL COMMENT '人情方向：收到、送出（借还记录为空）',
  remark        VARCHAR(500) COMMENT '备注',
  creator_id    BIGINT NOT NULL COMMENT '录入人用户ID',
  status        TINYINT NOT NULL DEFAULT 1
                COMMENT '状态：1 正常 / 0 已作废。记录不删除，作废后不计入统计与导出，可恢复',
  version       INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号，防止多人同时修改覆盖',
  created_at    DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '记录录入时间',
  updated_at    DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录更新时间',
  INDEX idx_contact_id (contact_id),
  INDEX idx_record_kind (record_kind),
  INDEX idx_record_date (record_date),
  INDEX idx_direction (direction),
  INDEX idx_creator_id (creator_id),
  CONSTRAINT fk_record_contact FOREIGN KEY (contact_id) REFERENCES contact(id) ON DELETE RESTRICT,
  CONSTRAINT fk_record_creator FOREIGN KEY (creator_id) REFERENCES sys_user(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='人情往来记录表';

-- ---------------------------------------------------------------------
-- 操作日志表（业务操作）
-- 增删改、导出、备份下载这些动作落这里，只有管理员能查
-- 不建外键：账号停用或对象删除后，日志里的痕迹要留着
-- 登录相关的记录单独落在下面的 auth_log，不混进来，也不进备份包
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS op_log (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主键ID',
  user_id     BIGINT       COMMENT '操作人用户ID，登录失败时为空',
  username    VARCHAR(50)  COMMENT '操作人账号，登录失败时为尝试登录的账号',
  real_name   VARCHAR(50)  COMMENT '操作人姓名，按当时的值留存',
  action      VARCHAR(32)  NOT NULL COMMENT '操作编码：RECORD_CREATE / CONTACT_UPDATE / USER_DISABLE 等',
  target_type VARCHAR(20)  COMMENT '对象类型：RECORD 记录 / CONTACT 对象 / USER 账号 / BACKUP 备份',
  target_id   BIGINT       COMMENT '对象ID，没有具体对象时为空',
  detail      VARCHAR(500) COMMENT '中文详情，直接给人看',
  ip          VARCHAR(64)  COMMENT '来源IP，取 X-Forwarded-For 第一段',
  result      TINYINT      NOT NULL DEFAULT 1 COMMENT '结果：1 成功 / 0 失败',
  created_at  DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '发生时间',
  INDEX idx_oplog_created (created_at),
  INDEX idx_oplog_user (user_id),
  INDEX idx_oplog_action (action)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='操作日志表';

-- ---------------------------------------------------------------------
-- 登录日志表
-- 每次登录、失败、锁定落一条；只有管理员能查
-- 刻意不进备份包：这是流水且会持续增长，备份只留账本本身
-- 备份包里只带这张表的空结构，恢复后表在、数据空
-- ---------------------------------------------------------------------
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

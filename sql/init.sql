-- =====================================================================
-- 人情账本 gift_ledger 初始化建表脚本（MySQL 8.0 / InnoDB / utf8mb4）
-- 角色：admin 管理员 / normal 录入用户 / viewer 只读用户
-- =====================================================================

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
  record_date   DATE NOT NULL COMMENT '人情发生日期（仅年月日）',
  reason        VARCHAR(50)  COMMENT '事由：结婚、满月、乔迁、生日、丧事等',
  gift_category VARCHAR(20)  COMMENT '礼品类型：现金、微信、实物、烟酒、请客、其他',
  amount        DECIMAL(12,2) COMMENT '金额（现金类填写，实物可空）',
  gift_content  VARCHAR(200) COMMENT '礼品明细：金额或物品名称',
  direction     VARCHAR(10) NOT NULL COMMENT '方向：收到、送出',
  remark        VARCHAR(500) COMMENT '备注',
  creator_id    BIGINT NOT NULL COMMENT '录入人用户ID',
  version       INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号，防止多人同时修改覆盖',
  created_at    DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '记录录入时间',
  updated_at    DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录更新时间',
  INDEX idx_contact_id (contact_id),
  INDEX idx_record_date (record_date),
  INDEX idx_direction (direction),
  INDEX idx_creator_id (creator_id),
  CONSTRAINT fk_record_contact FOREIGN KEY (contact_id) REFERENCES contact(id) ON DELETE RESTRICT,
  CONSTRAINT fk_record_creator FOREIGN KEY (creator_id) REFERENCES sys_user(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='人情往来记录表';

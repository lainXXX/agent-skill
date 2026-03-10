/*
健身房管理系统数据库初始化脚本

说明：创建健身房管理系统数据库，包含会员管理、课程预约、教练管理、设备管理、财务等核心模块

创建时间：2026-01-17
*/

-- ---------------------------------------------------------
-- 1. 创建并使用数据库
-- ---------------------------------------------------------
CREATE DATABASE IF NOT EXISTS `gym_management`
DEFAULT CHARACTER SET utf8mb4
COLLATE utf8mb4_general_ci;

USE `gym_management`;


-- ---------------------------------------------------------
-- 2. 会员表 (Table: members)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `members`;
CREATE TABLE `members` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `member_no` VARCHAR(20) NOT NULL COMMENT '会员编号（唯一）',
    `name` VARCHAR(50) NOT NULL COMMENT '会员姓名',
    `gender` TINYINT(1) DEFAULT 1 COMMENT '性别: 1-男, 2-女',
    `mobile` VARCHAR(20) NOT NULL COMMENT '手机号',
    `email` VARCHAR(100) DEFAULT NULL COMMENT '邮箱',
    `birthday` DATE DEFAULT NULL COMMENT '生日',
    `id_card` VARCHAR(18) DEFAULT NULL COMMENT '身份证号',
    `address` VARCHAR(255) DEFAULT NULL COMMENT '地址',
    `emergency_contact` VARCHAR(50) DEFAULT NULL COMMENT '紧急联系人',
    `emergency_phone` VARCHAR(20) DEFAULT NULL COMMENT '紧急联系电话',
    `avatar_url` VARCHAR(255) DEFAULT NULL COMMENT '头像URL',
    `blood_type` VARCHAR(5) DEFAULT NULL COMMENT '血型',
    `health_status` TEXT DEFAULT NULL COMMENT '健康状况备注',
    `status` TINYINT(1) DEFAULT 1 COMMENT '状态: 1-正常, 2-暂停, 3-注销',
    `register_date` DATE DEFAULT NULL COMMENT '注册日期',
    `last_visit_date` DATETIME DEFAULT NULL COMMENT '最近到店时间',
    `total_visits` INT DEFAULT 0 COMMENT '累计到店次数',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',

    -- 索引定义
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_member_no` (`member_no`),
    UNIQUE KEY `uk_mobile` (`mobile`),
    INDEX `idx_name` (`name`),
    INDEX `idx_status` (`status`),
    INDEX `idx_register_date` (`register_date`),
    INDEX `idx_last_visit` (`last_visit_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='会员信息表';


-- ---------------------------------------------------------
-- 3. 教练表 (Table: trainers)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `trainers`;
CREATE TABLE `trainers` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `trainer_no` VARCHAR(20) NOT NULL COMMENT '教练编号',
    `name` VARCHAR(50) NOT NULL COMMENT '教练姓名',
    `gender` TINYINT(1) DEFAULT 1 COMMENT '性别: 1-男, 2-女',
    `mobile` VARCHAR(20) NOT NULL COMMENT '手机号',
    `email` VARCHAR(100) DEFAULT NULL COMMENT '邮箱',
    `avatar_url` VARCHAR(255) DEFAULT NULL COMMENT '头像URL',
    `specialty` VARCHAR(100) DEFAULT NULL COMMENT '专长领域',
    `certifications` TEXT DEFAULT NULL COMMENT '资质证书',
    `experience_years` INT DEFAULT 0 COMMENT '从业年限',
    `bio` TEXT DEFAULT NULL COMMENT '个人简介',
    `hourly_rate` DECIMAL(10,2) DEFAULT 0.00 COMMENT '课时费（元/小时）',
    `rating` DECIMAL(3,2) DEFAULT 5.00 COMMENT '评分（1.00-5.00）',
    `total_reviews` INT DEFAULT 0 COMMENT '评价总数',
    `status` TINYINT(1) DEFAULT 1 COMMENT '状态: 1-在职, 2-离职, 3-休假',
    `hire_date` DATE DEFAULT NULL COMMENT '入职日期',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',

    -- 索引定义
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_trainer_no` (`trainer_no`),
    UNIQUE KEY `uk_mobile` (`mobile`),
    INDEX `idx_name` (`name`),
    INDEX `idx_status` (`status`),
    INDEX `idx_rating` (`rating`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='教练信息表';


-- ---------------------------------------------------------
-- 4. 会员卡套餐表 (Table: memberships)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `memberships`;
CREATE TABLE `memberships` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `name` VARCHAR(50) NOT NULL COMMENT '套餐名称',
    `type` TINYINT(1) NOT NULL COMMENT '类型: 1-次卡, 2-期限卡, 3-年卡',
    `duration_days` INT DEFAULT NULL COMMENT '有效天数（期限卡/年卡）',
    `session_count` INT DEFAULT NULL COMMENT '次数（次卡）',
    `price` DECIMAL(10,2) NOT NULL COMMENT '价格（元）',
    `original_price` DECIMAL(10,2) DEFAULT NULL COMMENT '原价（元）',
    `description` TEXT DEFAULT NULL COMMENT '套餐描述',
    `is_active` TINYINT(1) DEFAULT 1 COMMENT '是否启用: 1-启用, 0-停用',
    `sort_order` INT DEFAULT 0 COMMENT '排序顺序',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',

    -- 索引定义
    PRIMARY KEY (`id`),
    INDEX `idx_type` (`type`),
    INDEX `idx_is_active` (`is_active`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='会员卡套餐表';


-- ---------------------------------------------------------
-- 5. 会员套餐关联表 (Table: member_memberships)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `member_memberships`;
CREATE TABLE `member_memberships` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `member_id` BIGINT UNSIGNED NOT NULL COMMENT '会员ID，关联members.id',
    `membership_id` BIGINT UNSIGNED NOT NULL COMMENT '套餐ID，关联memberships.id',
    `card_no` VARCHAR(30) NOT NULL COMMENT '卡号',
    `start_date` DATE NOT NULL COMMENT '开始日期',
    `end_date` DATE DEFAULT NULL COMMENT '结束日期',
    `remaining_sessions` INT DEFAULT NULL COMMENT '剩余次数',
    `total_sessions` INT DEFAULT NULL COMMENT '总次数',
    `status` TINYINT(1) DEFAULT 1 COMMENT '状态: 1-有效, 2-已过期, 3-已用完',
    `purchase_amount` DECIMAL(10,2) DEFAULT 0.00 COMMENT '购买金额',
    `purchase_date` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '购买时间',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',

    -- 索引定义
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_card_no` (`card_no`),
    INDEX `idx_member_id` (`member_id`),
    INDEX `idx_membership_id` (`membership_id`),
    INDEX `idx_status` (`status`),
    INDEX `idx_end_date` (`end_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='会员套餐关联表';


-- ---------------------------------------------------------
-- 6. 课程表 (Table: courses)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `courses`;
CREATE TABLE `courses` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `name` VARCHAR(50) NOT NULL COMMENT '课程名称',
    `category` VARCHAR(50) DEFAULT NULL COMMENT '课程类别',
    `description` TEXT DEFAULT NULL COMMENT '课程描述',
    `duration_minutes` INT DEFAULT 60 COMMENT '课程时长（分钟）',
    `max_capacity` INT DEFAULT 10 COMMENT '最大人数',
    `difficulty` TINYINT(1) DEFAULT 1 COMMENT '难度: 1-初级, 2-中级, 3-高级',
    `calories_burned` INT DEFAULT NULL COMMENT '消耗卡路里（估算）',
    `cover_image_url` VARCHAR(255) DEFAULT NULL COMMENT '封面图片URL',
    `is_active` TINYINT(1) DEFAULT 1 COMMENT '是否启用: 1-启用, 0-停用',
    `sort_order` INT DEFAULT 0 COMMENT '排序顺序',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',

    -- 索引定义
    PRIMARY KEY (`id`),
    INDEX `idx_category` (`category`),
    INDEX `idx_difficulty` (`difficulty`),
    INDEX `idx_is_active` (`is_active`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='课程信息表';


-- ---------------------------------------------------------
-- 7. 课程排期表 (Table: course_schedules)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `course_schedules`;
CREATE TABLE `course_schedules` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `course_id` BIGINT UNSIGNED NOT NULL COMMENT '课程ID，关联courses.id',
    `trainer_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '教练ID，关联trainers.id',
    `schedule_date` DATE NOT NULL COMMENT '排期日期',
    `start_time` TIME NOT NULL COMMENT '开始时间',
    `end_time` TIME NOT NULL COMMENT '结束时间',
    `location` VARCHAR(50) DEFAULT NULL COMMENT '上课地点',
    `current_bookings` INT DEFAULT 0 COMMENT '当前预约人数',
    `max_capacity` INT DEFAULT 10 COMMENT '最大容量',
    `status` TINYINT(1) DEFAULT 1 COMMENT '状态: 1-可预约, 2-已满员, 3-已取消',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',

    -- 索引定义
    PRIMARY KEY (`id`),
    INDEX `idx_course_id` (`course_id`),
    INDEX `idx_trainer_id` (`trainer_id`),
    INDEX `idx_schedule_date` (`schedule_date`),
    INDEX `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='课程排期表';


-- ---------------------------------------------------------
-- 8. 课程预约表 (Table: bookings)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `bookings`;
CREATE TABLE `bookings` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `booking_no` VARCHAR(30) NOT NULL COMMENT '预约编号',
    `member_id` BIGINT UNSIGNED NOT NULL COMMENT '会员ID，关联members.id',
    `schedule_id` BIGINT UNSIGNED NOT NULL COMMENT '排期ID，关联course_schedules.id',
    `course_id` BIGINT UNSIGNED NOT NULL COMMENT '课程ID，关联courses.id',
    `booking_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '预约时间',
    `check_in_time` DATETIME DEFAULT NULL COMMENT '签到时间',
    `status` TINYINT(1) DEFAULT 1 COMMENT '状态: 1-已预约, 2-已签到, 3-已取消, 4-缺席',
    `cancel_reason` VARCHAR(255) DEFAULT NULL COMMENT '取消原因',
    `rating` TINYINT(1) DEFAULT NULL COMMENT '评分: 1-5分',
    `feedback` TEXT DEFAULT NULL COMMENT '反馈内容',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',

    -- 索引定义
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_booking_no` (`booking_no`),
    INDEX `idx_member_id` (`member_id`),
    INDEX `idx_schedule_id` (`schedule_id`),
    INDEX `idx_course_id` (`course_id`),
    INDEX `idx_booking_time` (`booking_time`),
    INDEX `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='课程预约表';


-- ---------------------------------------------------------
-- 9. 设备表 (Table: equipment)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `equipment`;
CREATE TABLE `equipment` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `equipment_no` VARCHAR(20) NOT NULL COMMENT '设备编号',
    `name` VARCHAR(50) NOT NULL COMMENT '设备名称',
    `category` VARCHAR(50) DEFAULT NULL COMMENT '设备类别',
    `brand` VARCHAR(50) DEFAULT NULL COMMENT '品牌',
    `model` VARCHAR(50) DEFAULT NULL COMMENT '型号',
    `purchase_date` DATE DEFAULT NULL COMMENT '购买日期',
    `purchase_price` DECIMAL(10,2) DEFAULT NULL COMMENT '购买价格',
    `warranty_months` INT DEFAULT NULL COMMENT '保修期（月）',
    `location` VARCHAR(50) DEFAULT NULL COMMENT '存放位置',
    `status` TINYINT(1) DEFAULT 1 COMMENT '状态: 1-正常, 2-维修中, 3-已报废',
    `last_maintenance_date` DATE DEFAULT NULL COMMENT '上次维护日期',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',

    -- 索引定义
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_equipment_no` (`equipment_no`),
    INDEX `idx_category` (`category`),
    INDEX `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='设备信息表';


-- ---------------------------------------------------------
-- 10. 设备维护记录表 (Table: equipment_maintenance)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `equipment_maintenance`;
CREATE TABLE `equipment_maintenance` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `equipment_id` BIGINT UNSIGNED NOT NULL COMMENT '设备ID，关联equipment.id',
    `maintenance_type` TINYINT(1) NOT NULL COMMENT '维护类型: 1-日常保养, 2-故障维修, 3-定期检修',
    `maintenance_date` DATE NOT NULL COMMENT '维护日期',
    `maintainer` VARCHAR(50) DEFAULT NULL COMMENT '维护人员',
    `cost` DECIMAL(10,2) DEFAULT 0.00 COMMENT '维护费用',
    `description` TEXT DEFAULT NULL COMMENT '维护描述',
    `next_maintenance_date` DATE DEFAULT NULL COMMENT '下次维护日期',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',

    -- 索引定义
    PRIMARY KEY (`id`),
    INDEX `idx_equipment_id` (`equipment_id`),
    INDEX `idx_maintenance_date` (`maintenance_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='设备维护记录表';


-- ---------------------------------------------------------
-- 11. 支付记录表 (Table: payments)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `payments`;
CREATE TABLE `payments` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `payment_no` VARCHAR(30) NOT NULL COMMENT '支付编号',
    `member_id` BIGINT UNSIGNED NOT NULL COMMENT '会员ID，关联members.id',
    `payment_type` TINYINT(1) NOT NULL COMMENT '支付类型: 1-会员卡, 2-私教课, 3-商品',
    `related_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '关联ID（会员卡/私教课等）',
    `amount` DECIMAL(10,2) NOT NULL COMMENT '支付金额',
    `payment_method` TINYINT(1) DEFAULT 1 COMMENT '支付方式: 1-现金, 2-微信, 3-支付宝, 4-刷卡',
    `payment_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '支付时间',
    `status` TINYINT(1) DEFAULT 1 COMMENT '状态: 1-成功, 2-失败, 3-退款',
    `operator` VARCHAR(50) DEFAULT NULL COMMENT '操作员',
    `remark` VARCHAR(255) DEFAULT NULL COMMENT '备注',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',

    -- 索引定义
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_payment_no` (`payment_no`),
    INDEX `idx_member_id` (`member_id`),
    INDEX `idx_payment_type` (`payment_type`),
    INDEX `idx_payment_time` (`payment_time`),
    INDEX `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='支付记录表';


-- ---------------------------------------------------------
-- 12. 签到记录表 (Table: checkins)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `checkins`;
CREATE TABLE `checkins` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `member_id` BIGINT UNSIGNED NOT NULL COMMENT '会员ID，关联members.id',
    `check_in_time` DATETIME NOT NULL COMMENT '签到时间',
    `check_out_time` DATETIME DEFAULT NULL COMMENT '签退时间',
    `duration_minutes` INT DEFAULT NULL COMMENT '停留时长（分钟）',
    `check_in_type` TINYINT(1) DEFAULT 1 COMMENT '签到类型: 1-自由训练, 2-课程, 3-私教',
    `related_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '关联ID（课程/私教等）',
    `device_usage` TEXT DEFAULT NULL COMMENT '使用的设备',
    `notes` VARCHAR(255) DEFAULT NULL COMMENT '备注',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',

    -- 索引定义
    PRIMARY KEY (`id`),
    INDEX `idx_member_id` (`member_id`),
    INDEX `idx_check_in_time` (`check_in_time`),
    INDEX `idx_check_in_type` (`check_in_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='签到记录表';


-- ---------------------------------------------------------
-- 13. 插入静态配置数据（<20条）
-- ---------------------------------------------------------

-- 会员卡套餐数据
INSERT INTO `memberships` (`name`, `type`, `duration_days`, `session_count`, `price`, `original_price`, `description`) VALUES
('月卡', 2, 30, NULL, 299.00, 399.00, '30天无限次畅练'),
('季卡', 2, 90, NULL, 799.00, 999.00, '90天无限次畅练'),
('年卡', 2, 365, NULL, 1999.00, 2999.00, '365天无限次畅练'),
('10次卡', 1, NULL, 10, 499.00, 599.00, '有效期内使用10次'),
('20次卡', 1, NULL, 20, 899.00, 999.00, '有效期内使用20次'),
('50次卡', 1, NULL, 50, 1999.00, 2499.00, '有效期内使用50次');

-- 课程数据
INSERT INTO `courses` (`name`, `category`, `description`, `duration_minutes`, `max_capacity`, `difficulty`, `calories_burned`) VALUES
('瑜伽基础', '瑜伽', '适合初学者的瑜伽课程', 60, 15, 1, 200),
('力量训练', '力量', '全身力量训练，增强肌肉', 60, 10, 2, 400),
('HIIT燃脂', '有氧', '高强度间歇训练，快速燃脂', 45, 12, 3, 500),
('普拉提', '拉伸', '改善体态，增强核心', 60, 15, 1, 180),
('动感单车', '有氧', '激情单车，大量燃脂', 45, 20, 2, 450),
('拳击入门', '格斗', '基础拳击技巧训练', 60, 10, 1, 350),
('核心训练', '力量', '专注核心肌群训练', 45, 12, 2, 250),
('尊巴舞蹈', '舞蹈', '欢快舞蹈，快乐健身', 60, 20, 1, 300);

-- 设备数据
INSERT INTO `equipment` (`equipment_no`, `name`, `category`, `brand`, `location`, `status`) VALUES
('EQ001', '跑步机A1', '有氧', '乔山', 'A区', 1),
('EQ002', '跑步机A2', '有氧', '乔山', 'A区', 1),
('EQ003', '椭圆机B1', '有氧', '必确', 'B区', 1),
('EQ004', '动感单车C1', '有氧', '力健', 'C区', 1),
('EQ005', '哑铃架D1', '力量', '力健', 'D区', 1),
('EQ006', '史密斯架E1', '力量', '必确', 'E区', 1),
('EQ007', '瑜伽垫F1', '配件', 'NIKE', 'F区', 1),
('EQ008', '瑜伽垫F2', '配件', 'NIKE', 'F区', 1);

-- 教练数据
INSERT INTO `trainers` (`trainer_no`, `name`, `gender`, `mobile`, `specialty`, `experience_years`, `hourly_rate`) VALUES
('T001', '张教练', 1, '13800001001', '瑜伽,普拉提', 5, 200.00),
('T002', '李教练', 1, '13800001002', '力量训练,HIIT', 8, 250.00),
('T003', '王教练', 2, '13800001003', '动感单车,有氧', 6, 180.00),
('T004', '赵教练', 1, '13800001004', '拳击,格斗', 10, 300.00),
('T005', '刘教练', 2, '13800001005', '舞蹈,尊巴', 4, 200.00);

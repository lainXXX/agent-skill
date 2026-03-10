/*
小区业务管理系统 - 数据库初始化脚本

说明：创建 community_db 数据库及核心业务表

创建时间：2025-01
*/

-- ---------------------------------------------------------
-- 1. 创建并使用数据库
-- ---------------------------------------------------------
CREATE DATABASE IF NOT EXISTS `community_db` 
DEFAULT CHARACTER SET utf8mb4 
COLLATE utf8mb4_general_ci;

USE `community_db`;


-- ---------------------------------------------------------
-- 2. 业主信息表 (Table: owners)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `owners`;
CREATE TABLE `owners` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `name` VARCHAR(50) NOT NULL COMMENT '业主姓名',
    `mobile` VARCHAR(20) NOT NULL COMMENT '手机号',
    `id_card` VARCHAR(20) DEFAULT NULL COMMENT '身份证号',
    `gender` TINYINT DEFAULT 1 COMMENT '性别: 1-男, 2-女, 0-未知',
    `status` TINYINT DEFAULT 1 COMMENT '状态: 1-正常, 0-禁用',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    
    -- 索引定义
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_mobile` (`mobile`),
    INDEX `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='业主信息表';


-- ---------------------------------------------------------
-- 3. 房产信息表 (Table: houses)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `houses`;
CREATE TABLE `houses` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `building` VARCHAR(20) NOT NULL COMMENT '楼栋号',
    `unit` VARCHAR(10) NOT NULL COMMENT '单元号',
    `room_no` VARCHAR(20) NOT NULL COMMENT '房号',
    `area` DECIMAL(10,2) DEFAULT NULL COMMENT '房屋面积(平方米)',
    `owner_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '关联业主ID',
    `status` TINYINT DEFAULT 1 COMMENT '状态: 1-已售, 0-未售, 2-出租',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    
    -- 索引定义
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_room` (`building`, `unit`, `room_no`),
    INDEX `idx_owner_id` (`owner_id`),
    INDEX `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='房产信息表';


-- ---------------------------------------------------------
-- 4. 停车位表 (Table: parking_spaces)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `parking_spaces`;
CREATE TABLE `parking_spaces` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `space_no` VARCHAR(20) NOT NULL COMMENT '车位编号',
    `space_type` TINYINT DEFAULT 1 COMMENT '车位类型: 1-地上, 2-地下',
    `owner_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '关联业主ID',
    `status` TINYINT DEFAULT 0 COMMENT '状态: 0-空闲, 1-已租用, 2-已购买',
    `monthly_fee` DECIMAL(10,2) DEFAULT 0.00 COMMENT '月租费',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    
    -- 索引定义
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_space_no` (`space_no`),
    INDEX `idx_owner_id` (`owner_id`),
    INDEX `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='停车位表';


-- ---------------------------------------------------------
-- 5. 车辆信息表 (Table: vehicles)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `vehicles`;
CREATE TABLE `vehicles` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `owner_id` BIGINT UNSIGNED NOT NULL COMMENT '关联业主ID',
    `plate_no` VARCHAR(20) NOT NULL COMMENT '车牌号',
    `brand` VARCHAR(50) DEFAULT NULL COMMENT '品牌型号',
    `color` VARCHAR(20) DEFAULT NULL COMMENT '车辆颜色',
    `parking_space_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '关联停车位ID',
    `status` TINYINT DEFAULT 1 COMMENT '状态: 1-正常, 0-禁用',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    
    -- 索引定义
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_plate_no` (`plate_no`),
    INDEX `idx_owner_id` (`owner_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='车辆信息表';


-- ---------------------------------------------------------
-- 6. 报修表 (Table: repairs)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `repairs`;
CREATE TABLE `repairs` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `owner_id` BIGINT UNSIGNED NOT NULL COMMENT '报修人ID',
    `house_id` BIGINT UNSIGNED NOT NULL COMMENT '房屋ID',
    `repair_type` TINYINT NOT NULL COMMENT '报修类型: 1-水电, 2-门窗, 3-电梯, 4-其他',
    `description` TEXT NOT NULL COMMENT '报修描述',
    `images` VARCHAR(500) DEFAULT NULL COMMENT '图片地址(多图逗号分隔)',
    `status` TINYINT DEFAULT 1 COMMENT '状态: 1-待处理, 2-处理中, 3-已完成, 4-已取消',
    `handler_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '处理人ID',
    `handle_remark` TEXT DEFAULT NULL COMMENT '处理备注',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    
    -- 索引定义
    PRIMARY KEY (`id`),
    INDEX `idx_owner_id` (`owner_id`),
    INDEX `idx_house_id` (`house_id`),
    INDEX `idx_status` (`status`),
    INDEX `idx_created_at` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='报修表';


-- ---------------------------------------------------------
-- 7. 访客表 (Table: visitors)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `visitors`;
CREATE TABLE `visitors` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `owner_id` BIGINT UNSIGNED NOT NULL COMMENT '被访业主ID',
    `visitor_name` VARCHAR(50) NOT NULL COMMENT '访客姓名',
    `visitor_mobile` VARCHAR(20) NOT NULL COMMENT '访客手机号',
    `id_card` VARCHAR(20) DEFAULT NULL COMMENT '访客身份证号',
    `visit_purpose` VARCHAR(100) DEFAULT NULL COMMENT '来访事由',
    `plate_no` VARCHAR(20) DEFAULT NULL COMMENT '车牌号',
    `enter_time` DATETIME DEFAULT NULL COMMENT '进入时间',
    `leave_time` DATETIME DEFAULT NULL COMMENT '离开时间',
    `status` TINYINT DEFAULT 1 COMMENT '状态: 1-已登记, 2-已离开, 0-已取消',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '登记时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    
    -- 索引定义
    PRIMARY KEY (`id`),
    INDEX `idx_owner_id` (`owner_id`),
    INDEX `idx_enter_time` (`enter_time`),
    INDEX `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='访客登记表';


-- ---------------------------------------------------------
-- 8. 通知公告表 (Table: notices)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `notices`;
CREATE TABLE `notices` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `title` VARCHAR(100) NOT NULL COMMENT '公告标题',
    `content` TEXT NOT NULL COMMENT '公告内容',
    `notice_type` TINYINT DEFAULT 1 COMMENT '公告类型: 1-系统通知, 2-缴费提醒, 3-活动通知, 4-维修通知',
    `target_scope` TINYINT DEFAULT 0 COMMENT '发布范围: 0-全体业主, 1-指定楼栋',
    `target_building` VARCHAR(20) DEFAULT NULL COMMENT '指定楼栋(多个逗号分隔)',
    `publisher` VARCHAR(50) DEFAULT NULL COMMENT '发布人',
    `is_top` TINYINT DEFAULT 0 COMMENT '是否置顶: 0-否, 1-是',
    `status` TINYINT DEFAULT 1 COMMENT '状态: 1-已发布, 0-草稿',
    `publish_at` DATETIME DEFAULT NULL COMMENT '发布时间',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    
    -- 索引定义
    PRIMARY KEY (`id`),
    INDEX `idx_notice_type` (`notice_type`),
    INDEX `idx_status` (`status`),
    INDEX `idx_publish_at` (`publish_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='通知公告表';


-- ---------------------------------------------------------
-- 9. 物业费表 (Table: property_fees)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `property_fees`;
CREATE TABLE `property_fees` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `owner_id` BIGINT UNSIGNED NOT NULL COMMENT '业主ID',
    `house_id` BIGINT UNSIGNED NOT NULL COMMENT '房屋ID',
    `fee_year` SMALLINT NOT NULL COMMENT '费用年份',
    `fee_month` TINYINT NOT NULL COMMENT '费用月份',
    `fee_type` TINYINT DEFAULT 1 COMMENT '费用类型: 1-物业费, 2-水费, 3-电费, 4-燃气费',
    `amount` DECIMAL(10,2) NOT NULL COMMENT '金额',
    `status` TINYINT DEFAULT 0 COMMENT '缴费状态: 0-未缴, 1-已缴, 2-已逾期',
    `pay_method` TINYINT DEFAULT NULL COMMENT '支付方式: 1-微信, 2-支付宝, 3-现金, 4-银行转账',
    `pay_time` DATETIME DEFAULT NULL COMMENT '缴费时间',
    `remark` VARCHAR(200) DEFAULT NULL COMMENT '备注',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    
    -- 索引定义
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_fee` (`owner_id`, `house_id`, `fee_year`, `fee_month`, `fee_type`),
    INDEX `idx_status` (`status`),
    INDEX `idx_pay_time` (`pay_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='物业费表';


-- ---------------------------------------------------------
-- 10. 系统管理员表 (Table: admins)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `admins`;
CREATE TABLE `admins` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `username` VARCHAR(50) NOT NULL COMMENT '管理员用户名',
    `password` VARCHAR(128) NOT NULL COMMENT '密码(加密存储)',
    `real_name` VARCHAR(50) DEFAULT NULL COMMENT '真实姓名',
    `mobile` VARCHAR(20) DEFAULT NULL COMMENT '手机号',
    `role` TINYINT DEFAULT 1 COMMENT '角色: 1-超级管理员, 2-物业管理员, 3-门卫',
    `status` TINYINT DEFAULT 1 COMMENT '状态: 1-正常, 0-禁用',
    `last_login_at` DATETIME DEFAULT NULL COMMENT '最后登录时间',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    
    -- 索引定义
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_username` (`username`),
    INDEX `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统管理员表';


-- ---------------------------------------------------------
-- 11. 初始化演示数据
-- ---------------------------------------------------------

-- 插入管理员账号 (密码: admin123)
INSERT INTO `admins` (`username`, `password`, `real_name`, `mobile`, `role`) VALUES 
('admin', 'e10adc3949ba59abbe56e057f20f883e', '系统管理员', '13800138000', 1);

-- 插入业主数据
INSERT INTO `owners` (`name`, `mobile`, `id_card`, `gender`) VALUES 
('张三', '13800138001', '110101199001011234', 1),
('李四', '13800138002', '110101199002021235', 2),
('王五', '13800138003', '110101199003031236', 1),
('赵六', '13800138004', '110101199004041237', 1);

-- 插入房产数据
INSERT INTO `houses` (`building`, `unit`, `room_no`, `area`, `owner_id`, `status`) VALUES 
('A栋', '1单元', '101', 89.50, 1, 1),
('A栋', '1单元', '102', 89.50, 2, 1),
('A栋', '2单元', '201', 110.00, 3, 1),
('B栋', '1单元', '101', 95.00, 4, 1),
('B栋', '1单元', '102', 95.00, NULL, 0);

-- 插入停车位数据
INSERT INTO `parking_spaces` (`space_no`, `space_type`, `owner_id`, `status`, `monthly_fee`) VALUES 
('A-001', 2, 1, 1, 300.00),
('A-002', 2, 2, 1, 300.00),
('A-003', 2, NULL, 0, 300.00),
('B-001', 2, NULL, 0, 250.00),
('B-002', 2, NULL, 0, 250.00);

-- 插入车辆数据
INSERT INTO `vehicles` (`owner_id`, `plate_no`, `brand`, `color`, `parking_space_id`) VALUES 
(1, '京A12345', '大众帕萨特', '黑色', 1),
(2, '京A67890', '宝马530Li', '白色', 2);

-- 插入公告数据
INSERT INTO `notices` (`title`, `content`, `notice_type`, `publisher`, `is_top`, `status`, `publish_at`) VALUES 
('欢迎入住小区', '尊敬的业主，欢迎您入住小区！请遵守小区各项管理制度，共同营造美好家园。', 1, '物业中心', 1, 1, NOW()),
('物业费缴纳通知', '请各位业主于每月10日前缴纳当月物业费，逾期将产生滞纳金。', 2, '物业中心', 0, 1, NOW()),
('电梯维护保养通知', '本周六将对小区内所有电梯进行例行维护保养，届时请勿使用电梯。', 4, '物业中心', 0, 1, NOW());

-- 插入报修数据
INSERT INTO `repairs` (`owner_id`, `house_id`, `repair_type`, `description`, `status`, `handler_id`, `created_at`) VALUES 
(1, 1, 1, '厨房水龙头漏水', 3, 1, DATE_SUB(NOW(), INTERVAL 3 DAY)),
(2, 2, 3, '电梯按钮不灵敏', 2, 1, DATE_SUB(NOW(), INTERVAL 1 DAY));

-- 插入访客数据
INSERT INTO `visitors` (`owner_id`, `visitor_name`, `visitor_mobile`, `visit_purpose`, `enter_time`, `status`) VALUES 
(1, '王先生', '13900139001', '送货', DATE_SUB(NOW(), INTERVAL 2 HOUR), 1),
(2, '李女士', '13900139002', '探访', DATE_SUB(NOW(), INTERVAL 5 HOUR), 2);

/*
甜品店管理系统数据库架构

包含模块：
1. 商品管理 - 甜品分类、商品、配方、原材料
2. 库存管理 - 库存、供应商、采购
3. 订单管理 - 订单、订单明细、支付
4. 会员系统 - 会员、等级、积分
5. 员工管理 - 员工、职位、排班、考勤

创建时间：2026-01-17
*/

-- ---------------------------------------------------------
-- 1. 创建并使用数据库
-- ---------------------------------------------------------
CREATE DATABASE IF NOT EXISTS `cake_shop_db`
DEFAULT CHARACTER SET utf8mb4
COLLATE utf8mb4_general_ci;

USE `cake_shop_db`;


-- ================================
-- 模块一：商品管理 (Product Management)
-- ================================

-- ---------------------------------------------------------
-- 1.1 甜品分类表
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `dessert_categories`;
CREATE TABLE `dessert_categories` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `name` VARCHAR(50) NOT NULL COMMENT '分类名称',
    `parent_id` BIGINT UNSIGNED DEFAULT 0 COMMENT '父分类ID，0表示顶级分类',
    `sort_order` INT DEFAULT 0 COMMENT '排序序号',
    `is_active` TINYINT(1) DEFAULT 1 COMMENT '是否启用: 1-启用, 0-禁用',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',

    PRIMARY KEY (`id`),
    INDEX `idx_parent_id` (`parent_id`),
    INDEX `idx_sort_order` (`sort_order`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='甜品分类表';


-- ---------------------------------------------------------
-- 1.2 原材料表
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `ingredients`;
CREATE TABLE `ingredients` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `name` VARCHAR(100) NOT NULL COMMENT '原材料名称',
    `unit` VARCHAR(20) NOT NULL COMMENT '计量单位: 克/kg/毫升/升/个/盒',
    `cost_price` DECIMAL(10, 2) DEFAULT 0.00 COMMENT '单位成本价',
    `warning_stock` DECIMAL(10, 2) DEFAULT 0.00 COMMENT '库存预警值',
    `description` VARCHAR(255) DEFAULT NULL COMMENT '描述',
    `is_active` TINYINT(1) DEFAULT 1 COMMENT '是否启用: 1-启用, 0-禁用',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ingredient_name` (`name`),
    INDEX `idx_is_active` (`is_active`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='原材料表';


-- ---------------------------------------------------------
-- 1.3 甜品商品表
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `desserts`;
CREATE TABLE `desserts` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `category_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 dessert_categories.id',
    `name` VARCHAR(100) NOT NULL COMMENT '甜品名称',
    `code` VARCHAR(50) DEFAULT NULL COMMENT '商品编码',
    `image_url` VARCHAR(500) DEFAULT NULL COMMENT '商品图片URL',
    `description` TEXT DEFAULT NULL COMMENT '商品描述',
    `sale_price` DECIMAL(10, 2) NOT NULL COMMENT '销售价格',
    `cost_price` DECIMAL(10, 2) DEFAULT 0.00 COMMENT '成本价格',
    `production_time` INT DEFAULT 0 COMMENT '制作时间(分钟)',
    `is_seasonal` TINYINT(1) DEFAULT 0 COMMENT '是否季节限定: 1-是, 0-否',
    `is_active` TINYINT(1) DEFAULT 1 COMMENT '是否上架: 1-上架, 0-下架',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_dessert_code` (`code`),
    INDEX `idx_category_id` (`category_id`),
    INDEX `idx_is_active` (`is_active`),
    INDEX `idx_is_seasonal` (`is_seasonal`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='甜品商品表';


-- ---------------------------------------------------------
-- 1.4 甜品配方表 (商品-原材料关联)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `dessert_recipes`;
CREATE TABLE `dessert_recipes` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `dessert_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 desserts.id',
    `ingredient_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 ingredients.id',
    `quantity` DECIMAL(10, 2) NOT NULL COMMENT '用量',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_dessert_ingredient` (`dessert_id`, `ingredient_id`),
    INDEX `idx_dessert_id` (`dessert_id`),
    INDEX `idx_ingredient_id` (`ingredient_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='甜品配方表';


-- ================================
-- 模块二：库存管理 (Inventory Management)
-- ================================

-- ---------------------------------------------------------
-- 2.1 供应商表
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `suppliers`;
CREATE TABLE `suppliers` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `name` VARCHAR(100) NOT NULL COMMENT '供应商名称',
    `contact_person` VARCHAR(50) DEFAULT NULL COMMENT '联系人',
    `phone` VARCHAR(20) DEFAULT NULL COMMENT '联系电话',
    `email` VARCHAR(100) DEFAULT NULL COMMENT '邮箱',
    `address` VARCHAR(255) DEFAULT NULL COMMENT '地址',
    `is_active` TINYINT(1) DEFAULT 1 COMMENT '是否启用: 1-启用, 0-禁用',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_supplier_name` (`name`),
    INDEX `idx_is_active` (`is_active`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='供应商表';


-- ---------------------------------------------------------
-- 2.2 库存表
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `inventory`;
CREATE TABLE `inventory` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `ingredient_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 ingredients.id',
    `quantity` DECIMAL(10, 2) DEFAULT 0.00 COMMENT '当前库存数量',
    `unit_cost` DECIMAL(10, 2) DEFAULT 0.00 COMMENT '单位成本',
    `last_purchase_date` DATE DEFAULT NULL COMMENT '最后采购日期',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ingredient_id` (`ingredient_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='库存表';


-- ---------------------------------------------------------
-- 2.3 库存变动日志表
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `inventory_logs`;
CREATE TABLE `inventory_logs` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `ingredient_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 ingredients.id',
    `change_type` TINYINT NOT NULL COMMENT '变动类型: 1-入库, 2-出库, 3-损耗, 4-盘点调整',
    `quantity` DECIMAL(10, 2) NOT NULL COMMENT '变动数量(正数增加,负数减少)',
    `before_stock` DECIMAL(10, 2) NOT NULL COMMENT '变动前库存',
    `after_stock` DECIMAL(10, 2) NOT NULL COMMENT '变动后库存',
    `reference_type` VARCHAR(50) DEFAULT NULL COMMENT '关联类型: purchase/order/production',
    `reference_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '关联单据ID',
    `remark` VARCHAR(255) DEFAULT NULL COMMENT '备注',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',

    PRIMARY KEY (`id`),
    INDEX `idx_ingredient_id` (`ingredient_id`),
    INDEX `idx_change_type` (`change_type`),
    INDEX `idx_created_at` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='库存变动日志表';


-- ---------------------------------------------------------
-- 2.4 采购订单表
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `purchase_orders`;
CREATE TABLE `purchase_orders` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `order_no` VARCHAR(50) NOT NULL COMMENT '采购单号',
    `supplier_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 suppliers.id',
    `order_date` DATE NOT NULL COMMENT '采购日期',
    `total_amount` DECIMAL(10, 2) DEFAULT 0.00 COMMENT '总金额',
    `status` TINYINT DEFAULT 1 COMMENT '状态: 1-待审核, 2-已审核, 3-已完成, 4-已取消',
    `remark` VARCHAR(255) DEFAULT NULL COMMENT '备注',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_purchase_order_no` (`order_no`),
    INDEX `idx_supplier_id` (`supplier_id`),
    INDEX `idx_order_date` (`order_date`),
    INDEX `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='采购订单表';


-- ---------------------------------------------------------
-- 2.5 采购订单明细表
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `purchase_items`;
CREATE TABLE `purchase_items` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `purchase_order_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 purchase_orders.id',
    `ingredient_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 ingredients.id',
    `quantity` DECIMAL(10, 2) NOT NULL COMMENT '采购数量',
    `unit_price` DECIMAL(10, 2) NOT NULL COMMENT '单价',
    `subtotal` DECIMAL(10, 2) NOT NULL COMMENT '小计金额',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',

    PRIMARY KEY (`id`),
    INDEX `idx_purchase_order_id` (`purchase_order_id`),
    INDEX `idx_ingredient_id` (`ingredient_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='采购订单明细表';


-- ================================
-- 模块三：订单管理 (Order Management)
-- ================================

-- ---------------------------------------------------------
-- 3.1 订单表
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `orders`;
CREATE TABLE `orders` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `order_no` VARCHAR(50) NOT NULL COMMENT '订单号',
    `member_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '关联 members.id，NULL表示非会员订单',
    `order_type` TINYINT DEFAULT 1 COMMENT '订单类型: 1-堂食, 2-打包, 3-外卖',
    `total_amount` DECIMAL(10, 2) NOT NULL COMMENT '订单总额',
    `discount_amount` DECIMAL(10, 2) DEFAULT 0.00 COMMENT '优惠金额',
    `actual_amount` DECIMAL(10, 2) NOT NULL COMMENT '实付金额',
    `status` TINYINT DEFAULT 1 COMMENT '状态: 1-待支付, 2-已支付, 3-制作中, 4-已完成, 5-已取消',
    `remark` VARCHAR(255) DEFAULT NULL COMMENT '备注',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_order_no` (`order_no`),
    INDEX `idx_member_id` (`member_id`),
    INDEX `idx_status` (`status`),
    INDEX `idx_created_at` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='订单表';


-- ---------------------------------------------------------
-- 3.2 订单明细表
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `order_items`;
CREATE TABLE `order_items` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `order_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 orders.id',
    `dessert_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 desserts.id',
    `dessert_name` VARCHAR(100) NOT NULL COMMENT '商品名称(冗余)',
    `quantity` INT NOT NULL COMMENT '数量',
    `unit_price` DECIMAL(10, 2) NOT NULL COMMENT '单价',
    `subtotal` DECIMAL(10, 2) NOT NULL COMMENT '小计金额',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',

    PRIMARY KEY (`id`),
    INDEX `idx_order_id` (`order_id`),
    INDEX `idx_dessert_id` (`dessert_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='订单明细表';


-- ---------------------------------------------------------
-- 3.3 支付记录表
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `payments`;
CREATE TABLE `payments` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `order_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 orders.id',
    `payment_method` TINYINT NOT NULL COMMENT '支付方式: 1-现金, 2-微信, 3-支付宝, 4-刷卡',
    `amount` DECIMAL(10, 2) NOT NULL COMMENT '支付金额',
    `transaction_no` VARCHAR(100) DEFAULT NULL COMMENT '交易流水号',
    `status` TINYINT DEFAULT 1 COMMENT '状态: 1-待支付, 2-支付成功, 3-支付失败',
    `paid_at` DATETIME DEFAULT NULL COMMENT '支付时间',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',

    PRIMARY KEY (`id`),
    INDEX `idx_order_id` (`order_id`),
    INDEX `idx_payment_method` (`payment_method`),
    INDEX `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='支付记录表';


-- ================================
-- 模块四：会员系统 (Member Management)
-- ================================

-- ---------------------------------------------------------
-- 4.1 会员等级表
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `member_levels`;
CREATE TABLE `member_levels` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `name` VARCHAR(50) NOT NULL COMMENT '等级名称',
    `min_points` INT DEFAULT 0 COMMENT '最低积分要求',
    `discount_rate` DECIMAL(3, 2) DEFAULT 1.00 COMMENT '折扣率，如0.90表示9折',
    `description` VARCHAR(255) DEFAULT NULL COMMENT '等级描述',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',

    PRIMARY KEY (`id`),
    INDEX `idx_min_points` (`min_points`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='会员等级表';


-- ---------------------------------------------------------
-- 4.2 会员表
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `members`;
CREATE TABLE `members` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `member_no` VARCHAR(50) NOT NULL COMMENT '会员号',
    `name` VARCHAR(50) NOT NULL COMMENT '会员姓名',
    `phone` VARCHAR(20) NOT NULL COMMENT '手机号',
    `level_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '关联 member_levels.id',
    `total_points` INT DEFAULT 0 COMMENT '累计积分',
    `available_points` INT DEFAULT 0 COMMENT '可用积分',
    `total_consumption` DECIMAL(10, 2) DEFAULT 0.00 COMMENT '累计消费金额',
    `birthday` DATE DEFAULT NULL COMMENT '生日',
    `gender` TINYINT DEFAULT NULL COMMENT '性别: 1-男, 2-女',
    `is_active` TINYINT(1) DEFAULT 1 COMMENT '是否启用: 1-启用, 0-禁用',
    `last_visit_at` DATETIME DEFAULT NULL COMMENT '最后到店时间',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_member_no` (`member_no`),
    UNIQUE KEY `uk_phone` (`phone`),
    INDEX `idx_level_id` (`level_id`),
    INDEX `idx_is_active` (`is_active`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='会员表';


-- ---------------------------------------------------------
-- 4.3 会员积分记录表
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `member_points`;
CREATE TABLE `member_points` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `member_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 members.id',
    `change_type` TINYINT NOT NULL COMMENT '变动类型: 1-消费获得, 2-兑换消费, 3-生日赠送, 4-管理员调整',
    `points` INT NOT NULL COMMENT '变动积分(正数增加,负数减少)',
    `before_points` INT NOT NULL COMMENT '变动前积分',
    `after_points` INT NOT NULL COMMENT '变动后积分',
    `reference_type` VARCHAR(50) DEFAULT NULL COMMENT '关联类型',
    `reference_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '关联单据ID',
    `remark` VARCHAR(255) DEFAULT NULL COMMENT '备注',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',

    PRIMARY KEY (`id`),
    INDEX `idx_member_id` (`member_id`),
    INDEX `idx_change_type` (`change_type`),
    INDEX `idx_created_at` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='会员积分记录表';


-- ================================
-- 模块五：员工管理 (Employee Management)
-- ================================

-- ---------------------------------------------------------
-- 5.1 职位表
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `positions`;
CREATE TABLE `positions` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `name` VARCHAR(50) NOT NULL COMMENT '职位名称',
    `description` VARCHAR(255) DEFAULT NULL COMMENT '职位描述',
    `base_salary` DECIMAL(10, 2) DEFAULT 0.00 COMMENT '基础薪资',
    `is_active` TINYINT(1) DEFAULT 1 COMMENT '是否启用: 1-启用, 0-禁用',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_position_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='职位表';


-- ---------------------------------------------------------
-- 5.2 员工表
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `employees`;
CREATE TABLE `employees` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `employee_no` VARCHAR(50) NOT NULL COMMENT '工号',
    `name` VARCHAR(50) NOT NULL COMMENT '员工姓名',
    `phone` VARCHAR(20) DEFAULT NULL COMMENT '联系电话',
    `position_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '关联 positions.id',
    `id_card` VARCHAR(20) DEFAULT NULL COMMENT '身份证号',
    `gender` TINYINT DEFAULT NULL COMMENT '性别: 1-男, 2-女',
    `birthday` DATE DEFAULT NULL COMMENT '生日',
    `hire_date` DATE NOT NULL COMMENT '入职日期',
    `status` TINYINT DEFAULT 1 COMMENT '状态: 1-在职, 2-离职, 3-休假',
    `address` VARCHAR(255) DEFAULT NULL COMMENT '住址',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_employee_no` (`employee_no`),
    INDEX `idx_position_id` (`position_id`),
    INDEX `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工表';


-- ---------------------------------------------------------
-- 5.3 排班表
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `schedules`;
CREATE TABLE `schedules` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `employee_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 employees.id',
    `schedule_date` DATE NOT NULL COMMENT '排班日期',
    `shift_type` TINYINT NOT NULL COMMENT '班次类型: 1-早班, 2-中班, 3-晚班',
    `start_time` TIME NOT NULL COMMENT '开始时间',
    `end_time` TIME NOT NULL COMMENT '结束时间',
    `status` TINYINT DEFAULT 1 COMMENT '状态: 1-正常, 2-请假, 3-调休',
    `remark` VARCHAR(255) DEFAULT NULL COMMENT '备注',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_employee_date` (`employee_id`, `schedule_date`),
    INDEX `idx_schedule_date` (`schedule_date`),
    INDEX `idx_shift_type` (`shift_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='排班表';


-- ---------------------------------------------------------
-- 5.4 考勤记录表
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `attendances`;
CREATE TABLE `attendances` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `employee_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 employees.id',
    `attendance_date` DATE NOT NULL COMMENT '考勤日期',
    `check_in_time` DATETIME DEFAULT NULL COMMENT '签到时间',
    `check_out_time` DATETIME DEFAULT NULL COMMENT '签退时间',
    `work_hours` DECIMAL(4, 2) DEFAULT 0.00 COMMENT '工作时长(小时)',
    `status` TINYINT DEFAULT 1 COMMENT '状态: 1-正常, 2-迟到, 3-早退, 4-缺勤, 5-请假',
    `remark` VARCHAR(255) DEFAULT NULL COMMENT '备注',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_employee_date` (`employee_id`, `attendance_date`),
    INDEX `idx_attendance_date` (`attendance_date`),
    INDEX `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='考勤记录表';


-- ================================
-- 初始化数据 (Seed Data)
-- ================================

-- 会员等级初始数据
INSERT INTO `member_levels` (`name`, `min_points`, `discount_rate`, `description`) VALUES
('普通会员', 0, 1.00, '注册即成为普通会员'),
('银卡会员', 500, 0.95, '消费满500元升级银卡，享受95折优惠'),
('金卡会员', 2000, 0.90, '消费满2000元升级金卡，享受9折优惠'),
('钻石会员', 5000, 0.85, '消费满5000元升级钻石，享受85折优惠');

-- 职位初始数据
INSERT INTO `positions` (`name`, `description`, `base_salary`) VALUES
('店长', '全面负责店铺日常运营管理', 8000.00),
('副店长', '协助店长管理工作', 6000.00),
('糕点师', '负责甜品制作', 5000.00),
('收银员', '负责收银和订单处理', 3500.00),
('服务员', '负责堂食服务和清洁', 3000.00);

-- 甜品分类初始数据
INSERT INTO `dessert_categories` (`name`, `parent_id`, `sort_order`) VALUES
('蛋糕类', 0, 1),
('面包类', 0, 2),
('甜品类', 0, 3),
('饮品类', 0, 4),
('慕斯蛋糕', 1, 1),
('芝士蛋糕', 1, 2),
('欧式面包', 2, 1),
('中式糕点', 2, 2);

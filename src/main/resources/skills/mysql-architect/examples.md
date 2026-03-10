# MySQL Architect 最佳实践案例库

本文档提供端到端的执行案例，帮助将用户需求转化为符合 **Docs-Driven Change** 规范的操作步骤。

---

## 案例 1：系统初始化 (Local 环境)

**场景**：从零搭建用户管理系统
**关键点**：CREATE 模板、少量数据使用 INSERT

### 用户指令
> "创建一个用户数据库，包含用户表，并插入几条测试数据。"

### 执行步骤

**Step 1: 准备目录**

```bash
mkdir -p docs/db/user/
```

**Step 2: 编写 SQL 文件（CREATE 模板）**

检测到少量数据（< 20 条），使用 INSERT INTO

```bash
cat <<EOF > docs/db/user/user_init.sql
/*
MySQL 数据库初始化脚本

说明：创建 user_db 数据库和用户表，生成演示数据。

创建时间：2026-01-16
*/

-- ---------------------------------------------------------
-- 1. 创建并使用数据库
-- ---------------------------------------------------------
CREATE DATABASE IF NOT EXISTS `user_db`
DEFAULT CHARACTER SET utf8mb4
COLLATE utf8mb4_general_ci;

USE `user_db`;


-- ---------------------------------------------------------
-- 2. 创建用户信息表 (Table: users)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `users`;
CREATE TABLE `users` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `username` VARCHAR(50) NOT NULL COMMENT '用户名',
    `mobile` VARCHAR(20) DEFAULT NULL COMMENT '手机号',
    `status` TINYINT(1) DEFAULT 1 COMMENT '状态: 1-正常, 0-禁用',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',

    -- 索引定义
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_username` (`username`),
    INDEX `idx_mobile` (`mobile`),
    INDEX `idx_status_time` (`status`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户信息表';


-- ---------------------------------------------------------
-- 3. 插入演示数据（< 20 条）
-- ---------------------------------------------------------

INSERT INTO `users` (`username`, `mobile`) VALUES
('张三', '13800138001'),
('李四', '13900139002'),
('王五', '13700137003');

EOF
```

**Step 3: 执行变更（Local 环境）**

```bash
python ~/.claude/skills/mysql-architect/scripts/db_manager.py docs/db/user/user_init.sql
```

---

## 案例 2：表结构变更 (Test 环境)

**场景**：已有用户表，需要新增字段和索引
**关键点**：ALTER 模板、不需要造数

### 用户指令
> "给用户表增加手机号字段和唯一索引，部署到测试环境。"

### 执行步骤

**Step 1: 准备目录**

```bash
mkdir -p docs/db/user/
```

**Step 2: 编写 SQL 文件（ALTER 模板）**

```bash
cat <<EOF > docs/db/user/add_mobile_alter.sql
/*
MySQL 表结构变更脚本

说明：users 表增加手机号字段和唯一索引

创建时间：2026-01-16
*/

USE `user_db`;

-- ---------------------------------------------------------
-- 1. 新增字段 (AFTER 指定位置)
-- ---------------------------------------------------------
ALTER TABLE `users`
ADD COLUMN `mobile` VARCHAR(20) DEFAULT NULL COMMENT '手机号' AFTER `username`;

-- ---------------------------------------------------------
-- 2. 添加索引
-- ---------------------------------------------------------
ALTER TABLE `users` ADD UNIQUE KEY `uk_mobile` (`mobile`);

EOF
```

**Step 3: 执行变更（Test 环境）**

```bash
APP_ENV=test python ~/.claude/skills/mysql-architect/scripts/db_manager.py docs/db/user/add_mobile_alter.sql
```

---

## 案例 3：海量数据生成 (Prod 环境)

**场景**：电商系统压测数据生成
**关键点**：生产环境二次确认、JSON 模式造数

### 用户指令
> "设计电商库（用户表+订单表），部署到生产环境。生成 100 个用户和 500 个订单用于压测。"

### 执行步骤

**Step 1: 编写 SQL 文件（CREATE 模板）**

检测到大量数据（> 20 条），**不使用** INSERT INTO

```bash
cat <<EOF > docs/db/shop/shop_schema.sql
/*
MySQL 数据库初始化脚本

说明：创建 shop_db 数据库，包含用户表和订单表。

创建时间：2026-01-16
*/

-- ---------------------------------------------------------
-- 1. 创建并使用数据库
-- ---------------------------------------------------------
CREATE DATABASE IF NOT EXISTS `shop_db`
DEFAULT CHARACTER SET utf8mb4
COLLATE utf8mb4_general_ci;

USE `shop_db`;


-- ---------------------------------------------------------
-- 2. 创建用户表 (Table: users)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `users`;
CREATE TABLE `users` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT 'ID',
    `username` VARCHAR(50) NOT NULL COMMENT '用户名',
    `email` VARCHAR(100) DEFAULT NULL COMMENT '邮箱',
    `mobile` VARCHAR(20) DEFAULT NULL COMMENT '手机号',
    `status` TINYINT(1) DEFAULT 1 COMMENT '状态',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',

    -- 索引定义
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_username` (`username`),
    INDEX `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户表';


-- ---------------------------------------------------------
-- 3. 创建订单表 (Table: orders)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `orders`;
CREATE TABLE `orders` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT 'ID',
    `order_sn` VARCHAR(32) NOT NULL COMMENT '订单号',
    `user_id` BIGINT UNSIGNED NOT NULL COMMENT '用户ID (逻辑关联 users.id)',
    `total_amount` DECIMAL(10,2) DEFAULT 0 COMMENT '订单金额',
    `status` TINYINT(1) DEFAULT 1 COMMENT '状态',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',

    -- 索引定义
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_order_sn` (`order_sn`),
    INDEX `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='订单表';

EOF
```

**Step 2: 执行变更（Prod 环境 - 二次确认）**

> **Claude**: "即将连接 **生产环境** 执行变更，请确认 SQL 内容无误？"
> **User**: "确认执行。"

```bash
APP_ENV=prod python ~/.claude/skills/mysql-architect/scripts/db_manager.py docs/db/shop/shop_schema.sql
```

**Step 3: 生成造数配置 (JSON)**

```bash
cat <<EOF > docs/db/shop/seed_shop_stress.json
[
  {
    "table": "users",
    "database": "shop_db",
    "count": 100,
    "truncate": true,
    "mapping": {
      "id": "sequence(1)",
      "username": "name",
      "email": "email",
      "mobile": "phone_number",
      "status": "1"
    }
  },
  {
    "table": "orders",
    "database": "shop_db",
    "count": 500,
    "truncate": true,
    "mapping": {
      "id": "sequence(1)",
      "order_sn": "concat('ORD-', date_this_year, '-', sequence(1000))",
      "user_id": "random_int(1, 100)",
      "total_amount": "pyint(10, 1000)",
      "status": "1"
    }
  }
]
EOF
```

**Step 4: 执行造数**

```bash
APP_ENV=prod python ~/.claude/skills/mysql-architect/scripts/data_seeder.py docs/db/shop/seed_shop_stress.json
```

---

## 关键规范总结

### 目录结构

```
docs/db/<业务名>/
├── <业务名>_schema.sql      # CREATE 脚本
├── <业务名>_alter.sql       # ALTER 脚本（可选）
└── seed_<业务名>_data.json  # JSON 造数配置（可选）
```

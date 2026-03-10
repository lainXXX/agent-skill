# MySQL Architect - MySQL SQL 开发规范与模板 (SQL Standards)

本文档提供 [db_manager.py](../scripts/db_manager.py) 执行的所有 SQL 脚本的编写标准。
Claude 在编写任何 `.sql` 文件前，必须阅读并严格遵守本规范。

## 1. 核心设计原则 (Core Principles)

1.  **引擎与字符集**: 必须使用 `ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`。
2.  **外键策略**: **绝对禁止**使用物理外键 (`CONSTRAINT ... FOREIGN KEY`)。表与表之间仅保持逻辑关联，必须在字段注释中说明关联关系（如 `COMMENT '关联 users.id'`）。
3.  **强制注释**: 建表 (`COMMENT=...`)、字段 (`COMMENT '...'`) 必须包含中文注释。
4.  **索引规范**: 索引定义必须**显式**写在表定义的最后部分，严禁在字段定义后隐式创建。
5.  **数据量红线**:
    *   SQL 文件中仅允许包含 **< 20 条** 的静态种子数据（如字典配置、管理员账号）。
    *   如果需要生成 **> 20 条** 或随机测试数据，**严禁**写在 SQL 文件中，必须使用 `data_seeder.py`。

---

## 2. 场景一：系统初始化 (Initialization Template)

**适用场景**: 项目从零搭建，创建完整的数据库和表结构。

``` sql
/*
MySQL 数据库初始化脚本模板

说明：创建app_platform数据库，用户信息表及其索引，并生成演示数据。

创建时间：2026-01-14
*/

-- ---------------------------------------------------------
-- 1. 创建并使用数据库
-- ---------------------------------------------------------
CREATE DATABASE IF NOT EXISTS `app_platform` 
DEFAULT CHARACTER SET utf8mb4 
COLLATE utf8mb4_general_ci;

USE `app_platform`;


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
    PRIMARY KEY (`id`),                                         -- 主键索引（主键ID）
    UNIQUE KEY `uk_username` (`username`),                      -- 唯一索引（用户名）
    INDEX `idx_mobile` (`mobile`),                              -- 普通索引（手机号）
    INDEX `idx_status_time` (`status`, `created_at`)            -- 复合索引（状态和创建时间）
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户信息表';


-- ---------------------------------------------------------
-- 5. 插入演示数据（非必须，以内容要求为指导）
-- ---------------------------------------------------------

-- 用户数据
INSERT INTO `users` (`username`, `mobile`) VALUES 
('张三', '13800138001'),
('李四', '13900139002'),
('王五', '13700137003');
```

你的观察非常准确。目前的规范文档过于侧重于“从零初始化”，而忽视了全生命周期中最频繁的**“变更维护” (ALTER)** 场景。

为了让 `mysql-architect` 成为一个真正的全能 Skill，我们需要彻底升级 `references/sql_standards.md`。

我们要把这个文件从“初始化模板”升级为**“全生命周期 SQL 开发规范”**。它将包含三个核心板块：
1.  **初始化规范 (CREATE)**
2.  **变更规范 (ALTER)** - *这是你缺失的重点*
3.  **数据规范 (DML)** - *明确 <20 条的界限*

---

## 3. 场景二：表结构变更 (Alteration Template)

**适用场景**: 系统已有数据，需要新增字段、修改字段长度或添加索引。
**注意**: `db_manager.py` 会顺序执行语句。

### 3.1 新增字段 (Add Column)
必须指定字段位置 (`AFTER xxx`)，必须包含注释。

```sql
/*
说明：users 表增加手机号和微信字段
创建时间：[YYYY-MM-DD]
*/

USE `app_db`;

-- 增加单个字段
ALTER TABLE `users` 
ADD COLUMN `mobile` VARCHAR(20) DEFAULT NULL COMMENT '手机号' AFTER `username`;

-- 增加多个字段 (推荐合并写)
ALTER TABLE `users` 
ADD COLUMN `wechat_id` VARCHAR(64) DEFAULT NULL COMMENT '微信OpenID' AFTER `mobile`,
ADD COLUMN `vip_level` TINYINT DEFAULT 0 COMMENT 'VIP等级' AFTER `wechat_id`;
```

### 3.2 修改字段 (Modify Column)
通常用于扩容字段长度或修改默认值。

```sql
/*
说明：扩容用户名长度
*/
USE `app_db`;

ALTER TABLE `users` 
MODIFY COLUMN `username` VARCHAR(100) NOT NULL COMMENT '用户名(扩容)';
```

### 3.3 索引变更 (Index Change)
添加索引建议单独一行，便于排查性能问题。

```sql
/*
说明：增加手机号唯一索引
*/
USE `app_db`;

-- 添加唯一索引
ALTER TABLE `users` ADD UNIQUE KEY `uk_mobile` (`mobile`);

-- 添加普通复合索引
ALTER TABLE `users` ADD INDEX `idx_vip_status` (`vip_level`, `status`);
```

---


## 4. 场景三：增量数据维护 (Data Maintenance)

**适用场景**: 修复线上错误数据、手动补量、初始化关键配置。

```sql
/*
说明：初始化系统配置项
*/
USE `my_app_db`;

-- 使用 INSERT INTO ... ON DUPLICATE KEY UPDATE 保证幂等性
INSERT INTO `sys_config` (`config_key`, `config_value`, `remark`) 
VALUES ('site_name', '我的应用', '站点名称')
ON DUPLICATE KEY UPDATE `config_value` = VALUES(`config_value`);

-- 修正特定 ID 的错误状态
UPDATE `orders` SET `status` = 0 WHERE `id` = 1024 AND `status` = 1;
```

---

## 5. 命名规范 (Naming Conventions)

| 类型 | 规范             | 示例 |
| :--- |:---------------| :--- |
| **数据库名** | 小写，下划线分隔       | `order_center_db` |
| **表名** | 小写，下划线分隔，名词复数  | `users`, `order_items` |
| **普通索引** | `idx_` + 字段名缩写 | `idx_user_id` |
| **唯一索引** | `uq_` + 字段名缩写  | `uk_order_sn` |
| **布尔字段** | `is_` + 描述     | `is_deleted`, `is_active` |

---

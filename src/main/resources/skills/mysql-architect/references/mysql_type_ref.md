# MySQL 字段类型与保留字参考手册

本文档提供 MySQL 数据类型、保留字等参考资料。**只有当你需要查找类型信息时，才读取此文件。**

---

## A. MySQL 常见保留字列表

在设计表结构时，应避免使用以下保留字作为字段名：

| 保留字 | 替代命名建议 | 保留字 | 替代命名建议 |
|:---|:---|:---|:---|
| `usage` | `usage_method`, `usage_type` | `order` | `order_info`, `order_no` |
| `group` | `group_name`, `group_type` | `select` | `is_selected`, `select_flag` |
| `insert` | `insert_time`, `insert_by` | `update` | `update_time`, `update_by` |
| `delete` | `is_deleted`, `delete_flag` | `index` | `idx_value`, `index_no` |
| `key` | `key_value`, `key_code` | `table` | `table_name`, `table_type` |
| `user` | `username`, `user_account` | `password` | `passwd`, `pwd_hash` |
| `timestamp` | `created_at`, `time_stamp` | `date` | `biz_date`, `work_date` |
| `datetime` | `occur_time`, `happen_time` | `time` | `occur_time`, `time_val` |
| `column` | `col_name`, `column_val` | `value` | `data_value`, `field_value` |
| `desc` | `description`, `remark` | `drop` | `is_dropped`, `drop_flag` |
| `grant` | `grant_time`, `grant_flag` | `load` | `load_time`, `load_flag` |
| `lock` | `is_locked`, `lock_flag` | `range` | `val_range`, `data_range` |
| `rank` | `rank_value`, `rank_num` | `rule` | `rule_name`, `rule_type` |
| `select` | `is_selected`, `select_flag` | `set` | `set_time`, `set_flag` |
| `show` | `show_flag`, `is_shown` | `view` | `view_name`, `view_type` |

**检查方法**：
```sql
-- 如果字段名需要加反引号才能执行，说明是保留字
SELECT `usage` FROM table_name;  -- ❌ usage 是保留字
SELECT usage_method FROM table_name;  -- ✅ 不是保留字
```

---

## B. 数据类型速查表

### B.1 整数类型

| 类型 | 字节 | 范围 | 建议场景 |
|:---|:---|:---|:---|
| `TINYINT` | 1 | -128 ~ 127 | 状态码、标志位 |
| `SMALLINT` | 2 | -32768 ~ 32767 | 小范围ID |
| `INT` | 4 | ±21亿 | 主键、外键、数量 |
| `BIGINT` | 8 | ±9.2×10¹⁸ | 大数据量ID |

**生成方法**：
```json
"status": "random_int(0, 1)"        // TINYINT 范围
"count": "random_int(0, 10000)"     // INT 范围
"id": "random_int(1, 1000000000)"  // BIGINT 范围
```

---

### B.2 小数类型

| 类型 | 存储特点 | 建议场景 |
|:---|:---|:---|
| `FLOAT` | 近似值，可能精度丢失 | 科学计算 |
| `DOUBLE` | 近似值，精度较高 | 统计分析 |
| `DECIMAL(M,D)` | **精确值**，推荐用于金额 | **价格、金额、费率** |

**DECIMAL 类型理解**：
- `DECIMAL(4,2)` = 总共4位数字，其中2位小数
- 范围：-99.99 ~ 99.99
- 必须用字符串拼接方式生成

**生成方法**：
```json
// DECIMAL(10,2) - 金额
"price": "concat(random_int(100, 99999999), '.', random_int(0, 99))"

// DECIMAL(5,2) - 评分
"score": "concat(random_int(1, 5), '.', random_int(0, 99))"

// DECIMAL(4,2) - 体温
"temperature": "concat('3', random_int(6, 9), '.', random_int(0, 9))"
```

**DECIMAL 生成速查表**：

| 类型定义 | 范围 | 示例值 | 生成方法 |
|:---|:---|:---|:---|
| `DECIMAL(4,2)` | -99.99 ~ 99.99 | 36.5, 98.6 | `concat('3', random_int(6,9), '.', random_int(0,9))` |
| `DECIMAL(10,2)` | -99999999.99 ~ 99999999.99 | 12345.67 | `concat(random_int(100,99999), '.', random_int(0,99))` |
| `DECIMAL(8,3)` | -99999.999 ~ 99999.999 | 123.456 | `concat(random_int(100,99999), '.', random_int(0,999))` |

---

### B.3 字符串类型

| 类型 | 最大长度 | 生成方法 |
|:---|:---|:---|
| `VARCHAR(N)` | 0 ~ 65535 | `pystr(min, max)` 且 max ≤ N |
| `TEXT` | 0 ~ 65535 | `text()` 或 `pystr(10, 1000)` |
| `MEDIUMTEXT` | 0 ~ 16M | `text()` |
| `LONGTEXT` | 0 ~ 4G | `text()` |

**生成规则**：
```json
// VARCHAR(50)
"name": "pystr(5, 20)"       // ✅ 正确：长度可控
"name": "name"                // ✅ 正确：但可能超长
"name": "text"                // ❌ 错误：text() 可能超过50字符

// TEXT
"content": "text"             // ✅ 正确：TEXT类型可以用text()
"content": "pystr(10, 1000)"  // ✅ 正确：也可以控制长度
```

---

### B.4 日期时间类型

| 类型 | 格式 | 生成方法 |
|:---|:---|:---|
| `DATE` | YYYY-MM-DD | `date_this_year`, `date_between('-30d', '+30d')` |
| `TIME` | HH:MM:SS | `time` |
| `DATETIME` | YYYY-MM-DD HH:MM:SS | `date_time_this_year`, `date_time_between('-365d', 'now')` |
| `TIMESTAMP` | YYYY-MM-DD HH:MM:SS | `date_time_this_year` |

**注意**：
- `DATETIME` 字段在JSON中生成时会序列化错误
- **解决方案**：不要在JSON中包含DATETIME字段，使用DEFAULT CURRENT_TIMESTAMP

---

## C. 常见业务场景配置模板

### C.1 用户表
```json
{
  "table": "users",
  "database": "myapp_db",
  "count": 10000,
  "mapping": {
    "username": "concat('user', pystr(6,6), sequence(1))",  // 唯一
    "email": "concat(pystr(8,12), '@', 'example.com')",  // 唯一
    "mobile": "concat('13', pystr(2,2), sequence(1))",  // 唯一
    "nickname": "name",
    "avatar": "pystr(20, 50)",
    "status": [1, 1, 1, 0],  // 75% 正常
    "created_at": "date_time_between('-365d', 'now')"
  }
}
```

### C.2 订单表
```json
{
  "table": "orders",
  "database": "myapp_db",
  "count": 50000,
  "mapping": {
    "order_no": "concat('ORD', date_time_this_year(), pystr(6,6), sequence(1))",  // 唯一
    "user_id": "random_int(1, 10000)",  // 外键
    "total_amount": "concat(random_int(100, 99999), '.', random_int(0, 99))",  // DECIMAL
    "status": [1, 1, 2, 3, 4],  // 权重分布
    "pay_time": "date_time_between('-180d', 'now')",
    "created_at": "date_time_between('-365d', 'now')"
  }
}
```

### C.3 日志表
```json
{
  "table": "operation_logs",
  "database": "myapp_db",
  "count": 100000,
  "mapping": {
    "user_id": "random_int(1, 10000)",
    "action": ["登录", "查询", "新增", "修改", "删除"],
    "module": ["用户管理", "订单管理", "商品管理", "系统设置"],
    "ip": "concat(random_int(1, 255), '.', random_int(1, 255), '.', random_int(1, 255), '.', random_int(1, 255))",
    "user_agent": "text()",  // TEXT 类型
    "created_at": "date_time_between('-90d', 'now')"
  }
}
```

---

## D. 数学原理：为什么随机生成会冲突？

### D.1 生日悖论简化公式

```
P(冲突) ≈ 1 - e^(-n² / 2N)

其中：
n = 生成数据量
N = 组合空间大小
```

### D.2 示例计算

**场景**：`transaction_tags` 表，唯一索引 `(transaction_id, tag_id)`

| 方案 | transaction_id 范围 | 生成数据量 n | 组合空间 N | 冲突概率 |
|:---|:---|:---:|:---:|:---:|
| ❌ 随机生成 | 1-5000 (可重复) | 5000 | 500,000 | ≈100% |
| ✅ 分片隔离 | 1-1000 (5个分片) | 1000 | 100,000 | ≈0.3% |

### D.3 经验法则

- 当 `n > √N` 时，冲突概率 > 50%
- **当 `n > 3√N` 时，冲突概率 > 99%**
- **唯一索引 + 随机生成 = 数学上的必然冲突**

---

**需要更多案例？** 查看 `data_seeder_cases.md`
**需要核心协议？** 查看 `data_seeder_protocol.md`

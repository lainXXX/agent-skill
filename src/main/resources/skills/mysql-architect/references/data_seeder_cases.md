# Data Seeder 造数案例集（Case Studies）

本文档收录了复杂的造数场景案例。**只有当你对AI说"参考视频系统的逻辑造数"时，它才会读取此文件。**

---

## 6. 📚 案例1：医院系统数据库

### 6.1 案例背景

**需求**：为医院系统生成 70,000+ 条测试数据

**涉及表**：
- 30 张表（患者、医生、门诊、住院、药品、检查检验、收费等）
- 多个复合唯一索引
- DECIMAL 类型字段（体温、血压、价格等）
- TEXT/VARCHAR 混合字段

### 6.2 遇到的 6 个典型错误

#### 错误 1: SQL 注释格式错误
**错误信息**：
```
Error: ... near '================================================================================'
```

**问题原因**：在 SQL 文件末尾使用了非标准注释格式

**教训**：SQL 文件只能包含 SQL 语句和合法注释（`--` 或 `/* */`）

---

#### 错误 2: 复合唯一索引冲突
**错误信息**：
```
Duplicate entry '98-2026-01-25-3' for key 'doctor_schedules.uk_doctor_date_period'
```

**问题配置**：
```json
// ❌ 错误：全量随机生成
{
  "table": "doctor_schedules",
  "count": 3000,
  "mapping": {
    "doctor_id": "random_int(1, 100)",
    "schedule_date": "date_between('-30d', '+30d')",
    "period": [1, 2, 3]
  }
}
```

**正确配置**：
```json
// ✅ 正确：分片隔离策略
[
  {
    "table": "doctor_schedules",
    "count": 300,
    "truncate": true,
    "mapping": {
      "doctor_id": "random_int(1, 20)"  // 分片1
    }
  },
  {
    "table": "doctor_schedules",
    "count": 300,
    "truncate": false,
    "mapping": {
      "doctor_id": "random_int(21, 40)"  // 分片2
    }
  }
]
```

**效果**：冲突概率从 ≈100% 降低到 ≈0.3%

---

#### 错误 3: 单列唯一索引重复
**错误信息**：
```
Duplicate entry 'BED1' for key 'beds.uk_bed_no'
```

**问题原因**：`bed_no` 字段有唯一索引，sequence 在批次间重复

**修正**：
```json
// ❌ "bed_no": "concat('BED', sequence(1))"
// ✅ "bed_no": "concat('BED', pystr(4,4), sequence(1))"
```

---

#### 错误 4: MySQL 保留字冲突
**错误信息**：
```
syntax error near 'usage,price,amount'
```

**问题原因**：`usage` 是 MySQL 保留字

**修正**：
```sql
-- ❌ `usage` VARCHAR(100) DEFAULT NULL COMMENT '用法用量'
-- ✅ `usage_method` VARCHAR(100) DEFAULT NULL COMMENT '用法用量'
```

**常见保留字**：`usage`, `order`, `group`, `select`, `index`, `key`, `table`, `user`, `password`, `timestamp`

---

#### 错误 5: VARCHAR 字段长度超限
**错误信息**：
```
Data too long for column 'usage_method' at row 1
```

**问题原因**：字段定义为 `VARCHAR(100)`，使用 `text()` 方法生成超长文本

**修正**：
```json
// ❌ "usage_method": "text"
// ✅ "usage_method": "pystr(10, 50)"
```

**规则**：
- `TEXT` 类型 → 可以用 `text()`
- `VARCHAR(N)` → 必须用 `pystr(min, max)` 且 max ≤ N

---

#### 错误 6: DECIMAL 数值范围超限
**错误信息**：
```
Out of range value for column 'temperature' at row 1
```

**问题原因**：字段定义为 `DECIMAL(4,2)`（范围：-99.99 ~ 99.99），使用 `random_int(360, 381)` 超出范围

**修正**：
```json
// ❌ "temperature": "random_int(360, 381)"
// ✅ "temperature": "concat('3', random_int(6, 9), '.', random_int(0, 9))"
```

### 6.3 核心经验总结

1. **唯一索引是最大陷阱**
   - 单列唯一索引 → `sequence()` 或 `concat(..., sequence())`
   - 复合唯一索引 → **分片隔离策略**

2. **字段类型必须匹配**
   - `VARCHAR(N)` → `pystr(min, max)` 且 max ≤ N
   - `TEXT` → 可以用 `text()`
   - `DECIMAL(M,N)` → 用 `concat()` 拼接字符串

3. **命名避开保留字**
   - 检查字段名是否为 MySQL 关键字
   - 添加后缀避让：`usage` → `usage_method`

---

## 7. 📚 案例2：视频系统数据库

本节展示**枚举数组嵌套函数陷阱**以及**--dry-run 的局限性**。

### 7.1 案例背景

**需求**：为视频系统生成 755,000+ 条测试数据（含 10 万视频记录）

**涉及表**：
- `users` - 用户表（5,000 条）
- `videos` - 视频表（100,000 条）
- `play_records` - 播放记录（500,000 条）
- `comments` - 评论表（150,000 条）

### 7.2 遇到的错误：枚举数组嵌套函数

**错误信息**：
```
❌ (1366, "Incorrect integer value: 'random_int(1, 10000)' for column 'parent_id' at row 2")
```

**问题配置**：
```json
{
  "table": "comments",
  "count": 150000,
  "mapping": {
    "parent_id": [0, 0, 0, "random_int(1, 10000)"]  // ❌ 企图混合固定值和函数
  }
}
```

**错误原因**：想要实现"大部分评论是一级评论（parent_id=0），少部分是回复（parent_id>0）"的效果，但在枚举数组中嵌套了函数调用。

**工作原理误解**：
```json
[0, 0, 0, "random_int(1, 10000)"]
// ❌ 不会执行为：75%是0，25%是随机值
// ✅ 实际解析为：25%概率选字符串 "random_int(1, 10000)"（而不是执行！）
```

### 7.3 --dry-run 的局限性

**dry-run 预览结果**：
```bash
🔍 Sample: {"parent_id": 0, ...}  // 前3条都是0，看起来正常✅
```

**问题**：
- dry-run 只生成 3 条数据
- 恰好前 3 个数组元素都是 0
- **错误暴露在第 4 个元素，但 dry-run 看不到**

### 7.4 修正方案：分阶段生成

**正确做法**：将复杂需求拆分为多个任务

```json
[
  // 任务1：生成一级评论（140,000 条）
  {
    "table": "comments",
    "database": "video_management",
    "count": 140000,
    "truncate": true,
    "mapping": {
      "video_id": "random_int(1, 100000)",
      "user_id": "random_int(1, 5000)",
      "parent_id": [0],  // ✅ 全部为0
      "content": "text",
      "like_count": "random_int(0, 1000)",
      "status": [1, 1, 1, 2]
    }
  },
  // 任务2：生成回复评论（10,000 条）
  {
    "table": "comments",
    "database": "video_management",
    "count": 10000,
    "truncate": false,  // ⚠️ 关键：不清空表
    "mapping": {
      "video_id": "random_int(1, 100000)",
      "user_id": "random_int(1, 5000)",
      "parent_id": "random_int(1, 140000)",  // ✅ 引用前面的评论ID
      "content": "text",
      "like_count": "random_int(0, 1000)",
      "status": [1, 1, 1, 2]
    }
  }
]
```

**效果**：
- 一级评论：140,000 条（93.3%）
- 回复评论：10,000 条（6.7%）
- 总计：150,000 条

### 7.5 核心教训

#### 教训1：枚举数组只能包含纯值
```json
❌ [0, 0, 0, "random_int(1, 10000)"]  // 数组内不能嵌套函数
❌ [1, "name", pystr(2,2)]            // 数组内不能嵌套任何函数
✅ [0]                                  // 纯值
✅ [1, 2, 3]                            // 纯值
✅ ["A", "B", "C"]                      // 纯字符串
```

#### 教训2：--dry-run 有局限性
- **只生成 3 条**，无法检查所有数组元素
- **无法发现低概率错误**（如第4个元素错误）
- **无法发现边界条件**

#### 教训3：复杂需求需分阶段生成
当需要"混合不同类型的值"时，使用多个任务：

**场景**：90% 一级评论 + 10% 回复
```json
// ✅ 正确：分两个任务
[
  {"count": 90000, "parent_id": [0]},      // 任务1
  {"count": 10000, "parent_id": "random_int(1, 90000)", "truncate": false}  // 任务2
]
```

**场景**：80% 正常 + 15% 待审核 + 5% 已删除
```json
// ✅ 正确：分三个任务
[
  {"count": 80000, "status": [1]},          // 任务1：正常
  {"count": 15000, "status": [2], "truncate": false},  // 任务2：待审核
  {"count": 5000, "status": [3], "truncate": false}   // 任务3：已删除
]
```

#### 教训4：避免"想当然"的配置
以下都是**错误的假设**：

| 错误假设 | 真实情况 |
|:---|:---|
| `[0, 0, "random_int(1,100)"]` 会混合0和随机值 | 25%概率得到字符串 `"random_int(1,100)"` |
| `[1, name, pystr(2,2)]` 会依次生成不同类型 | **语法错误**，枚举数组类型必须统一 |
| 减少 `count` 就能避免唯一索引冲突 | **数学上的必然冲突**，必须用sequence() |
| `--dry-run` 通过就一定能成功 | 只检查前3条，后面可能还有错误 |

---

## 案例对比总结

| 维度 | 医院系统 | 视频系统 |
|:---|:---|:---|
| **数据规模** | 7万+ | 75万+ |
| **核心难点** | 复合唯一索引、DECIMAL范围 | 枚举数组嵌套函数 |
| **关键错误** | 6种错误类型 | 1种错误（但很隐蔽） |
| **解决策略** | 分片隔离、字符串拼接 | 分阶段生成 |
| **--dry-run效果** | 能发现大部分错误 | **无法发现第4个元素错误** |
| **最终成功率** | 100% | 100%（修正后）|

**共同教训**：
1. 唯一索引是最危险的陷阱
2. --dry-run 不是万能的
3. 复杂需求必须分阶段/分片处理
4. 严格遵守文档规范，不要"想当然"

# 🚀 Data Seeder 核心协议

本协议是生成造数任务的**唯一准则**。

## 1. 🤖 模式切换逻辑（决策优先级）

| 模式 | 适用场景 | 输出物 |
| :--- | :--- | :--- |
| **简单造数** | 1-3 张表，字段逻辑相对独立 | `seed_data.json` |
| **复杂造数** | 强业务关联（如：订单商品必须属于该商户）、跨表 ID 精准匹配 | `seed_xx.py` (Python 脚本) |

---

## 2. 🚨 核心红线（必须遵守，否则报错）

1.  **禁止显式 `null()`**：需设置 NULL 时，直接从 `mapping` 中**删除该键**。
2.  **枚举数组纯净度**：`[]` 内仅限纯值（数字/字符串），**严禁嵌套任何函数**（如 `[0, "random_int()"]` 必错）。
3.  **JSON 类型严格匹配**：
    *   枚举必须是原生数组 `[1, 2]`，禁止字符串包裹 `"[1, 2]"`。
    *   固定数字不加引号 `"status": 1`。
4.  **函数参数**：`pystr(min, max)` 必须提供两个参数。
5.  **保留字避让**：若字段名为 `order`, `usage`, `group` 等，建议在 SQL 或 JSON 中使用反引号或修改字段名。

---

## 3. ✨ 自愈功能说明

脚本现在会自动处理以下问题，AI 无需在 JSON 中写复杂的逻辑来规避：

*   **自动截断**：若 `VARCHAR(20)` 字段生成了长文本，脚本会自动执行 `value[:20]`。
*   **唯一性自愈**：若字段有 `UNIQUE` 索引且你使用了随机规则（如 `random_int`），脚本会自动在值后追加 `_行号` 确保不碰撞。
    *   *注：若业务需要连续自增 ID，仍首选 `sequence(1)`。*

---

## 4. 📊 字段生成语法 (Mapping Syntax)

### 4.1 基础函数
*   **常用 Faker**: `"name"`, `"phone_number"`, `"email"`, `"address"`, `"date_time_this_year"`。
*   **唯一性保证**: `"sequence(start)"`, `"uuid4"`。
*   **组合逻辑**: `"concat('前缀', pystr(5,5), sequence(1))"`。

### 4.2 特殊类型处理
*   **DECIMAL(M,D)**: 必须用 `concat` 拼接。例：`"concat(random_int(10, 99), '.', random_int(0, 99))"`。
*   **权重分布**: 使用原生数组 `[1, 1, 1, 0]` 表示 75% 概率为 1。

---

## 5. 🔀 复杂场景：分阶段生成策略

当需要混合分布（如 90% 一级评论，10% 回复）时，由于数组不能嵌套函数，必须拆分为两个任务：

```json
[
  { "table": "comments", "count": 900, "truncate": true, "mapping": { "parent_id": [0] } },
  { "table": "comments", "count": 100, "truncate": false, "mapping": { "parent_id": "random_int(1, 900)" } }
]
```

---

## 6. 📋 标准执行流程 (SOP)

1.  **探测 (DESC)**：AI 必须先查看 `DESC table` 明确物理约束。
2.  **模式评估**：判断是生成 `JSON` 还是 `Python 脚本`。
3.  **编写与预览**：引导用户执行 `python data_seeder.py --dry-run`。
4.  **修正与执行**：观察预览结果，确认无误后正式写入。

---

## 🚨 常见报错速查

| 错误信息 | 原因 | 解决方案 |
| :--- | :--- | :--- |
| **`IntegrityError (1062)`** | 复合唯一索引碰撞 | 检查是否需要使用“分片隔离策略”或 `sequence`。 |
| **`Enum lists contain calls`** | `[0, "random_int()"]` | 枚举内只能放纯值，函数必须单独作为规则。 |
| **`Database not specified`** | 缺少 database 字段 | 在任务对象中添加 `"database": "xxx"`。 |

---

**需要参考案例？** 查看 `data_seeder_cases.md`
**需要物理类型参考？** 查看 `mysql_type_ref.md`
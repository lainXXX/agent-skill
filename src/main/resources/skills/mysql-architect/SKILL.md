---
name: mysql-ops
description: 专门用于 MySQL 数据库操作。支持设计表结构、编写 SQL 迁移脚本、执行数据库归档以及生成测试数据（造数）。当用户要求“我需要生成/创建/修改 MySQL 表”、“编写数据库迁移脚本”、“生成 mock （大量/海量/很多）数据”或询问“生成xxx数据库架构设计”时应用此 Skill。
allowed-tools: Bash(python:*), Write, Read
---

# MySQL Architect & Executor (Global)

## 1. 技能概述 (Overview)
本工具遵循 **"文档驱动变更 (Docs-Driven Change)"** 核心工作流。
**本地文件是唯一的真理来源**。所有变更（结构或数据）必须先固化为文件（.sql / .json），最后统一根据环境执行。

## 2. 外部资源导航 (Resources)
在执行任务前，请根据需求**按需加载**以下文档：

- 📐 **SQL 开发规范与模板**: [references/sql_standards.md](references/sql_standards.md)
  > *涉及建表、修改结构(ALTER)、索引设计时**必须**阅读。*

- 🛠️ **造数工具手册**: [references/data_seeder_guide.md](references/q)
  > *涉及批量生成测试数据时阅读。*

- 💡 **最佳实践案例**: [examples.md](examples.md)
  > *需要参考完整流程（建表+环境切换）时阅读。*

---

## 3. 核心规则 (Core Rules)

1.  **强制归档**: SQL/JSON 文件必须保存在 `docs/db/<业务名>/` 下，禁止删除。
2.  **绝对路径**: 必须使用 `~/.claude/skills/mysql-architect/scripts/` 绝对路径调用脚本。
3.  **环境安全**: **Windows环境下Bash命令语法需要兼容环境。如括号/路径/分隔符、语法、条件判断、命令结构等**， 当`APP_ENV=prod` 时，必须明确告知用户并在执行前二次确认。
4.  **造数限制**: 严禁在 SQL 文件中手写超过 20 条的 `INSERT` 语句。
5.  **禁止重复读取**：在执行任何操作（如生成 JSON、编写迁移脚本或分析性能）前，必须优先检索当前对话历史中的 SQL 定义和表结构。严禁在信息已存在于会话中时，重新调用 `Read` 工具读取相同的 `.sql` 文件 [2]。
6.  **增量获取结构**：若历史记录中信息不完整，优先通过 `DESCRIBE [table_name]` 或查看最近的 `git diff` 获取变更，以最小化 Token 消耗，而非全文读取数据库文档 [2, 3]。
7.  **状态保持**：在多步骤任务（如“先创建表，后填充数据”）中，主动关联前序步骤生成的架构信息，确保数据类型、长度约束和索引配置严格一致 [4, 5]。

---

## 4. 标准作业流程 (SOP)

### 阶段一：上下文与路径确认 (Context & Path)

**1. 查阅现状**: 使用 `ls -R docs/db/` 和 `Read` 查看现有 SQL 文件。
**2. 选择路径**: 根据任务类型决定执行深度。

*   **路径 A (初始化)**: 创建新库、新表 -> *执行阶段二 (步骤 2.1 + 2.2) -> 阶段三*
*   **路径 B (维护)**: 修改表、加索引 (ALTER) -> *执行阶段二 (仅步骤 2.1，**跳过造数**) -> 阶段三*

---

### 阶段二：编写工件 (Artifact Creation)

#### 步骤 2.1：编写 SQL 文件 (Schema)
*   **操作**:
    1.  读取 `references/sql_standards.md` 获取 CREATE 或 ALTER 模板。
    2.  创建目录: `mkdir -p docs/db/<业务名>/`
    3.  写入文件: `docs/db/<业务名>/<操作描述>.sql` (包含 < 20 条的静态配置数据)。

#### 步骤 2.2：编写造数配置 (Data Seeding)
*   **触发条件**: 仅 **路径 A (初始化)** 且需要 **> 20 条** 测试数据时执行。
*   **维护路径 (Path B)**: **直接跳过此步骤**，除非用户显式要求“补数”。
*   **操作**:
    1.  读取 `references/data_seeder_guide.md`。
    2.  写入文件:
    ```bash
    cat <<EOF > docs/db/<业务名>/seed_<描述>.json
    [
      { "table": "...", "database": "...", "count": 100, "mapping": { ... } }
    ]
    EOF
    ```

---

### 阶段三：环境选择与执行 (Execution)

检查阶段二产出的所有文件，根据目标环境依次执行。

**环境配置**:
*   **Local**: 默认环境，无需前缀。
*   **Test**: 添加 `APP_ENV=test`。
*   **Prod**: 添加 `APP_ENV=prod` (**高危操作，需确认**)。

#### 执行命令清单:

1.  **执行 SQL 变更** (如果步骤 2.1 产出了 SQL):
    ```bash
    # 语法
    [APP_ENV=xxx] python ~/.claude/skills/mysql-architect/scripts/db_manager.py docs/db/<业务名>/xxx.sql
    ```

2.  **执行批量造数** (如果步骤 2.2 产出了 JSON):

    **维护类任务请跳过**

根据数据量级执行策略：

| 场景特征 | 数据量 | 执行方式 |
| :--- | :--- | :--- |
| **字典/配置** | 1 - 20 条 | **静态 SQL**: 已写入 .sql 文件 |
| **测试数据** | > 20 条 | **JSON 配置**: 生成 `.json` 后调用 `data_seeder.py` |

    ```bash
    # 语法
    [APP_ENV=xxx] python ~/.claude/skills/mysql-architect/scripts/data_seeder.py docs/db/<业务名>/xxx.json
    ```### 综合执行示例

**场景：在测试环境 (Test) 初始化订单表并生成 1000 条数据**

```bash
# 1. 执行结构变更 (SQL)
APP_ENV=test python ~/.claude/skills/mysql-architect/scripts/db_manager.py docs/db/trade/init_orders.sql

# 2. 执行数据填充 (JSON)
APP_ENV=test python ~/.claude/skills/mysql-architect/scripts/data_seeder.py docs/db/trade/seed_orders.json
```

---

## 5. 最佳实践索引 (Reference)

遇到模糊需求时，请**先阅读以下文档**再规划行动：

*   **不知道 SQL 怎么写 (CREATE vs ALTER)？** -> 见 `references/sql_standards.md`
*   **不知道造数脚本参数怎么传？** -> 见 `references/data_seeder_guide.md`
*   **想要完整的端到端流程参考？** -> 见 `examples.md`
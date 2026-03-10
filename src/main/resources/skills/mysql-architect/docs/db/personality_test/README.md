# 人格测试系统数据库说明文档

## 📊 数据库概览

**数据库名称**: `personality_test`
**创建时间**: 2026-01-16
**字符集**: utf8mb4

---

## 📋 数据表结构

### 1. users - 用户信息表
存储用户基本信息，包括用户名、邮箱、手机号等。

| 字段 | 类型 | 说明 |
|------|------|------|
| id | BIGINT | 主键ID |
| username | VARCHAR(50) | 用户名（唯一） |
| email | VARCHAR(100) | 邮箱 |
| mobile | VARCHAR(20) | 手机号 |
| gender | TINYINT | 性别：1-男, 2-女, 3-其他 |
| birth_year | INT | 出生年份 |
| status | TINYINT | 状态：1-正常, 0-禁用 |
| created_at | DATETIME | 创建时间 |
| updated_at | DATETIME | 修改时间 |

**数据量**: 200 条

### 2. personality_types - 人格类型定义表
存储MBTI 16种人格类型的详细定义。

| 字段 | 类型 | 说明 |
|------|------|------|
| id | BIGINT | 主键ID |
| type_code | VARCHAR(10) | 类型编码（如INTJ） |
| type_name | VARCHAR(100) | 类型名称（如建筑师型） |
| dimension_ei | VARCHAR(10) | 外向(E)/内向(I) |
| dimension_sn | VARCHAR(10) | 感觉(S)/直觉(N) |
| dimension_tf | VARCHAR(10) | 思考(T)/情感(F) |
| dimension_jp | VARCHAR(10) | 判断(J)/感知(P) |
| description | TEXT | 类型描述 |
| keywords | VARCHAR(500) | 关键词 |
| sort_order | INT | 排序序号 |

**数据量**: 16 条（完整的MBTI 16型人格）

### 3. questions - 测试题库表
存储人格测试的题目和选项。

| 字段 | 类型 | 说明 |
|------|------|------|
| id | BIGINT | 主键ID |
| question_text | VARCHAR(500) | 题目内容 |
| dimension | VARCHAR(10) | 测试维度：EI/SN/TF/JP |
| direction | TINYINT | 方向：1-正向, 0-反向 |
| option_a | VARCHAR(200) | 选项A内容 |
| option_b | VARCHAR(200) | 选项B内容 |
| score_a | TINYINT | 选项A得分 |
| score_b | TINYINT | 选项B得分 |
| category | VARCHAR(50) | 题目分类 |
| difficulty | TINYINT | 难度等级：1-简单, 2-中等, 3-困难 |
| sort_order | INT | 排序序号 |
| status | TINYINT | 状态：1-启用, 0-禁用 |

**数据量**: 600 条
**题目分类**: 日常生活、工作方式、人际关系、决策风格、兴趣爱好

### 4. test_records - 测试记录表
记录用户的测试过程和历史。

| 字段 | 类型 | 说明 |
|------|------|------|
| id | BIGINT | 主键ID |
| user_id | BIGINT | 关联 users.id |
| test_type | VARCHAR(50) | 测试类型（MBTI/大五人格） |
| start_time | DATETIME | 开始时间 |
| end_time | DATETIME | 结束时间 |
| duration_seconds | INT | 用时（秒） |
| total_questions | INT | 总题目数 |
| answered_questions | INT | 已答题目数 |
| status | VARCHAR(20) | 状态：in_progress/completed/abandoned |
| ip_address | VARCHAR(50) | IP地址 |

**数据量**: 500 条
**测试类型分布**: 75% MBTI, 25% 大五人格
**状态分布**: 60% 已完成, 20% 进行中, 20% 已放弃

### 5. test_results - 测试结果表
存储用户的人格测试结果和维度得分。

| 字段 | 类型 | 说明 |
|------|------|------|
| id | BIGINT | 主键ID |
| test_record_id | BIGINT | 关联 test_records.id |
| user_id | BIGINT | 关联 users.id |
| personality_type_id | BIGINT | 关联 personality_types.id |
| type_code | VARCHAR(10) | 类型编码 |
| score_ei | INT | EI维度得分 |
| score_sn | INT | SN维度得分 |
| score_tf | INT | TF维度得分 |
| score_jp | INT | JP维度得分 |
| result_details | JSON | 详细结果 |
| created_at | DATETIME | 创建时间 |

**数据量**: 400 条
**人格类型分布**: 涵盖全部16种MBTI类型

---

## 📈 数据统计

| 表名 | 记录数 | 说明 |
|------|--------|------|
| users | 200 | 模拟用户 |
| personality_types | 16 | MBTI 16型人格定义 |
| questions | 600 | 测试题库 |
| test_records | 500 | 测试记录 |
| test_results | 400 | 测试结果 |
| **总计** | **1,516** | |

---

## 🔍 关键特性

### 1. 完整的MBTI人格系统
- 16种标准人格类型定义
- 4个维度评估（EI/SN/TF/JP）
- 每种类型的详细描述和关键词

### 2. 丰富的题库
- 600道测试题目
- 覆盖5大生活场景
- 3个难度等级
- 正反向题目设计

### 3. 完整的测试流程
- 支持测试进行中、已完成、已放弃状态
- 记录测试时长和答题进度
- 详细的维度得分统计

### 4. 数据关联设计
- 用户 → 测试记录 → 测试结果 的完整链路
- 人格类型定义支持多维度查询
- 逻辑外键关联，便于维护

---

## 📁 文件清单

所有SQL和数据配置文件已保存在：
```
~/.claude/skills/mysql-architect/docs/db/personality_test/
```

| 文件名 | 说明 |
|--------|------|
| init_schema.sql | 数据库初始化脚本（建表+基础数据） |
| seed_data.json | 批量造数配置文件 |
| verify_data.sql | 数据验证脚本 |
| show_sample_data.sql | 示例数据查询脚本 |
| README.md | 本说明文档 |

---

## 🚀 使用指南

### 查看数据
```bash
# 查看用户数据
mysql -u root -p personality_test -e "SELECT * FROM users LIMIT 10;"

# 查看测试记录统计
mysql -u root -p personality_test -e "SELECT status, COUNT(*) FROM test_records GROUP BY status;"

# 查看人格类型分布
mysql -u root -p personality_test -e "SELECT type_code, COUNT(*) as count FROM test_results GROUP BY type_code ORDER BY count DESC;"
```

### 重新生成数据
```bash
# 执行建表脚本
python ~/.claude/skills/mysql-architect/scripts/db_manager.py ~/.claude/skills/mysql-architect/docs/db/personality_test/init_schema.sql

# 重新生成测试数据
python ~/.claude/skills/mysql-architect/scripts/data_seeder.py ~/.claude/skills/mysql-architect/docs/db/personality_test/seed_data.json
```

---

## ⚠️ 注意事项

1. **外键关系**: 所有表均采用逻辑外键关联，未设置物理外键约束
2. **索引优化**: 已为常用查询字段添加索引（如用户ID、测试类型、状态等）
3. **数据归档**: SQL和JSON配置文件已归档，方便版本管理和复用
4. **扩展性**: 表结构支持扩展，可方便地添加新的人格测试类型

---

生成时间: 2026-01-16
生成工具: Claude Code + MySQL Architect

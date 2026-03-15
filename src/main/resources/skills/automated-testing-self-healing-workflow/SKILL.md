---
name: automated-testing-self-healing-workflow
description: Use when completing coding phase and needing comprehensive automated validation with health checks, functional tests, edge case testing, performance evaluation, and self-healing diagnostics
---

# AI 自动化测试与自愈集成工作流

## Overview

完成编码阶段后，必须执行完整的 5 步测试工作流，确保项目可交付使用。无论用户如何催促，都不得跳过任何步骤。

**核心原则：** 测试失败 = 逻辑错误，必须修复代码而非跳过测试。

## 完整工作流流程

```dot
digraph testing_workflow {
    "Step 1: 环境初始化" -> "Step 2: 路由测试" -> "Step 3: 数据驱动测试" -> "Step 4: 自愈机制" -> "Step 5: 生成文档"
    "Step 4: 自愈机制" -> "Step 2: 路由测试" [label="失败时循环"]
}
```

## Step 1: 环境初始化与启动测试 (Start-up Check)

### 1.1 依赖检查与安装
```bash
# 根据项目类型执行
# Maven 项目
mvn clean install -DskipTests

# npm 项目
npm install

# Python 项目
pip install -r requirements.txt
```

### 1.2 启动基础设施
需要的关键信息：
- **数据库连接信息**: 主机、端口、用户名、密码
- **外部服务地址**: Redis、MQ 等

```bash
# 启动数据库 (示例: MySQL Docker)
docker run -d --name mysql -e MYSQL_ROOT_PASSWORD=root -e MYSQL_DATABASE=testdb -p 3306:3306 mysql:8
```

### 1.3 启动应用
需要的关键信息：
- **Java 路径**: JAVA_HOME
- **数据库配置**: application.yml 中的连接信息

```bash
# Spring Boot - 确认 JAVA_HOME
set JAVA_HOME=D:\Develop\JAVA\JDk\JDK21 && mvn spring-boot:run

# Node.js
npm run dev
```

### 1.4 连通性验证
```bash
# 检查端口
netstat -ano | findstr "8080"

# 健康检查
curl http://localhost:8080/actuator/health
```

**启动失败处理：** 立即进入 Step 4 自愈机制，修复问题后重试。如果分析 2 次仍无法解决，**必须向用户询问关键信息**。

## Step 2: 基于架构的路由测试 (Architecture-based Testing)

### 2.1 纯后端项目 (API 测试)
使用 Python requests 或 curl 进行 HTTP 请求测试：

```python
# test_api.py
import requests
import pytest

BASE_URL = "http://localhost:8080"

class TestAPI:
    def test_get_all_users(self):
        resp = requests.get(f"{BASE_URL}/api/users")
        assert resp.status_code == 200
        assert len(resp.json()) > 0

    def test_create_user(self):
        data = {"name": "Test User", "email": "test@example.com"}
        resp = requests.post(f"{BASE_URL}/api/users", json=data)
        assert resp.status_code == 201

    def test_get_user_not_found(self):
        resp = requests.get(f"{BASE_URL}/api/users/99999")
        assert resp.status_code == 404

    def test_update_user(self):
        create_resp = requests.post(f"{BASE_URL}/api/users",
            json={"name": "Original", "email": "original@test.com"})
        user_id = create_resp.json()["id"]
        update_resp = requests.put(f"{BASE_URL}/api/users/{user_id}",
            json={"name": "Updated", "email": "updated@test.com"})
        assert update_resp.status_code == 200

    def test_delete_user(self):
        create_resp = requests.post(f"{BASE_URL}/api/users",
            json={"name": "ToDelete", "email": "delete@test.com"})
        user_id = create_resp.json()["id"]
        delete_resp = requests.delete(f"{BASE_URL}/api/users/{user_id}")
        assert delete_resp.status_code == 204
```

### 2.2 前后端完整项目 (E2E 测试)
使用 Playwright 进行端到端测试：

```javascript
// e2e/test.spec.js
const { test, expect } = require('@playwright/test');

test.describe('User Management', () => {
  test('should create and view user', async ({ page }) => {
    await page.goto('http://localhost:3000/users');
    await page.click('button:has-text("新建用户")');
    await page.fill('input[name="name"]', 'Test User');
    await page.fill('input[name="email"]', 'test@example.com');
    await page.click('button:has-text("提交")');
    await expect(page.locator('.success-message')).toBeVisible();
    await expect(page.locator('text=Test User')).toBeVisible();
  });

  test('should validate form input', async ({ page }) => {
    await page.goto('http://localhost:3000/users');
    await page.click('button:has-text("新建用户")');
    await page.click('button:has-text("提交")');
    await expect(page.locator('.error-message')).toContainText('必填');
  });
});
```

## Step 3: 数据堆积与边界值测试 (Data-Driven Testing)

### 3.1 生成 Mock 数据
```python
# generate_test_data.py
import random
import json

def generate_test_data(count=1000):
    data_types = {'normal': [], 'boundary': [], 'invalid': []}

    for i in range(count):
        data_types['normal'].append({
            'name': f'User_{i}',
            'email': f'user{i}@example.com',
            'age': random.randint(18, 80)
        })

    data_types['boundary'].extend([
        {'name': 'A', 'email': 'a@e.com', 'age': 1},
        {'name': 'A'*255, 'email': 'a@e.com', 'age': 150},
        {'name': '', 'email': 'empty@test.com', 'age': 18},
    ])

    data_types['invalid'].extend([
        {'name': None, 'email': 'null@test.com', 'age': 18},
        {'name': 'User', 'email': 'not-an-email', 'age': 18},
        {'name': 'User', 'email': 'user@test.com', 'age': -1},
    ])

    return data_types

if __name__ == '__main__':
    with open('test_data.json', 'w') as f:
        json.dump(generate_test_data(), f, indent=2)
```

### 3.2 批量注入测试
```python
# data_driven_test.py
import requests
import json
import concurrent.futures

BASE_URL = "http://localhost:8080"

def test_batch_insert():
    with open('test_data.json', 'r') as f:
        data = json.load(f)

    results = {'success': 0, 'failed': 0, 'errors': []}

    for user in data['normal'][:100]:
        try:
            resp = requests.post(f"{BASE_URL}/api/users", json=user)
            if resp.status_code in [200, 201]:
                results['success'] += 1
            else:
                results['failed'] += 1
        except Exception as e:
            results['failed'] += 1

    for user in data['boundary']:
        resp = requests.post(f"{BASE_URL}/api/users", json=user)
        print(f"Boundary: {resp.status_code}")

    for user in data['invalid']:
        resp = requests.post(f"{BASE_URL}/api/users", json=user)
        assert resp.status_code >= 400

    print(f"Results: {results}")
    return results

def test_concurrent_requests():
    def make_request(i):
        return requests.post(f"{BASE_URL}/api/users",
            json={'name': f'User_{i}', 'email': f'user{i}@test.com'})

    with concurrent.futures.ThreadPoolExecutor(max_workers=10) as executor:
        futures = [executor.submit(make_request, i) for i in range(50)]
        results = [f.result() for f in futures]

    success = sum(1 for r in results if r.status_code in [200, 201])
    print(f"Concurrent: {success}/50")

if __name__ == '__main__':
    test_batch_insert()
    test_concurrent_requests()
```

## Step 4: AI 自愈机制 (Self-Healing Loop)

**触发条件：** 启动失败、测试用例失败、500 错误

### 4.1 捕获异常
```bash
mvn spring-boot:run 2>&1 | tee startup.log
python -m pytest test_api.py -v --tb=short 2>&1 | tee test_output.log
```

### 4.2 根因分析流程
1. 提取 Stack Trace
2. 定位错误代码行
3. 分析错误类型

### 4.3 关键信息询问规则

**当分析尝试 2 次仍无法解决时，必须向用户询问：**

| 问题类型 | 需要询问的信息 |
|----------|----------------|
| 数据库连接失败 | 数据库主机、端口、用户名、密码 |
| 依赖下载失败 | 私有仓库地址、代理配置 |
| 端口被占用 | 哪个端口被占用、如何处理 |
| 环境变量缺失 | 缺失的变量名和正确值 |
| 权限问题 | 需要的目录路径、权限级别 |
| 第三方服务不可用 | 服务地址、API Key、认证信息 |

**询问模板：**
```
我已尝试 2 次分析仍无法解决此问题，需要您的关键信息：

问题描述: [具体错误]
已尝试方案: [1. xxx  2. xxx]

需要您提供:
1. [具体问题]
2. [具体问题]
```

### 4.4 自动修复
使用 systematic-debugging skill 进行根因分析，然后修复。

### 4.5 回归测试
修复后必须重新运行测试：
```bash
mvn test
```

## Step 5: 生成集成测试文档 (Documentation)

```markdown
# 集成测试与自愈报告

## 测试环境
- Java: JDK 21
- Spring Boot: 3.x
- MySQL: 8.0
- 端口: 8080

## Step 1: 环境初始化
| 检查项 | 状态 | 备注 |
|--------|------|------|
| 依赖安装 | ✅ | mvn clean install 成功 |
| 数据库启动 | ✅ | MySQL 容器运行中 |
| 应用启动 | ✅ | 端口 8080 正常监听 |
| 健康检查 | ✅ | /actuator/health 返回 200 |

## Step 2: 路由测试
| API 端点 | 方法 | 状态码 | 结果 |
|----------|------|--------|------|
| /api/users | GET | 200 | ✅ |
| /api/users | POST | 201 | ✅ |
| /api/users/{id} | GET | 404 | ✅ |
| /api/users/{id} | PUT | 200 | ✅ |
| /api/users/{id} | DELETE | 204 | ✅ |

## Step 3: 数据驱动测试
| 测试类型 | 数量 | 成功 | 失败 |
|----------|------|------|------|
| 常规数据 | 100 | 100 | 0 |
| 边界值 | 3 | 3 | 0 |
| 非法值 | 3 | 0 | 3 |
| 并发测试 | 50 | 50 | 0 |

## Step 4: 自愈记录
| # | 问题 | 根因 | 修复方案 | 结果 |
|---|------|------|----------|------|
| 1 | 端口占用 | 进程未关闭 | kill 进程 | ✅ |

## 总结
- 总测试用例: 15
- 通过: 15
- 失败: 0
- **结论: ✅ 项目可交付使用**
```

## 快速参考表

| 场景 | 命令 |
|------|------|
| Maven 构建 | `mvn clean install -DskipTests` |
| Spring Boot 启动 | `set JAVA_HOME=xxx && mvn spring-boot:run` |
| 运行测试 | `mvn test` |
| Python API 测试 | `python test_api.py` |
| Playwright E2E | `npx playwright test` |
| 健康检查 | `curl http://localhost:8080/actuator/health` |

## Red Flags - 立即停止

- 用户说"不需要测试" → 必须执行完整工作流
- 跳过任何 Step → 违反工作流
- 修复测试而非修复代码 → 本末倒置
- 不生成测试报告 → 交付不完整

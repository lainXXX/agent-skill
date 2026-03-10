---
name: document-sync
description: Use when modifying code logic, adding new features, refactoring, or any changes that need to be reflected in documentation
---

# 文档同步技能

## 概述

**文档同步是确保代码变更与文档保持一致性的实践。**

每次代码逻辑变更时，必须同步更新相关文档（注释、README、CLAUDE.md等），保持文档是代码的真实反映。

## 触发条件

以下情况必须触发文档同步：

1. **新增功能** - 添加新的API、组件、服务
2. **修改功能** - 改变现有逻辑、参数、返回值
3. **删除功能** - 移除旧代码
4. **重构代码** - 调整架构、模块结构
5. **添加依赖** - 引入新的库或服务
6. **配置变更** - 修改应用配置

## 同步清单

### 1. 代码注释同步

```java
// ❌ 修改代码后注释未更新
/**
 * 获取用户信息
 * @param userId 用户ID
 * @return 用户对象
 */
public User getUser(String userId) {
    // 之前只返回用户基本信息
    return userRepository.findById(userId);
}

// ✅ 代码变更时同步更新注释
/**
 * 获取用户信息（包含角色和权限）
 * @param userId 用户ID
 * @param includeRoles 是否包含角色信息
 * @return 用户对象（含角色列表）
 */
public User getUser(String userId, boolean includeRoles) {
    User user = userRepository.findById(userId);
    if (includeRoles) {
        user.setRoles(roleService.getRolesByUserId(userId));
    }
    return user;
}
```

### 2. README 同步

```markdown
# ❌ 功能变更后README未更新

## 功能列表
- 用户注册
- 用户登录
- 获取用户信息

## ✅ 添加新功能后同步更新

## 功能列表
- 用户注册
- 用户登录
- 获取用户信息（含角色和权限）
- 角色管理（新增）
```

### 3. CLAUDE.md 同步

当代码变更涉及项目级规范时，必须更新 CLAUDE.md：

```markdown
# ❌ 添加新规范后未同步

## 项目规范
- 使用 Lombok 简化日志

# ✅ 新增规范后同步更新

## 项目规范
- 使用 Lombok 简化日志
- 所有Service层方法必须添加事务注解（新增）
```

## 文档类型优先级

| 优先级 | 文档类型 | 更新时机 |
|--------|----------|----------|
| P0 | 代码注释 | 立即更新 |
| P1 | API文档/Swagger | 立即更新 |
| P2 | README | 功能完成后更新 |
| P3 | CLAUDE.md | 项目规范变更时更新 |
| P4 | CHANGELOG | 版本发布时更新 |

## 同步流程

```
代码变更 → 识别相关文档 → 评估影响范围 → 更新文档 → 验证一致性
```

### Step 1: 识别相关文档

变更代码后，自动检查：

1. **文件内注释** - 当前文件的Javadoc/行注释
2. **关联文档** - 同模块的README、API文档
3. **项目文档** - CLAUDE.md、架构文档

### Step 2: 评估影响范围

```java
// 修改了用户服务，需要检查：
// 1. UserService.java 的注释
// 2. user-service/README.md
// 3. API文档中的用户接口
// 4. CLAUDE.md 中的用户相关规范
```

### Step 3: 执行同步

**注释同步规则：**
- 方法签名变更 → 更新Javadoc
- 业务逻辑变更 → 更新行注释
- 参数/返回值变更 → 更新@param/@return

**README同步规则：**
- 新增功能 → 添加功能描述
- 功能变更 → 更新描述
- 删除功能 → 标记废弃或移除

**CLAUDE.md同步规则：**
- 项目规范变更 → 更新规范章节
- 技术栈变更 → 更新技术栈说明
- 工作流变更 → 更新执行步骤

### Step 4: 验证一致性

同步完成后，验证：

1. 注释与代码逻辑一致
2. README描述与实际功能一致
3. CLAUDE.md规范与代码实践一致

## 常见问题

### Q: 小改动需要同步文档吗？

**A:** 是的。任何代码逻辑变更都应同步文档。区分：

- **必须同步**：功能变化、参数变化、返回值变化
- **可选同步**：格式调整、变量重命名（不影响行为）

### Q: 文档和代码冲突听谁的？

**A:** 以代码为准。代码是真实的运行逻辑，文档应反映代码实际行为。

### Q: 忘记同步怎么办？

**A:** 
1. 使用 `git diff` 检查未提交的代码变更
2. 运行文档检查工具（如有）
3. 在代码审查中增加文档检查项

## 最佳实践

1. **变更即同步** - 不要等到最后才更新文档
2. **小步提交** - 每次代码提交包含相关文档更新
3. **文档审查** - 代码审查时同时检查文档
4. **自动化验证** - 使用工具检测文档与代码一致性

## 检查清单

代码提交前确认：

- [ ] 代码注释反映实际逻辑
- [ ] 相关README已更新（如适用）
- [ ] CLAUDE.md规范与代码一致（如适用）
- [ ] 无遗留的TODO文档项

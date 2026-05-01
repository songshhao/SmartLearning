### 安全与鉴权（Spring Security + JWT）

目标：提供登录、授权、资源访问控制，支持匿名白名单与基于角色（RBAC）的权限控制。

核心设计：
- 登录：用户名/密码登录 → 校验 → 颁发 JWT（载荷含用户 ID、角色列表）
- 鉴权：过滤器解析 `Authorization: Bearer <token>`，构建认证上下文（无状态）
- 权限：`@PreAuthorize("hasRole('ADMIN')")` / `hasAnyRole('USER','ADMIN')`
- 续期：可选刷新机制，或短期 Token 策略

接口约定：
- `POST /api/auth/login` → 颁发 Token
- `POST /api/auth/logout` → 前端删除 Token（无状态）
- `GET  /api/auth/me` → 当前用户信息

白名单：`/api/auth/**`, `/swagger-ui/**`, `/v3/api-docs/**` 等

数据模型：
- User(id, username, password(hash), nickname, avatar, status, create_time, update_time)
- Role(id, code['USER'|'ADMIN'], name)
- UserRole(id, user_id, role_id)

密码存储：BCrypt 哈希；严禁明文

配置摘要：
- `SecurityConfig`：关闭 CSRF，`STATELESS` 会话；放行 `/api/auth/**`、`/doc.html`、`/v3/api-docs/**`、`/swagger-ui/**`；其余需认证；启用方法级鉴权
- `OpenApiConfig`：注册 Bearer(JWT) 安全方案，Knife4j/Swagger UI 可直接 Authorize

示例：
```java
@PreAuthorize("hasRole('ADMIN')")
@DeleteMapping("/api/admin/article/{id}")
public void remove(@PathVariable Long id) { /* ... */ }
```



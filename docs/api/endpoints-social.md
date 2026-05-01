### 社交互动 API

本文档包含：文章点赞/收藏、用户关注/取关、拉黑/解除拉黑、通知查询的接口说明。本文重点补充关注/取关/拉黑相关接口。

鉴权说明：
- Swagger/Knife4j 中的 Authorize 输入“纯 token”（不带 Bearer）。
- Postman/cURL 建议使用标准请求头 `Authorization: Bearer <token>`。

---

## 关注/取关

### 关注用户
- 方法与路径：POST /api/user/{id}/follow
- 鉴权：需要登录
- 请求体：无
- 返回：`true`
- 幂等性：已关注再次调用仍返回 `true`
- 侧效：被关注者会收到“被关注”的通知（自我关注不触发通知）

示例（cURL）：
```bash
curl -X POST \
  "http://localhost:8080/api/user/123/follow" \
  -H "Authorization: Bearer <your_jwt>"
```

### 取消关注
- 方法与路径：DELETE /api/user/{id}/follow
- 鉴权：需要登录
- 请求体：无
- 返回：`true`
- 幂等性：未关注也返回 `true`

示例（cURL）：
```bash
curl -X DELETE \
  "http://localhost:8080/api/user/123/follow" \
  -H "Authorization: Bearer <your_jwt>"
```

---

## 拉黑/解除拉黑

### 拉黑用户
- 方法与路径：POST /api/user/{id}/block
- 鉴权：需要登录
- 请求体：无
- 返回：`true`
- 幂等性：已拉黑再次调用仍返回 `true`

示例（cURL）：
```bash
curl -X POST \
  "http://localhost:8080/api/user/123/block" \
  -H "Authorization: Bearer <your_jwt>"
```

### 解除拉黑
- 方法与路径：DELETE /api/user/{id}/block
- 鉴权：需要登录
- 请求体：无
- 返回：`true`
- 幂等性：未拉黑也返回 `true`

示例（cURL）：
```bash
curl -X DELETE \
  "http://localhost:8080/api/user/123/block" \
  -H "Authorization: Bearer <your_jwt>"
```

---

## 其他相关（已实现）

- 文章点赞：POST /api/article/{id}/like（取消：DELETE 同路径）
- 文章收藏：POST /api/article/{id}/collect（取消：DELETE 同路径）
- 通知列表：GET /api/notification/list 或 GET /api/notification/list-rich
  - 支持未读数、批量已读、全部已读接口
  - 自己对自己的操作不会产生通知

错误码约定：
- 401 未登录或 token 无效
- 403 无权限
- 400 业务参数错误

### 后台管理模块（Admin）

职责：用户封禁、文章审核、评论管理、标签维护、数据统计。

接口：
- POST /api/admin/article/{id}/review
- DELETE /api/admin/article/{id}
- DELETE /api/admin/comment/{id}
- POST/PUT/DELETE /api/admin/tag
- GET /api/admin/statistics/overview

权限：仅 ADMIN 角色访问，统一 `@PreAuthorize` 控制。



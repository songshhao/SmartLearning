### 后台管理 API

POST /api/admin/article/{id}/review
- auth: ADMIN
- params: approve=true|false, reason?（可选，拒绝原因）
- resp: { ok, reason? }

DELETE /api/admin/article/{id}
- auth: ADMIN
- resp: { ok }

DELETE /api/admin/comment/{id}
- auth: ADMIN
- resp: { ok }

POST /api/admin/tag?name=xxx
- auth: ADMIN
- resp: { id, name, created }

PUT /api/admin/tag/{id}?name=xxx
- auth: ADMIN
- resp: { ok }

DELETE /api/admin/tag/{id}
- auth: ADMIN
- resp: { ok }

POST /api/admin/user/{id}/ban
- auth: ADMIN
- resp: { ok }
- 说明：被封禁用户登录时提示“抱歉，您的账号已被封禁，请联系管理员处理”

POST /api/admin/user/{id}/unban
- auth: ADMIN
- resp: { ok }

GET /api/admin/statistics/overview
- auth: ADMIN
- resp: { userTotal, articleTotal, commentTotal, tagTotal }


### 用户模块（User）

职责：注册/登录/资料维护/关注/等级积分。

数据表：`user`, `user_follow`, `point`

基础接口：
- POST /api/auth/register
- POST /api/auth/login
- GET  /api/user/me
- PUT  /api/user/profile
- POST /api/user/{id}/follow, DELETE /api/user/{id}/follow

实体建议：User(id, username, password, nickname, avatar, bio, status, create_time, update_time)

注意：密码使用 BCrypt；用户名/昵称唯一性校验；头像 OSS 可选。



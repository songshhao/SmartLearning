### 社交互动（点赞/收藏/关注/拉黑/通知）

职责：点赞、收藏、关注、消息通知。

数据表：`article_like`, `article_collect`, `user_follow`, `user_block`, `notification`

接口：
- POST/DELETE /api/article/{id}/like
- POST/DELETE /api/article/{id}/collect
- POST/DELETE /api/user/{id}/follow
- POST/DELETE /api/user/{id}/block
- GET /api/notification/list（或 list-rich、unread-count、read、read-batch、read-all）

注意：幂等操作与去重；通知异步化（可用 MQ）。



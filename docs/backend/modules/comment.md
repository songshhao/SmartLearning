### 评论模块（Comment）

职责：文章评论、楼中楼回复、删除与统计。

数据表：`comment`

基础接口：
- POST /api/comment
- GET  /api/comment/list?articleId=&parentId=&page=&size=
- DELETE /api/comment/{id}

实体建议：Comment(id, article_id, user_id, parent_id, content, reply_to_user_id, like_count, create_time)

注意：敏感词过滤、限流与防刷、楼层最大深度控制。



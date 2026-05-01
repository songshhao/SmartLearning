### 通知 API

所有通知接口均需登录（Authorization: Bearer <token>）。

GET /api/notification/list?page=&size=
- 返回基础通知列表（不包含行为人头像/昵称）

GET /api/notification/list-rich?page=&size=
- 返回富信息通知列表，包含行为人基础信息
  - 等价：GET /api/notification/list?rich=true&page=&size=
- 响应示例：
```json
{
  "total": 23,
  "size": 10,
  "current": 1,
  "list": [
    {
      "id": 1001,
      "type": "COMMENT_REPLY",
      "content": "谢谢你的分享！",
      "isRead": 0,
      "createTime": "2025-09-26T17:30:00",
      "articleId": 1,
      "commentId": 345,
      "actor": { "id": 4, "nickname": "小明", "avatar": "https://cdn.example.com/4.png" }
    },
    {
      "id": 1002,
      "type": "ARTICLE_LIKE",
      "content": "你收到了一个点赞",
      "isRead": 0,
      "createTime": "2025-09-26T17:32:10",
      "articleId": 2,
      "commentId": null,
      "actor": { "id": 5, "nickname": "小红", "avatar": "https://cdn.example.com/5.png" }
    }
  ]
}
```

GET /api/notification/unread-count
- 返回未读数量
- 响应示例：
```json
{ "count": 3 }
```

POST /api/notification/{id}/read
- 将单条通知设为已读

POST /api/notification/read-batch
- body: [1,2,3]  将多条通知设为已读

POST /api/notification/read-all
- 将当前用户全部通知设为已读

类型与前端展示建议
- COMMENT_REPLY: 显示通知 content（评论内容）+ 文案“XX 回复了你”，可用 articleId/commentId 跳转锚点
- ARTICLE_LIKE: 显示“你收到了一个点赞”
- ARTICLE_COLLECT: 显示“你收到了一个收藏”
- FOLLOW: 显示“你收到了一个关注”
- 均建议展示 actor（头像+昵称），点击头像跳转行为人主页

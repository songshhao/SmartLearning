### 评论 API

POST /api/comment
- auth: required
- body: { articleId, content, parentId?, replyToUserId? }
- 说明：登录用户可评论；回复时带 parentId、replyToUserId

GET /api/comment/list?articleId=&parentId=&page=&size=
- 说明：匿名可访问；parentId 为空表示拉取一级评论，带 parentId 拉取某条评论的子评论

DELETE /api/comment/{id}
- auth: required
- 说明：作者本人或管理员可删除

POST /api/comment/{id}/like  (评论点赞)
DELETE /api/comment/{id}/like  (取消评论点赞)

示例：创建一级评论
```json
{
  "articleId": 123,
  "content": "写得很棒！"
}
```

示例：回复某条评论
```json
{
  "articleId": 123,
  "parentId": 456,
  "replyToUserId": 789,
  "content": "同意你的观点"
}
```

响应（创建）：
```json
{ "id": 1001 }
```

示例：点赞
```
POST /api/comment/1001/like
```
示例：取消点赞
```
DELETE /api/comment/1001/like
```



### 消息与实时通信 API

WS /ws/connect
- header: Authorization: Bearer <jwt>
- 订阅：
  - 群聊消息：`/topic/chat/{groupId}`
  - 私聊消息：`/user/queue/chat/{peerId}`（peerId 为对端用户ID）

发送（STOMP 客户端 -> 服务端）：
- 群聊：SEND `/app/chat/group/{groupId}`，body：`{ "content": "大家好" }`
- 私聊：SEND `/app/chat/private/{peerId}`，body：`{ "content": "你好" }`

服务端推送示例（群聊/私聊一致）：
```json
{
  "id": 1001,
  "groupId": 10,        // 私聊无此字段
  "senderId": 123,
  "receiverId": 456,    // 群聊无此字段
  "content": "hello",
  "createTime": "2025-09-26T18:00:00"
}
```

GET /api/message/history?groupId=&peerId=&beforeId=&limit=20
- 说明：
  - 群聊历史：传 `groupId`
  - 私聊历史：传 `peerId`（自动按当前用户与对端的双向会话查询）
  - 游标：`beforeId` 为上一次结果的最后一条消息 `id`，倒序翻页
  - `limit` 默认 20，最大 100

POST /api/message/group
- auth: required
- form: `name` 群名称
- resp: { id, name }

GET /api/message/group/my
- auth: required
- resp: 我创建的群聊列表（按创建时间倒序）

POST /api/message/group/{groupId}/members
- auth: required（仅群主）
- form: userId 要加入的用户ID
- resp: true

DELETE /api/message/group/{groupId}/members/{userId}
- auth: required（仅群主）
- resp: true

GET /api/message/group/{groupId}/members
- auth: required
- resp: 群成员列表



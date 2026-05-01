### 消息模块（群聊/私聊，WebSocket）

职责：群聊/私聊实时通信，历史消息存储。

数据表：`group_chat`, `group_message`, `private_message`

接口：
- WS /ws/connect 订阅 -> 心跳、上下线
- REST GET /api/message/history?peerId=&groupId=&cursor=

注意：
- 鉴权：握手时校验 JWT
- 会话：单对单、群组区分 Topic
- 持久化：消息落库，已读回执



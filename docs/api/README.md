### API 文档与接口测试

本项目集成 Springdoc + Knife4j，支持在线接口预览与测试。

访问入口：
- Knife4j UI: `http://localhost:8080/doc.html`
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`

安全：
- 右上角 Authorize 输入 `Bearer <JWT>` 后测试需要鉴权的接口

配置位置：
- 依赖：`pom.xml`（springdoc + knife4j starter）
- OpenAPI：`com.smartlearing.smartlearning.config.OpenApiConfig`
- 应用配置：`application.properties`（启用 Knife4j 中文等）

模块补充（文章 Article）：
- 创建：POST `/api/article`（支持 `mediaType`、`imagesJson`、`videoUrl`，自动生成 200 字内摘要为占位）
- 助手：POST `/api/article/assistant`（标题清理/摘要占位，不调用真实 AI）

模块补充（社交 Social）：
- 文档：`docs/api/endpoints-social.md`
- 关注：POST/DELETE `/api/user/{id}/follow`
- 拉黑：POST/DELETE `/api/user/{id}/block`
- 文章点赞/收藏、通知查询见文档细节

未实现声明（AI）：
- 未接入云厂商内容安全/文本生成模型；当前结果为规则占位


### 快速入口（按模块）

- 文章/Feed：`endpoints-article.md`（创建、推荐流、曝光/观看上报、点赞/收藏/分享）
- 评论：`endpoints-comment.md`（评论创建/删除/回复、评论点赞）
- 社交：`endpoints-social.md`（关注/取关、拉黑/解除拉黑、赞/藏）
- 通知：`endpoints-notification.md`（列表、未读数、已读与批量已读）
- 标签：`endpoints-tag.md`（列表、前缀联想、创建）
- 用户：`endpoints-user.md`（资料与账号相关）
- 消息/聊天：`endpoints-messaging.md`（群聊/私聊/WebSocket）
- 管理后台：`endpoints-admin.md`（管理端接口）

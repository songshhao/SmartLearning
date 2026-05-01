### 文章/笔记模块（Article）

职责：文章发布/编辑/删除、草稿、标签、统计。

数据表：`article`, `tag`, `article_tag`, `article_like`, `article_collect`

基础接口：
- POST /api/article
- PUT  /api/article/{id}
- DELETE /api/article/{id}
- GET  /api/article/{id}
- GET  /api/article/list?page=&size=&tag=
- POST /api/article/{id}/like, DELETE /api/article/{id}/like
- POST /api/article/{id}/collect, DELETE /api/article/{id}/collect

实体（已实现字段）：
 - id, user_id, title, content, cover,
 - media_type(text|images|video), images_json(JSON 数组字符串), video_url,
 - is_draft, view_count, like_count, collect_count,
 - summary_ai(占位生成), create_time, update_time

审核策略（当前实现）：
- 高信誉账号（拥有 ADMIN 角色）→ 直接发布（isDraft=0）
- 命中高风险关键词（违规/违法/辱骂/恐怖/涉黄）→ 进入人工审核（isDraft=1）
- 其他默认放行（isDraft=0）
注意：未接入真实 AI 内容安全，关键词规则对隐性/谐音/变体识别有限。

媒体发布：
- 支持三种形态：纯文本、图片+文本、视频+文本
- 字段：`media_type` 指定展示类型；图片传 `images_json` 为 JSON 数组字符串；视频传 `video_url`

AI 能力（占位实现，未接入真实模型）：
- 创建文章时自动生成摘要：使用正文前 200 字填充 `summary_ai`
- AI 写作助手接口：对标题/正文做轻微清理并返回摘要（规则占位）

接口示例：
- 创建文章（POST /api/article）
  - 请求（纯文本）：
  ```json
  { "title": "我的第一篇笔记", "content": "这里是正文……", "mediaType": "text" }
  ```
  - 请求（图文）：
  ```json
  { "title": "旅拍记录", "content": "海边……", "mediaType": "images", "imagesJson": "[\"https://xx/1.jpg\",\"https://xx/2.jpg\"]", "cover": "https://xx/cover.jpg" }
  ```
  - 请求（视频+文本）：
  ```json
  { "title": "教程", "content": "步骤……", "mediaType": "video", "videoUrl": "https://xx/video.mp4", "cover": "https://xx/cover.jpg" }
  ```
  - 响应：
  ```json
  { "id": 123, "isDraft": 0 }
  ```

- AI 写作助手（POST /api/article/assistant）
  - 请求：
  ```json
  { "title": "原始标题!!!", "content": "需要润色的正文……" }
  ```
  - 响应（占位）：
  ```json
  { "title": "原始标题", "content": "需要润色的正文……", "summary": "需要润色的正文……(最多200字)" }
  ```

未实现/占位声明：
- 未接入真实 AI 审核与摘要/润色模型（后续可接入 OpenAI 或国内厂商）
- `summary_ai` 由规则生成（正文前 200 字），仅作占位
- 写作助手为规则清理占位，非真实智能润色

后续计划：
- 抽象 `TextAiService` 与 `ContentModerationClient`，配置可切换真模型
- 支持阈值/降级策略、缓存去重、仅对低信誉账号调用 AI 审核



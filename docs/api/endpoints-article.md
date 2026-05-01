### 文章/笔记 API

POST /api/article
- auth: required
- body: { title, content, mediaType(text|images|video), cover?, imagesJson?(字符串形式的JSON数组), videoUrl?, tagIds? (如 [1,2,3]), isDraft?(0/1), saveAsDraft?(bool) }
- 说明：
  - 标签为可选。系统会自动从标题/正文中提取“#标签”（如 #学习笔记、#AI_Study），若不存在会自动创建，并与 tagIds 合并去重后写入。
  - 草稿：saveAsDraft=true 将强制保存为草稿（优先级高于审核与 isDraft）。不传 saveAsDraft 时，系统按审核判断 isDraft（高信誉/低风险→0， 高风险→1）。
  - isDraft：0=公开，1=草稿。
示例（保存为草稿）：
```json
{
  "title": "我的第一篇笔记",
  "content": "这里是正文……",
  "saveAsDraft": true,
  "tagIds": [1,2,3]
}
```
- 规划：后续将接入 AI 文本分析推荐标签（前端可展示建议列表，用户一键添加）。

PUT /api/article/{id}
- auth: required
- body: { title?, content?, cover?, isDraft?, tagIds? }
- 说明：更新时同样会按最新标题/正文重新提取 #标签 并重建关联；标签仍为可选。

DELETE /api/article/{id}
- auth: required

GET /api/article/{id}
GET /api/article/list?page=&size=&draft=&userId=&keyword=
- draft 可选：1=仅草稿，0=仅公开；不传为全部
- userId 可选：按作者过滤
- keyword 可选：搜索关键词，在标题或内容中模糊匹配
GET /api/article/user/{userId}/list?page=&size=
GET /api/article/user/{userId}?limit=20  (不分页，默认返回前20条)

GET /api/article/following/feed?page=&size=  (获取关注用户的文章列表，需要登录)

GET /api/article/feed?lastId=&limit=10  (推荐流：游标分页)
GET /api/article/user/{userId}/feed?lastId=&limit=10  (用户主页流：游标分页)

POST /api/article/{id}/like  (点赞)
DELETE /api/article/{id}/like  (取消点赞)
POST /api/article/{id}/collect  (收藏)
DELETE /api/article/{id}/collect  (取消收藏)
POST /api/article/{id}/share?channel=copylink  (文章分享，去重计数)

POST /api/article/{id}/expose  (曝光上报)
POST /api/article/{id}/view?durationMs=12000  (浏览完成上报，含停留时长ms)

POST /api/article/{id}/publish  (发布草稿为公开)
POST /api/article/{id}/unpublish  (撤回为草稿)

POST /api/article/ai/recommend-tags  (AI 推荐标签 - 规则MVP)
- body: { title, content }
- resp 示例：
```json
[
  { "name": "学习笔记", "id": 12, "score": 11.0 },
  { "name": "AI_Study", "id": null, "score": 9.0 }
]
```

说明
- 点赞/收藏/曝光/浏览需要登录（匿名可按需放开曝光上报，但不计入个性化）
- 行为会用于个性化推荐，影响 `/api/article/feed` 的召回排序
- 计数字段：view_count / like_count / collect_count / share_count

### 标签 API
GET /api/tag/list  (标签列表)
GET /api/tag/suggest?q=&limit=10  (#前缀联想)
POST /api/tag?name=春日穿搭  (创建新标签，存在则直接返回)

示例：#前缀联想
```
GET /api/tag/suggest?q=春&limit=5
```
响应：
```json
[
  { "id": 10, "name": "春日穿搭" },
  { "id": 21, "name": "春游" },
  { "id": 35, "name": "春景" }
]
```

示例：创建新标签
```
POST /api/tag?name=春日穿搭
```
响应：
```json
{ "id": 10, "name": "春日穿搭", "created": false }
```
（若数据库无此标签则返回 created=true，并新分配 id）

前端联想流程建议
1) 监听输入框，用户输入到“#春”触发 suggest：`GET /api/tag/suggest?q=春`
2) 展示候选；选择后将其 id 放入 tagIds
3) 若无匹配，展示“创建‘#春…’标签”按钮 → `POST /api/tag?name=春…`，将返回的 id 放入 tagIds
4) 发布文章时随 body 一起提交 `tagIds`；后端也会解析正文/标题里的 #标签 自动关联

注意
- mediaType 必须是 text / images / video 之一
- 草稿策略：若传 saveAsDraft=true，则最终 isDraft=1；否则由审核逻辑决定（或在更新接口显式传 isDraft 覆盖）
- 需要登录的接口请在 Header 携带 Authorization: Bearer <token>
- 推荐流采用游标：按 id 倒序，带 lastId 时返回 id < lastId 的下一批



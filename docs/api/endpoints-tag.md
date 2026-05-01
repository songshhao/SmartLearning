### 标签 / 话题 API

标签用于为文章打标、推荐与检索。系统支持自动从内容中提取 `#话题`，也支持手动选择或创建标签。

鉴权说明：
 - GET 查询类接口对匿名开放（便于前台联想/发现）。
 - 管理或创建操作需登录（当前 `POST /api/tag` 需要登录）。

---

## 获取全部标签
- 方法与路径：GET /api/tag/list
- 鉴权：匿名可用
- 参数：无
- 返回：`[{ id, name }]`

示例：
```bash
curl "http://localhost:8080/api/tag/list"
```

---

## 前缀联想
- 方法与路径：GET /api/tag/suggest?q=xx&limit=10
- 鉴权：匿名可用
- 参数：
  - q：前缀字符串（大小写不敏感，长度建议 1-20）
  - limit：返回条数，默认10，最大50
- 返回：`[{ id, name }]`

示例：
```bash
curl "http://localhost:8080/api/tag/suggest?q=AI&limit=5"
```

---

## 创建标签（如已存在则返回已存在标签）
- 方法与路径：POST /api/tag?name=学习打卡
- 鉴权：需要登录
- 请求体：无（使用查询参数 name）
- 返回：`{ id, name, created }`（若重名，返回已存在的标签且 created=false）

示例：
```bash
curl -X POST \
  "http://localhost:8080/api/tag?name=学习打卡" \
  -H "Authorization: Bearer <your_jwt>"
```

---

## 备注
- 文章创建接口支持从标题/正文自动提取 `#话题` 并创建缺失标签；也可提交 `tagIds` 进行绑定。
- 推荐/Feed 会综合点赞、收藏、浏览时长与标签相似度进行召回与排序（MVP 版）。

